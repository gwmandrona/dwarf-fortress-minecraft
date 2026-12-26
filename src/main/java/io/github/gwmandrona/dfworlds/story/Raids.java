package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.sound.HornCall;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Lets the player fight in an attack on the town they are in. Raiders come in from the edge of town and march on its
 * middle. Whoever is left standing decides what history says about it.
 */
final class Raids {
	static final String RAIDER_TAG = "dfworlds.raider";
	private static final String DEFENDER_TAG = "dfworlds.defender";
	private static final int SECOND = 20, MINUTE = 60 * SECOND;
	/** The town has held if it stands this long and has beaten half of the raiders. */
	private static final int LONGEST_FIGHT = 5 * MINUTE;
	/** Raiders give up when no more than this share of them is left. */
	private static final double BROKEN = 0.35;
	/** How far outside the last building raiders appear, and how far from any player at least. */
	private static final int EDGE = 24;
	/** A player this far outside the town has left it. */
	private static final int GONE = 128;
	private static final int THANKS = 10;
	/** How far raiders see who are after a player's fortress. */
	private static final double SIEGE_SIGHT = 40;
	/** Raiders this close to the bell are in the fortress. */
	private static final double INSIDE = 12;
	/** Seconds that one raider needs for a wooden door. */
	private static final int DOOR_BLOWS = 15;

	private final LivingWorld living;
	private final ServerLevel level;
	private final LivingData data;
	/** How often each door was struck. Not worth saving. */
	private final Map<BlockPos, Integer> doors = new HashMap<>();

