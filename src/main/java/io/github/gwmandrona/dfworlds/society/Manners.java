package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/** How people meet a player who walks by: a nod and a word, a cold shoulder, or a step out of the way. */
final class Manners {
	private static final double NOTICE = 4.5, AVOID = 6, WITNESS = 16;
	private static final int NOD = 45, AGAIN = 6_000, LEAVE = 80;

	private record Meeting(ServerPlayer player, Greeting.Manner manner, long until) {}

	private static final Map<Villager, Meeting> MEETINGS = new WeakHashMap<>();
	/** For each player, when somebody last took notice of them. */
	private static final Map<UUID, Map<UUID, Long>> MET = new HashMap<>();

	private Manners() {}

	static void init() {
		Crime.WITNESSED.register((player, civ, deed) -> {
			if (deed != Reputation.Deed.ASSAULT && deed != Reputation.Deed.MURDER && deed != Reputation.Deed.THEFT) return;
			List<Villager> witnesses = player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(WITNESS), v -> v.isAlive() && !v.isSleeping()
				&& Standing.peopleOf(player.level(), MobRoles.civilizationOf(v)) == Standing.peopleOf(player.level(), civ) && v.hasLineOfSight(player));
			if (deed == Reputation.Deed.THEFT) {
				if (!witnesses.isEmpty()) Routines.remark(player.level(), witnesses.getFirst(), "Thief! I saw that!", WITNESS, true);
			} else {
				witnesses.forEach(v -> Alarm.frighten(v, player));
			}
		});
	}

	static void clear() { MET.clear(); }

	/** Called once a second for everyone whose day is planned. */
	static void notice(ServerLevel level, StoryLevel story, Villager villager) {
		if (MEETINGS.containsKey(villager) || villager.isSleeping()) return;
		for (ServerPlayer player : level.players()) {
			double far = player.distanceTo(villager);
			if (far > AVOID || player.isSpectator() || player.isInvisible() || Listening.hasListener(player) || !villager.hasLineOfSight(player)) continue;
			int figure = NamedCreatures.figureId(villager);
			Nature nature = Pastimes.natureOf(story, villager);
			Greeting.Manner manner = Greeting.manner(nature, figure < 0 ? 0 : Society.friendship(player, figure), Standing.of(player, MobRoles.civilizationOf(villager)));
			if (manner != Greeting.Manner.AFRAID && far > NOTICE) continue;
			Map<UUID, Long> met = MET.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
			long now = level.getGameTime();
			Long before = met.get(villager.getUUID());
			boolean fresh = before == null || now - before > AGAIN || before > now;
			// Once a day is enough for a greeting. Whoever is afraid keeps their distance each time.
			if (!fresh && manner != Greeting.Manner.AFRAID) continue;
			met.put(villager.getUUID(), now);
			MEETINGS.put(villager, new Meeting(player, manner, now + (manner == Greeting.Manner.AFRAID ? LEAVE : NOD)));
			if (!fresh) return;
			int time = (int) Math.floorMod(level.getDefaultClockTime(), 24_000L);
			Mood mood = figure < 0 ? Mood.CONTENT : Society.moodOf(level, figure);
			// Whoever is down or overjoyed says so.
			boolean telling = manner != Greeting.Manner.COOL && manner != Greeting.Manner.AFRAID && (mood == Mood.MISERABLE || mood == Mood.UNHAPPY || mood == Mood.ELATED);
			Routines.remark(level, villager, telling ? mood.words() : Greeting.line(manner, Pastimes.raceOf(story, villager), nature, Legends.nameOf(player), time, level.getRandom().nextInt(1 << 16)), NOTICE + 4, false);
			Routines.sound(level, villager, switch (manner) {
				case FRIEND, WELCOME -> SoundEvents.VILLAGER_YES;
				case POLITE -> SoundEvents.VILLAGER_AMBIENT;
				default -> SoundEvents.VILLAGER_NO;
			}, 0.6F);
			return;
		}
	}

	/** Called every tick before a villager moves. True while they have eyes for a player only. */
	static boolean guide(Villager villager) {
		Meeting meeting = MEETINGS.isEmpty() ? null : MEETINGS.get(villager);
		if (meeting == null) return false;
		ServerPlayer player = meeting.player;
		if (villager.level().getGameTime() > meeting.until || player.level() != villager.level() || !player.isAlive() || player.distanceTo(villager) > AVOID * 2 || villager.isTrading() || Listening.isInDanger(villager)) {
			MEETINGS.remove(villager);
			return false;
		}
		if (meeting.manner == Greeting.Manner.AFRAID) {
			if (villager.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET) || villager.tickCount % 5 != 0) return true;
			Vec3 away = DefaultRandomPos.getPosAway(villager, 10, 5, player.position());
			if (away != null) villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(away, 0.6F, 1));
			return true;
		}
		// The gruff do not stop for anyone, but they look.
		villager.getLookControl().setLookAt(player, 30, 30);
		if (meeting.manner == Greeting.Manner.COOL) return false;
		villager.getNavigation().stop();
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getMoveControl().setWantedPosition(villager.getX(), villager.getY(), villager.getZ(), 0);
		return true;
	}
}
