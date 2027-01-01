package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Builder;
import io.github.gwmandrona.dfworlds.story.Drawings;
import io.github.gwmandrona.dfworlds.story.Festivities;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Stores;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Sends townspeople out to get what they need, and lets them talk or quarrel when they meet. The rest of the time they
 * have a pastime, see {@link Pastimes}, because Minecraft's villagers stroll about for nothing. Only towns with a player in
 * them are awake.
 */
public final class Routines {
	/** Whoever carries this tag stays with what they are doing. Any part of the mod can set it. */
	public static final String BUSY_TAG = "dfworlds.busy";
	/** The same for people in a strange mood. */
	public static final String MOOD_TAG = "dfworlds.mood";
	/** Whether players near two people hear what they say to each other. */
	public static final GameRule<Boolean> OVERHEAR = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "overhear"));

	private static final int SECOND = 20;
	/** How close a player has to be to a town's edge. */
	private static final int AWAKE = 48;
	/** Seconds between two errands of one person, on average. */
	private static final int REST = 25;
	/** The same between two pastimes. */
	private static final int PAUSE = 3;
	private static final int LONGEST_WALK = 1200;
	/** Times of day in a player's fortress. */
	private static final int WORK_BEGINS = 500, WORK_ENDS = 9_000, BEDTIME = 12_000;
	/** Ticks someone looks for the way to their spot once they are in the room. */
	private static final int PATIENCE = 400;
	private static final double ARRIVED = 1.6;
	private static final double NEAR = 0.9;
	private static final double AT_DOOR = 2.5;
	private static final double TOGETHER = 3.5;
	private static final int THINK = 8;
	private static final int TALK_TICKS = 120;
	/** The same two do not talk again for this long. */
	private static final int TALKED_OUT = 2400;
	private static final double EARSHOT = 10;
	/** A player hears no more than one remark in this time. */
	private static final int QUIET = 500;
	static final float SPEED = 0.5F;

	private static final Map<Mob, Outing> OUTINGS = new WeakHashMap<>();
	/** Those whose day is planned here, and when that was last so. */
	private static final Map<Villager, Long> PLANNED = new WeakHashMap<>();
	private static final int STILL_PLANNED = 3 * SECOND;
	private static final Map<ServerPlayer, Long> HEARD = new WeakHashMap<>();
	/** The last talk of each pair, by their ids. */
	private static final Map<Long, Long> TALKS = new HashMap<>();

	private Routines() {
	}

	static void init() {
		Manners.init();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> Manners.clear());
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SECOND == 0 && !level.players().isEmpty()) {
				StoryModule.storyOf(level).ifPresent(story -> live(level, story));
			}
		});
	}

	private static void live(ServerLevel level, StoryLevel story) {
		TALKS.values().removeIf(at -> level.getGameTime() - at > TALKED_OUT || at > level.getGameTime());
		for (StoryLevel.PlacedSite place : story.places()) {
			if (place.plan().fate().kind() != SiteFate.Kind.STANDING || level.players().stream()
					.noneMatch(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + AWAKE)) {
				continue;
			}
			live(level, story, place, townsfolk(level, story, place));
		}
	}

	static Collection<Outing> outings() { return OUTINGS.values(); }

	/** Those without a name have a number below this one. */
	private static final int NAMELESS = -2;

	/** Those who can go about their day, by figure. Shopkeepers and the like have a number that lasts as long as they are loaded. */
	private static Map<Integer, Villager> townsfolk(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		Map<Integer, Villager> people = new HashMap<>();
		for (HistoricalFigure figure : story.residents().of(place.site().id())) {
			people.put(figure.id(), null);
		}
		int reach = place.plan().radius() + 16;
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(place.centerX() - reach, level.getMinY(),
				place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach), Villager::isAlive)) {
			int id = NamedCreatures.figureId(villager);
			if (Companions.isTravelling(villager)) continue;
			if (people.containsKey(id)) people.put(id, villager);
			else if (id < 0 && villager.entityTags().contains(Stores.STAFF_TAG) && !CivicModule.isPerformer(villager)) people.put(NAMELESS - villager.getId(), villager);
		}
		people.values().removeIf(Objects::isNull);
		return people;
	}

	private static void live(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Map<Integer, Villager> people) {
		people.forEach((id, villager) -> {
			if (id >= 0) SocietyData.of(level).watch(id, level.getGameTime(), SECOND);
			PLANNED.put(villager, level.getGameTime());
		});
		goOn(level, people);
		if (StoryModule.isRaided(level)) {
			return;
		}
		if (CursedLands.isUnsafe(level, place.centerX(), place.centerZ())) {
			people.values().forEach(villager -> shelter(level, villager));
			return;
		}
		people.values().forEach(villager -> Manners.notice(level, story, villager));
		boolean festive = StoryModule.festivalAt(level, place.site().id()).isPresent() || StoryModule.isPreachedAt(level, place.site().id());
		// Whoever preaches lets everything else wait.
		StoryModule.preacherAt(level, place.site().id()).filter(id -> people.containsKey(id) && isFree(people.get(id))).ifPresent(id -> celebrate(level, people.get(id), place.site().id(), id));
		List<Integer> free = new ArrayList<>(people.keySet());
		free.removeIf(id -> !isFree(people.get(id)));
		meet(level, people, free);
		for (int id : free) {
			Villager villager = people.get(id);
			if (OUTINGS.containsKey(villager)) continue;
			// Nobody stays at home on a holiday, and few do while a prophet speaks.
			if (festive && level.getRandom().nextInt(3) > 0 && celebrate(level, villager, place.site().id(), id)) continue;
			if (level.getRandom().nextInt(REST) == 0) setOut(level, story, place, people, id);
			if (OUTINGS.containsKey(villager) || level.getRandom().nextInt(PAUSE) > 0) continue;
			Outing pastime = Pastimes.choose(level, story, place, villager);
			if (pastime != null) {
				// A heavy heart walks slowly.
				if (id >= 0 && Society.moodOf(level, id).compareTo(Mood.UNHAPPY) <= 0) pastime.speed *= 0.85F;
				OUTINGS.put(villager, pastime);
			}
		}
	}

	/** Ends the errands that are done or came to nothing. */
	static void goOn(ServerLevel level, Map<Integer, Villager> people) {
		boolean raided = StoryModule.isRaided(level);
		long now = level.getGameTime();
		people.forEach((id, villager) -> {
			Outing outing = OUTINGS.get(villager);
			if (outing == null) return;
			if (outing.bed != null && outing.since >= 0 && isFree(villager) && Pastimes.sleep(level, villager, outing)) {
				OUTINGS.remove(villager);
				return;
			}
			boolean over = outing.since >= 0 && now - outing.since >= outing.stay;
			if (over && outing.need != null) Society.satisfy(level, id, outing.need);
			else if (outing.since >= 0 && !over) enjoy(level, villager, outing);
			boolean called = outing.pastime != null && !fits(level, villager, outing);
			if (over || called || raided || !isFree(villager) || outing.since < 0 && now > outing.giveUp) OUTINGS.remove(villager);
		});
	}

	/** False once it is night or begins to rain, and they are out in the open. */
	private static boolean fits(ServerLevel level, Villager villager, Outing outing) {
		if (Pastime.isNight((int) Math.floorMod(level.getDefaultClockTime(), 24_000L))) return outing.pastime == Pastime.INDOORS;
		return !(outing.pastime.isOutside() && level.isRaining() && level.canSeeSky(BlockPos.containing(outing.spot)));
	}

	/** True for someone whose day is planned here. They do not stroll about like Minecraft's villagers. */
	private static boolean isPlanned(Villager villager) {
		Long at = PLANNED.get(villager);
		return at != null && villager.level().getGameTime() - at < STILL_PLANNED && at <= villager.level().getGameTime();
	}

	/**
	 * Called after a villager's own mind has had its say. Minecraft sends villagers to random places all day, and that is what
	 * this takes back. Going to bed, to work and after the children they play with stays.
	 *
	 * @param before where they were going
	 */
	public static void settle(Villager villager, WalkTarget before) {
		Brain<Villager> brain = villager.getBrain();
		WalkTarget now = brain.getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
		if (now == null || now == before || villager.isTrading() || !isPlanned(villager) && !Alarm.isAlarmed(villager)) return;
		if (!Alarm.isAlarmed(villager)) {
			if (brain.isActive(Activity.REST) && brain.hasMemoryValue(MemoryModuleType.HOME) && !OUTINGS.containsKey(villager)) return;
			if (villager.isBaby() && brain.isActive(Activity.PLAY)) return;
			if (brain.isActive(Activity.HIDE) || brain.isActive(Activity.RAID) || brain.isActive(Activity.PRE_RAID)) return;
			if (brain.isActive(Activity.WORK) && villager.getVillagerData().profession().is(VillagerProfession.FARMER)) return;
		}
		if (before == null) brain.eraseMemory(MemoryModuleType.WALK_TARGET);
		else brain.setMemory(MemoryModuleType.WALK_TARGET, before);
	}

	private static boolean isFree(Villager villager) {
		return !villager.isNoAi() && !villager.isSleeping() && !villager.isTrading() && !Listening.isInDanger(villager)
			&& !villager.entityTags().contains(BUSY_TAG) && !villager.entityTags().contains(MOOD_TAG);
	}

	private static boolean isAtRest(Villager villager) {
		Outing outing = OUTINGS.get(villager);
		return outing == null || outing.since >= 0 && !outing.isTalk();
	}

	// --- Errands ------------------------------------------------------------------------------------------------------

	private static void setOut(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Map<Integer, Villager> people, int id) {
		Map<Need, Integer> levels = new EnumMap<>(Need.class);
		Society.needsOf(level, id).forEach(need -> levels.put(need, Society.needOf(level, id, need)));
		Set<Need> possible = EnumSet.of(Need.WORK, Need.COMPANY, Need.FAMILY);
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		int time = (int) Math.floorMod(level.getDefaultClockTime(), 24_000L), site = place.site().id();
		// In a player's fortress people have work to do, whether they miss it or not.
		if (time >= WORK_BEGINS && time < WORK_ENDS && level.getRandom().nextBoolean()
			&& StoryModule.spotFor(level, site, id, null).map(spot -> visit(level, people.get(id), Need.WORK, spot)).orElse(false)) return;
		if (levels.getOrDefault(Need.DRINK, 0) > 0 && time >= WORK_ENDS && time < BEDTIME && level.getRandom().nextBoolean()
			&& StoryModule.spotFor(level, site, id, Need.DRINK).map(spot -> visit(level, people.get(id), Need.DRINK, spot)).orElse(false)) return;
		if (plots.stream().anyMatch(p -> p.plot().use() == TownPlan.Use.TAVERN)) possible.add(Need.DRINK);
		if (plots.stream().anyMatch(p -> p.plot().use() == TownPlan.Use.TEMPLE)) possible.add(Need.PRAYER);
		Errand.next(levels, possible, time).ifPresent(need -> go(level, plots, people, id, need));
	}

	/** Sends someone to the square. False if they find no room there. */
	private static boolean celebrate(ServerLevel level, Villager villager, int site, int id) {
		Festivities.Spot spot = StoryModule.festivalSpot(level, site, id).orElse(null);
		if (spot == null || OUTINGS.values().stream().anyMatch(o -> o.spot.distanceToSqr(spot.at()) < 1)) return false;
		OUTINGS.put(villager, new Outing(Need.COMPANY, spot.at(), spot.focus(), spot.stay(), level.getGameTime() + LONGEST_WALK / 2));
		return true;
	}

	/** Sends someone to a spot in a room that a player built. False if somebody else is there. */
	private static boolean visit(ServerLevel level, Villager villager, Need need, Vec3[] spot) {
		if (OUTINGS.values().stream().anyMatch(o -> o.spot.distanceToSqr(spot[0]) < 1)) return false;
		OUTINGS.put(villager, new Outing(need, spot[0], spot[1], need == Need.WORK ? 800 : 600, level.getGameTime() + LONGEST_WALK));
		return true;
	}

	/** Sends someone out for something they need. False if there is no way to get it. */
	static boolean go(ServerLevel level, List<StoryLevel.PlacedPlot> plots, Map<Integer, Villager> people, int id, Need need) {
		Villager villager = people.get(id);
		long giveUp = level.getGameTime() + LONGEST_WALK;
		if (need == Need.COMPANY || need == Need.FAMILY) {
			Villager other = Society.tiesOf(level, id).stream().filter(t -> need == Need.FAMILY ? t.kind().isFamily() : t.kind() == Tie.Kind.FRIEND)
				.map(t -> people.get(t.other())).filter(v -> v != null && isFree(v) && isAtRest(v)).findFirst()
				// Without friends, anyone will do who is not an enemy.
				.orElseGet(() -> need == Need.FAMILY ? null : people.entrySet().stream().filter(e -> e.getKey() != id && isFree(e.getValue()) && isAtRest(e.getValue())
					&& Society.bond(level, id, e.getKey()) >= 0).map(Map.Entry::getValue).min(Comparator.comparingDouble(villager::distanceToSqr)).orElse(null));
			if (other == null) return false;
			OUTINGS.put(villager, new Outing(need, other.position(), other.getEyePosition(), TALK_TICKS, giveUp));
			// The other one stays around to be found, unless they are at something already.
			if (!OUTINGS.containsKey(other)) OUTINGS.put(other, new Outing(null, other.position(), villager.getEyePosition(), LONGEST_WALK / 2, giveUp));
			return true;
		}
		List<StoryLevel.PlacedPlot> fitting = plots.stream().filter(p -> switch (need) {
			case DRINK -> p.plot().use() == TownPlan.Use.TAVERN;
			case PRAYER -> p.plot().use() == TownPlan.Use.TEMPLE;
			default -> p.plot().ownerId() == id && p.plot().use() == TownPlan.Use.HOME;
		}).toList();
		if (fitting.isEmpty()) return false;
		StoryLevel.PlacedPlot goal = fitting.stream().min(Comparator.comparingDouble(p -> p.at(0, 1, 0).distSqr(villager.blockPosition()))).orElseThrow();
		BlockPos spot = spotIn(level, goal, need);
		if (spot == null) return false;
		int[] altar = Builder.altar(goal.plot());
		BlockPos focus = switch (need) {
			case PRAYER -> goal.at(altar[0], altar[1] + 1, altar[2]);
			case WORK -> {
				int[] work = Drawings.workplace(goal.plot()).orElse(new int[] {-goal.plot().width() / 2 + 1, 1, goal.plot().depth() / 2 - 1});
				yield goal.at(work[0], work[1], work[2]);
			}
			default -> goal.at(0, 2, 0);
		};
		int stay = switch (need) {
			case DRINK -> 1200;
			case WORK -> 800;
			default -> 400;
		};
		OUTINGS.put(villager, new Outing(need, Vec3.atBottomCenterOf(spot), Vec3.atCenterOf(focus), insideOf(goal, need), Vec3.atBottomCenterOf(goal.at(0, 1, goal.plot().depth() / 2 + 1)), stay, giveUp));
		return true;
	}

	/** The ground floor between the walls. Buildings with wings have corners outside that are between them too, so those are asked for the room itself. */
	static Predicate<Vec3> insideOf(StoryLevel.PlacedPlot room, Need need) {
		int hx = room.plot().width() / 2 - 1, hz = room.plot().depth() / 2 - 1;
		AABB box = AABB.encapsulatingFullBlocks(room.at(-hx, 1, -hz), room.at(hx, 2, hz));
		List<int[]> floor = Drawings.floor(room.plot());
		if (floor.isEmpty() || need == Need.WORK) return box::contains;
		Set<BlockPos> spots = floor.stream().map(at -> room.at(at[0], 1, at[1])).collect(Collectors.toSet());
		return at -> box.contains(at) && spots.contains(BlockPos.containing(at.x, room.floorY() + 1, at.z));
	}

	/** Free floor, or null if the room is full or gone. Beside the table for work, anywhere else in the room otherwise. */
	static BlockPos spotIn(ServerLevel level, StoryLevel.PlacedPlot room, Need need) {
		int hx = room.plot().width() / 2 - 1, hz = room.plot().depth() / 2 - 1;
		List<int[]> floor = Drawings.floor(room.plot());
		for (int tries = 0; tries < 24; tries++) {
			int dx = level.getRandom().nextInt(2 * hx + 1) - hx, dz = level.getRandom().nextInt(2 * hz + 1) - hz;
			if (need == Need.WORK && tries < 2) {
				dx = -hx + 1 - tries;
				dz = hz - tries;
			}
			if (!floor.isEmpty()) {
				int[] at = floor.get(level.getRandom().nextInt(floor.size()));
				dx = at[0];
				dz = at[1];
			}
			int[] work = need == Need.WORK && tries < 6 ? Drawings.workplace(room.plot()).orElse(null) : null;
			if (work != null) {
				dx = work[0] + level.getRandom().nextInt(3) - 1;
				dz = work[2] + level.getRandom().nextInt(3) - 1;
			}
			BlockPos spot = room.at(dx, 1, dz);
			boolean free = level.isLoaded(spot) && level.getBlockState(spot).isAir() && level.getBlockState(spot.above()).isAir()
				&& level.getBlockState(spot.below()).isSolid();
			if (free && OUTINGS.values().stream().noneMatch(o -> o.spot.distanceToSqr(Vec3.atBottomCenterOf(spot)) < 1)) return spot;
		}
		return null;
	}

	/** Small signs of what they are doing. */
	private static void enjoy(ServerLevel level, Villager villager, Outing outing) {
		if (outing.pastime != null) {
			idle(level, villager, outing);
			return;
		}
		if (outing.need == null || level.getRandom().nextInt(6) != 0) return;
		switch (outing.need) {
			case DRINK -> sound(level, villager, SoundEvents.GENERIC_DRINK.value(), 0.5F);
			case PRAYER -> particles(level, villager, ParticleTypes.END_ROD, 2);
			case WORK -> {
				SoundEvent work = villager.getVillagerData().profession().value().workSound();
				if (work != null) sound(level, villager, work, 0.7F);
			}
			default -> { }
		}
	}

	/** The same for a pastime. They also look around a little, at who is near or passes by. */
	private static void idle(ServerLevel level, Villager villager, Outing outing) {
		if (level.getRandom().nextInt(3) == 0) {
			outing.glance = null;
			if (level.getRandom().nextBoolean()) {
				LivingEntity near = villager.getBrain().getMemory(MemoryModuleType.NEAREST_VISIBLE_LIVING_ENTITIES)
					.flatMap(seen -> seen.findClosest(e -> e instanceof Villager || e instanceof ServerPlayer)).orElse(null);
				if (near != null && near.distanceTo(villager) < 8) outing.glance = near.getEyePosition();
			}
		}
		if (level.getRandom().nextInt(5) != 0) return;
		switch (outing.pastime) {
			case WORK -> {
				SoundEvent work = villager.getVillagerData().profession().value().workSound();
				if (work != null) sound(level, villager, work, 0.6F);
			}
			case DOORSTEP -> {
				sound(level, villager, SoundEvents.BRUSH_GENERIC, 0.35F);
				level.sendParticles(ParticleTypes.POOF, villager.getX(), villager.getY() + 0.1, villager.getZ(), 1, 0.3, 0, 0.3, 0);
			}
			case GARDEN -> {
				sound(level, villager, SoundEvents.HOE_TILL.value(), 0.35F);
				level.sendParticles(ParticleTypes.COMPOSTER, outing.focus.x, outing.focus.y + 0.3, outing.focus.z, 2, 0.3, 0.1, 0.3, 0);
			}
			case GATHER -> {
				if (OUTINGS.values().stream().filter(o -> o.pastime == Pastime.GATHER && o.since >= 0 && o.focus.equals(outing.focus)).count() > 1)
					sound(level, villager, level.getRandom().nextInt(4) == 0 ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_AMBIENT, 0.5F);
			}
			case SHOP -> sound(level, villager, SoundEvents.VILLAGER_TRADE, 0.4F);
			default -> { }
		}
	}

	/** Whoever is outside goes home, and those inside stay there. */
	private static void shelter(ServerLevel level, Villager villager) {
		if (!isFree(villager)) return;
		OUTINGS.remove(villager);
		if (CursedLands.hasRoof(level, villager.blockPosition().above())) return;
		villager.getBrain().getMemory(MemoryModuleType.HOME).filter(home -> home.dimension() == level.dimension())
			.ifPresent(home -> villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(home.pos(), SPEED, 1)));
	}

	/** Called every tick after a mob has decided where to go, and before it moves. */
	public static void guide(Mob mob) {
		if (!(mob instanceof Villager villager) || Alarm.guide(villager) || Manners.guide(villager)) return;
		Outing outing = OUTINGS.get(villager);
		if (outing != null && isFree(villager)) walk(villager, outing);
	}

	static void forget(Villager villager) { OUTINGS.remove(villager); }

	/** One tick on the way, or there. */
	static void walk(Villager villager, Outing outing) {
		Vec3 way = outing.spot.subtract(villager.position());
		double arrived = outing.pastime != null ? NEAR : outing.need == Need.COMPANY || outing.need == Need.FAMILY ? TOGETHER - 1 : ARRIVED;
		if (way.horizontalDistance() > arrived || Math.abs(way.y) > 2 || outing.since < 0 && !isThere(villager, outing)) {
			// Somebody else may be standing there by now. Close by is good enough.
			if (outing.pastime != null && outing.room == null && outing.since < 0 && way.horizontalDistance() < 2.5 && ++outing.searched > PATIENCE / 5) outing.spot = villager.position();
			if (outing.since < 0 || way.horizontalDistance() > arrived + 2) {
				// By the door. The shortest way to a spot indoors often ends at the wall behind it.
				if (outing.room != null && outing.room.test(villager.position())) outing.entered = true;
				// Tables and chairs can be in the way for good. Then the place where they are has to do.
				if (outing.since < 0 && outing.entered && ++outing.searched > (outing.pastime == null || outing.bed != null ? PATIENCE : PATIENCE / 8)
					&& (outing.pastime == null || outing.room.test(villager.position()) || outing.searched > PATIENCE)) outing.spot = villager.position();
				boolean atDoor = outing.room == null || outing.entered || villager.position().distanceTo(outing.door) < AT_DOOR;
				BlockPos next = BlockPos.containing(atDoor ? outing.spot : outing.door);
				WalkTarget now = villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
				// Finding a way is work, and in vain if there is none. So nobody tries every tick.
				if (now == null ? (villager.tickCount + villager.getId()) % THINK == 0 : !now.getTarget().currentBlockPosition().equals(next)) {
					villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(next, outing.speed, outing.pastime == null ? 1 : 0));
				}
				// Whoever has climbed on a table finds no path from there, so they go straight ahead until they are down again.
				// So does whoever stops in the doorway, because their spot is right behind it.
				boolean onStep = outing.room != null && atDoor && way.horizontalDistance() <= arrived;
				if ((outing.entered || onStep) && villager.getNavigation().isDone()) villager.getMoveControl().setWantedPosition(outing.spot.x, outing.spot.y, outing.spot.z, outing.speed);
			}
			return;
		}
		outing.searched = 0;
		if (outing.since < 0) outing.since = villager.level().getGameTime();
		villager.getNavigation().stop();
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getMoveControl().setWantedPosition(villager.getX(), villager.getY(), villager.getZ(), 0);
		Vec3 focus = outing.glance == null ? outing.focus : outing.glance;
		villager.getLookControl().setLookAt(focus.x, focus.y, focus.z, 10, 30);
	}

	/** False if there is a wall between them and what they came for. */
	private static boolean isThere(Villager villager, Outing outing) {
		if (outing.need == null && outing.room == null) return true;
		// Whoever came in by the door may stop on a chair, which is not a spot on the floor.
		if (outing.room != null) return outing.entered || outing.room.test(villager.position());
		return villager.level().clip(new ClipContext(villager.getEyePosition(), outing.focus, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, villager)).getType() == HitResult.Type.MISS;
	}

	/** True for someone who has got to where they wanted to be, and stands around there. */
	public static boolean isStill(Mob mob) {
		Outing outing = OUTINGS.get(mob);
		return outing != null && outing.since >= 0;
	}

	/** True while someone is on their way or busy with an errand. */
	static boolean isOut(Mob mob) {
		return OUTINGS.containsKey(mob);
	}

	// --- Meetings -----------------------------------------------------------------------------------------------------

	/** Whoever comes across someone they know, or anyone at all in good company, stops to talk. */
	private static void meet(ServerLevel level, Map<Integer, Villager> people, List<Integer> free) {
		for (int i = 0; i < free.size(); i++) {
			for (int j = i + 1; j < free.size(); j++) {
				int a = free.get(i), b = free.get(j);
				Villager first = people.get(a), second = people.get(b);
				if (first.distanceToSqr(second) > TOGETHER * TOGETHER || TALKS.containsKey(pair(a, b)) || !first.hasLineOfSight(second)) continue;
				// Those without a name have no friends or rivals that anyone keeps track of.
				if (a < 0 || b < 0) continue;
				if (isPraying(first) || isPraying(second)) continue;
				talk(level, a, first, b, second);
			}
		}
	}

	private static boolean isPraying(Villager villager) {
		Outing outing = OUTINGS.get(villager);
		return outing != null && outing.need == Need.PRAYER;
	}

	private static long pair(int a, int b) {
		return (long) Math.min(a, b) << 32 | Math.max(a, b);
	}

	static void talk(ServerLevel level, int a, Villager first, int b, Villager second) {
		long now = level.getGameTime();
		TALKS.put(pair(a, b), now);
		int before = Society.bond(level, a, b);
		boolean family = Society.tiesOf(level, a).stream().anyMatch(t -> t.other() == b && t.kind().isFamily());
		// Once a day at most, or a week in one town would make everybody friends.
		if (SocietyData.of(level).meetToday(a, b, Society.day(level))) Society.changeBond(level, a, b, before < 0 ? -2 : 3);
		int after = Society.bond(level, a, b);
		for (int[] one : new int[][] {{a, b}, {b, a}}) {
			Villager villager = one[0] == a ? first : second, other = one[0] == a ? second : first;
			String name = nameOf(level, one[1]);
			if (before < 0) {
				Society.feel(level, one[0], "quarrel:" + one[1], Names.sentences(name + " and I had words again. I am still angry."), -8, 1);
			} else {
				Society.satisfy(level, one[0], Need.COMPANY);
				if (family) Society.satisfy(level, one[0], Need.FAMILY);
				if (before < Tie.Kind.FRIEND.bond() && after >= Tie.Kind.FRIEND.bond()) {
					Society.feel(level, one[0], "friend:" + one[1], Names.sentences(name + " has become a good friend of mine."), 12, 4);
				}
			}
			Outing current = OUTINGS.get(villager);
			// Those who sit in a tavern or work stay where they are.
			if (current == null || current.isTalk() || current.pastime != null && current.since < 0 || current.need == Need.COMPANY || current.need == Need.FAMILY) {
				Outing pause = new Outing(null, villager.position(), other.getEyePosition(), TALK_TICKS, now + SECOND);
				pause.since = now;
				OUTINGS.put(villager, pause);
			}
		}
		boolean close = family || after >= Tie.Kind.FRIEND.bond();
		ParticleOptions sign = before < 0 ? ParticleTypes.ANGRY_VILLAGER : close ? ParticleTypes.HEART : ParticleTypes.HAPPY_VILLAGER;
		particles(level, first, sign, before < 0 || close ? 2 : 4);
		particles(level, second, sign, before < 0 || close ? 2 : 4);
		sound(level, first, before < 0 ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_YES, 0.8F);
		overhear(level, a, first, b, before, family);
	}

	/** What someone calls out, for every player near enough. {@code always} is for what they have to hear. */
	static void remark(ServerLevel level, Villager body, String line, double reach, boolean always) {
		if (!level.getGameRules().get(OVERHEAR)) return;
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(body) > reach || Listening.hasListener(player) || !always && now - HEARD.getOrDefault(player, -(long) QUIET) < QUIET) continue;
			HEARD.put(player, now);
			player.sendSystemMessage(Component.literal(body.getName().getString() + ": \"" + line + "\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		}
	}

	private static void overhear(ServerLevel level, int speaker, Villager body, int listener, int bond, boolean family) {
		if (!level.getGameRules().get(OVERHEAR)) {
			return;
		}
		String mind = Society.thoughtsOf(level, speaker).stream().filter(t -> !t.key().endsWith(":" + listener)).findFirst().map(Thought::words).orElse(null);
		int luck = level.getRandom().nextInt(1 << 16);
		StoryLevel told = StoryModule.storyOf(level).orElse(null);
		HistoricalFigure other = told == null ? null : told.world().figure(listener);
		boolean ruler = other != null && told.residents().isLeader(other) && !family && bond >= 0 && bond < Tie.Kind.FRIEND.bond();
		String line = ruler ? Banter.toRuler(luck) : Banter.line(bond, family, mind, luck);
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(body) > EARSHOT || Listening.hasListener(player) || now - HEARD.getOrDefault(player, -(long) QUIET) < QUIET) continue;
			HEARD.put(player, now);
			player.sendSystemMessage(Component.literal(Names.sentences(nameOf(level, speaker)) + " to " + nameOf(level, listener) + ": \"" + line + "\"")
				.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		}
	}

	private static String nameOf(ServerLevel level, int figure) {
		return StoryModule.storyOf(level).map(s -> s.history().figureName(figure)).orElse("someone");
	}

	private static void particles(ServerLevel level, Mob mob, ParticleOptions kind, int count) {
		level.sendParticles(kind, mob.getX(), mob.getEyeY() + 0.5, mob.getZ(), count, 0.25, 0.15, 0.25, 0);
	}

	static void sound(ServerLevel level, Mob mob, SoundEvent sound, float volume) {
		level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), sound, SoundSource.NEUTRAL, volume, mob.getVoicePitch());
	}
}