	Raids(LivingWorld living, ServerLevel level, LivingData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	boolean isUnderWay() { return data.assault().isPresent(); }

	/** An army or a beast is on its way, and arrives after this many ticks. */
	void expect(Raid raid, int wait) {
		if (!isAllowed()) return;
		// A lone beast stays one.
		int size = raid.isBeast() ? raid.size() : level.getGameRules().get(WorldSettings.RAID_STRENGTH).crowd(raid.size());
		data.setAssault(new Assault(raid.of(size), wait));
		living.armies().escort(raid.of(size), wait);
	}

	/** An army that has marched here attacks at once. */
	void storm(Raid raid) {
		if (isAllowed() && !isUnderWay()) data.setAssault(new Assault(raid, SECOND));
	}

	/** So many raiders are left on their way here. */
	void thin(int size) {
		data.assault().filter(a -> !a.hasArrived() && a.raid().size() > size).ifPresent(a -> data.setAssault(new Assault(a.raid().of(size), a.delay())));
	}

	/** The raiders never got here. {@code helper} is who stopped them, or an empty string. */
	void scattered(String helper) {
		Assault now = data.assault().filter(a -> !a.hasArrived()).orElse(null);
		if (now == null) return;
		release(now.raid());
		living.conclude(now.raid(), true, helper, "");
	}

	/** Some time from now, so that raids do not always come right after a season has passed. */
	void expect(Raid raid) {
		expect(raid, level.getRandom().nextIntBetweenInclusive(2 * MINUTE, 15 * MINUTE));
	}

	void tick(int ticks) {
		Assault now = data.assault().orElse(null);
		if (now == null || level.players().isEmpty()) return;
		StoryLevel.PlacedSite place = living.story().place(now.raid().siteId()).orElse(null);
		if (place == null || !isAllowed()) {
			// The player does not want this fight, so it never happened.
			release(now.raid());
			return;
		}
		// Someone may have gone out to meet them.
		if (witnesses(place).isEmpty() && (now.hasArrived() || now.delay() <= ticks || !living.armies().canBeMet(now.raid()))) {
			settle();
		} else if (now.hasArrived()) {
			fight(now.fighting(ticks), place);
		} else {
			approach(now, place, ticks);
		}
	}

	/** Ends the raid as it looks now. If it has not begun, chance decides. */
	void settle() {
		data.assault().ifPresent(now -> {
			boolean held = now.hasArrived() ? strength(now) < 0.5 : fortOf(now.raid()) == null ? level.getRandom().nextInt(5) < 3
				: level.getRandom().nextDouble() < Growth.odds(living.forts().guards(now.raid().siteId()), now.raid().size());
			end(now, held);
		});
	}

	/** Call when anything dies. */
	void died(LivingEntity entity, ServerPlayer killer) {
		if (!entity.entityTags().contains(RAIDER_TAG)) return;
		data.assault().filter(Assault::hasArrived).ifPresent(now -> {
			Assault after = now.losing(1);
			data.setAssault(killer == null ? after : after.helpedBy(Legends.nameOf(killer)));
		});
	}

	/** True for those who fought in a raid that is over. */
	boolean isLeftOver(Mob mob) {
		return !isUnderWay() && (mob.entityTags().contains(RAIDER_TAG) || mob.entityTags().contains(DEFENDER_TAG));
	}

	/** True while enemies are in this place. */
	boolean isAttacked(int site) { return data.assault().filter(a -> a.hasArrived() && a.raid().siteId() == site).isPresent(); }

	/** Those who attack a town near this player. A beast is nobody's army. */
	Optional<Integer> attackersNear(ServerPlayer player) {
		return data.assault().filter(a -> a.hasArrived() && !a.raid().isBeast()).filter(a -> living.story().place(a.raid().siteId()).filter(p -> witnesses(p).contains(player)).isPresent())
			.map(a -> a.raid().attackerId());
	}

	/** True while raiders who came for a place are near this spot, or it lies in the place they attack. */
	boolean isUnderAttack(BlockPos pos) {
		Assault now = data.assault().filter(Assault::hasArrived).orElse(null);
		if (now == null) return false;
		return living.story().place(now.raid().siteId()).filter(p -> p.distance(pos.getX(), pos.getZ()) <= p.plan().radius() + EDGE).isPresent();
	}

	boolean isFighting(Mob mob) { return isUnderWay() && mob.entityTags().contains(RAIDER_TAG); }

	/** Everyone who still attacks. */
	List<Mob> raiders() {
		return data.assault().flatMap(a -> living.story().place(a.raid().siteId())).map(p -> fighters(p, RAIDER_TAG)).orElse(List.of())
			.stream().filter(m -> !Surrender.hasSurrendered(m)).toList();
	}

	private boolean isAllowed() {
		return level.getGameRules().get(HistoryRules.RAIDS) && level.getDifficulty() != Difficulty.PEACEFUL;
	}

	private void approach(Assault now, StoryLevel.PlacedSite place, int ticks) {
		int wait = Math.max(0, now.delay() - ticks);
		if (now.delay() > MINUTE && wait <= MINUTE) {
			tell(place, "Word reaches you. " + attacker(now.raid()) + (now.raid().isBeast() ? " is" : " are") + " coming for " + title(place) + "!", ChatFormatting.GOLD);
		}
		if (wait > 0) {
			data.setAssault(now.waiting(wait));
			return;
		}
		if (living.armies().isLate(now.raid())) {
			data.setAssault(now.waiting(5 * SECOND));
			return;
		}
		BlockPos edge = edgeOf(level, place), start = living.armies().vanguard(now.raid()).orElse(edge);
		if (start == null) {
			// Nowhere to stand yet. Look again in a moment.
			data.setAssault(now.waiting(SECOND));
			return;
		}
		int came = attack(now.raid(), place, start);
		if (came == 0) {
			release(now.raid());
			return;
		}
		Raid raid = now.raid();
		data.setAssault(now.arrived(raid.of(came)));
		// A player's fortress has only the guards that its overseer made.
		if (fortOf(raid) == null) defend(raid, place);
		// A beast blows no horn, so the town does.
		SoundModule.horn(level, raid.isBeast() ? middleOf(level, place) : start, SoundModule.band(level, living.story(), raid.isBeast() ? raid.defenderId() : raid.attackerId()), HornCall.ATTACK);
		tell(place, attacker(raid) + (raid.isBeast() ? " attacks " : " attack ") + title(place) + "!", ChatFormatting.RED);
	}

	/** Gives the number of raiders that came. */
	private int attack(Raid raid, StoryLevel.PlacedSite place, BlockPos start) {
		HistoricalFigure leader = living.story().world().figure(raid.leaderId());
		// The player may have met them since the raid was planned.
		if (leader != null && (!leader.isAlive() || StoryData.of(level).isGone(leader.id()))) leader = null;
		if (raid.isBeast() && leader == null) return 0;
		String race = leader != null ? leader.race() : living.story().history().entity(raid.attackerId()).map(Entity::race).orElse("HUMAN");
		int came = 0;
		for (int i = 0; i < raid.size(); i++) {
			HistoricalFigure figure = i == 0 ? leader : null;
			BlockPos pos = i == 0 ? start : around(level, start, 5);
			// Where the land is not running yet they would stand still, and nobody would see or count them.
			if (!level.isPositionEntityTicking(pos)) pos = start;
			Mob raider = raid.isBeast() ? NamedCreatures.spawn(level, pos, figure)
				: NamedCreatures.spawnSoldier(level, pos, figure, raid.attackerId(), race);
			if (raider == null) continue;
			raider.addTag(RAIDER_TAG);
			if (figure != null) {
				// They are here now, so the body at home goes.
				raider.addTag(Inhabitants.HOME_TAG + place.site().id());
				data.embody(figure.id(), place.site().id());
			}
			FortData.Fort fort = fortOf(raid);
			AttributeInstance sight = raider.getAttribute(Attributes.FOLLOW_RANGE);
			if (!raid.isBeast() && figure == null) Cavalry.equip(level, raider, raid.attackerId(), race, fort == null);
			// They have to find a way in.
			if (fort != null && sight != null) sight.setBaseValue(Math.max(sight.getBaseValue(), SIEGE_SIGHT));
			March.sendTo(raider, fort == null ? middleOf(level, place) : fort.bell);
			came++;
		}
		return came;
	}

	private void defend(Raid raid, StoryLevel.PlacedSite place) {
		String race = Goods.peopleOf(living.story().history(), place.site());
		int count = living.armies().defenders(raid, Math.clamp(raid.size() / 2, 2, 5));
		for (int i = 0; i < count; i++) {
			Mob guard = NamedCreatures.spawnSoldier(level, around(level, middleOf(level, place), 4), null, raid.defenderId(), race);
			if (guard == null) continue;
			guard.addTag(DEFENDER_TAG);
			Cavalry.equip(level, guard, raid.defenderId(), race, false);
		}
	}

	private void fight(Assault now, StoryLevel.PlacedSite place) {
		data.setAssault(now);
		double left = strength(now);
		FortData.Fort fort = fortOf(now.raid());
		if (left <= BROKEN) {
			end(now, true);
		} else if (isOverrun(now, place)) {
			end(now, false);
		} else if (now.fought() >= LONGEST_FIGHT) {
			// Walls that nobody got through have done their work.
			end(now, left < 0.5 || fort != null && raiders().stream().noneMatch(m -> m.blockPosition().closerThan(fort.bell, INSIDE)));
		} else if (fort != null) {
			raiders().forEach(raider -> breakIn(raider, fort));
		}
	}

	/** True once nobody defends the town any more, if players attack it. Those who defend one get their time. */
	private boolean isOverrun(Assault now, StoryLevel.PlacedSite place) {
		return now.fought() >= MINUTE && !living.armies().comrades(now.raid()).isEmpty()
			&& level.players().stream().noneMatch(p -> now.helpers().contains(Legends.nameOf(p))) && fighters(place, DEFENDER_TAG).isEmpty();
	}

	/** Raiders hack their way through wooden doors. Iron and stone keep them out. */
	private void breakIn(Mob raider, FortData.Fort fort) {
		// They look for a way through doors as if these were open.
		if (raider.getNavigation() instanceof GroundPathNavigation way) way.setCanOpenDoors(true);
		if (raider.getTarget() == null && !March.isMarching(raider)) {
			if (!raider.blockPosition().closerThan(fort.bell, INSIDE)) March.sendTo(raider, fort.bell);
			// Once they are in, they are after the stores.
			else living.forts().storeNear(fort, raider.blockPosition()).ifPresent(at -> raider.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 1));
		}
		for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(raider.blockPosition(), 1, 1, 1)) {
			BlockState state = level.getBlockState(pos);
			if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.OPEN)) continue;
			BlockPos door = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable();
			int blows = doors.merge(door, 1, Integer::sum);
			raider.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			level.levelEvent(LevelEvent.SOUND_ZOMBIE_WOODEN_DOOR, door, 0);
			level.destroyBlockProgress(door.hashCode(), door, blows * 10 / DOOR_BLOWS);
			if (blows >= DOOR_BLOWS) {
				doors.remove(door);
				level.destroyBlockProgress(door.hashCode(), door, -1);
				level.destroyBlock(door, true, raider);
			}
			return;
		}
	}

	/** The player's own fortress that is attacked, or null if it is another town. */
	private FortData.Fort fortOf(Raid raid) { return living.forts().at(raid.siteId()).orElse(null); }

	/** The share of the raiders that can still fight. For a lone beast, its health. */
	private double strength(Assault now) {
		List<Mob> here = living.story().place(now.raid().siteId()).map(p -> fighters(p, RAIDER_TAG)).orElse(List.of());
		if (now.raid().size() == 1 && now.fallen() == 0) {
			return here.isEmpty() ? 1 : here.getFirst().getHealth() / here.getFirst().getMaxHealth();
		}
		// Those in chunks that are not loaded still count, so only the dead and those who gave up are taken off.
		long beaten = now.fallen() + here.stream().filter(Surrender::hasSurrendered).count();
		return 1 - (double) beaten / now.raid().size();
	}

	private void end(Assault now, boolean held) {
		Raid raid = now.raid();
		StoryLevel.PlacedSite place = living.story().place(raid.siteId()).orElseThrow();
		if (now.hasArrived()) {
			if (held || !raid.isBeast()) {
				SoundModule.horn(level, middleOf(level, place), SoundModule.band(level, living.story(), held ? raid.defenderId() : raid.attackerId()), HornCall.VICTORY);
			}
			for (Mob raider : fighters(place, RAIDER_TAG)) {
				// Hurting a beast until it leaves is help too.
				if (raider.getLastHurtByPlayer() instanceof ServerPlayer player) now = now.helpedBy(Legends.nameOf(player));
				BlockPos away = edgeOf(level, place);
				if (away != null) March.sendTo(raider, away);
			}
		}
		release(raid);
		List<String> helpers = now.helpers();
		if (held) {
			level.players().stream().filter(p -> helpers.contains(Legends.nameOf(p))).forEach(p -> Standing.change(p, raid.defenderId(), THANKS));
		}
		doors.clear();
		if (!held) living.forts().plundered(raid);
		String foes = living.armies().comrades(raid).stream().map(p -> Legends.nameOf(p)).filter(name -> !helpers.contains(name)).collect(Collectors.joining(" and "));
		living.armies().concluded(raid, held);
		living.conclude(raid, held, String.join(" and ", helpers), foes);
	}

	/** The raid is over. Its leader is at home again the next time someone looks. */
	private void release(Raid raid) {
		data.setAssault(null);
		if (data.bodyOf(raid.leaderId()) == raid.siteId()) data.disembody(raid.leaderId());
	}

	private List<Mob> fighters(StoryLevel.PlacedSite place, String tag) {
		int r = place.plan().radius() + GONE;
		AABB area = new AABB(place.centerX() - r, level.getMinY(), place.centerZ() - r, place.centerX() + r, level.getMaxY(), place.centerZ() + r);
		return level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && m.entityTags().contains(tag));
	}

	/** Those who are here, or near enough to see it. */
	List<ServerPlayer> witnesses(StoryLevel.PlacedSite place) {
		return level.players().stream().filter(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + GONE).toList();
	}

	private void tell(StoryLevel.PlacedSite place, String line, ChatFormatting color) {
		witnesses(place).forEach(p -> p.sendSystemMessage(Component.literal(line).withStyle(color)));
	}

	private String attacker(Raid raid) {
		History history = living.story().history();
		return Names.title(raid.isBeast() ? history.figureName(raid.leaderId()) : history.entityName(raid.attackerId()));
	}

	private static String title(StoryLevel.PlacedSite place) { return Names.title(place.site().name()); }

	/** For a town underground, this is at its gate. Raiders do not get through the doors. */
	static BlockPos middleOf(ServerLevel level, StoryLevel.PlacedSite place) {
		return top(level, place.centerX(), place.centerZ());
	}

	/** Dry ground outside the town, away from players, or null. */
	static BlockPos edgeOf(ServerLevel level, StoryLevel.PlacedSite place) {
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < 24; attempt++) {
			// Closer in when the chunks further out are not running.
			double distance = place.plan().radius() + EDGE * (1 - attempt / 32.0), angle = random.nextDouble() * Math.PI * 2;
			int x = place.centerX() + (int) (Math.cos(angle) * distance), z = place.centerZ() + (int) (Math.sin(angle) * distance);
			if (!level.isPositionEntityTicking(new BlockPos(x, 0, z))) continue;
			BlockPos pos = top(level, x, z);
			if (level.getFluidState(pos.below()).isEmpty() && level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), EDGE, false) == null) return pos;
		}
		return null;
	}

	static BlockPos around(ServerLevel level, BlockPos pos, int reach) {
		RandomSource random = level.getRandom();
		return top(level, pos.getX() + random.nextIntBetweenInclusive(-reach, reach), pos.getZ() + random.nextIntBetweenInclusive(-reach, reach));
	}

	private static BlockPos top(ServerLevel level, int x, int z) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
	}
}
