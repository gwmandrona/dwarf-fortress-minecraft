package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.army.Ranks;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The soldiers of one army while a player is near. A few of them stand for all, so each one who falls takes a share of the
 * army along. They are made anew each time, and never survive a restart.
 */
final class Host {
	/** On everyone who belongs to an army. */
	static final String TAG = "dfworlds.army";
	private static final int SECOND = 20;
	/** Whoever makes no headway for this long gets a helping hand. */
	private static final int STUCK = 15 * SECOND;
	/** How far soldiers stand from the fire, and rows from each other on the march. */
	private static final double RING = 4, ROW = 2;
	private static final double LEADING = 0.75, FOLLOWING = 0.95;
	private static final int STRAGGLER = 24;
	/** How far ahead they look at the sky. */
	private static final int SIGHT = 40;

	final ArmyData.Army army;
	private final ServerLevel level;
	private final StoryLevel story;
	/** In their order on the march. The first one leads. */
	private final List<Mob> soldiers = new ArrayList<>();
	private final List<Mob> animals = new ArrayList<>();
	private final Set<UUID> met = new HashSet<>();
	/** How many came, and how many people they stood for then. */
	private final int bodies, strength;
	private int fallen, still;
	/** True while a battle decides where everyone goes. */
	boolean inBattle;
	private Vec3 aim;
	private BlockPos fire;

	/** Null if there is no room for them where they are. */
	static Host appear(ServerLevel level, StoryLevel story, ArmyData.Army army, HistoricalFigure general, String people) {
		Road.Point at = army.position();
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return null;
		BlockPos spot = SafeGround.near(level, story.ground(), at.x(), at.z(), 14).orElse(null);
		if (spot == null) return null;
		Host host = new Host(level, story, army, spot, general, people);
		return host.soldiers.isEmpty() ? null : host;
	}

	private Host(ServerLevel level, StoryLevel story, ArmyData.Army army, BlockPos spot, HistoricalFigure general, String people) {
		this.level = level;
		this.story = story;
		this.army = army;
		strength = army.size;
		// Raiders were counted when the raid was planned.
		int count = army.is(ArmyData.Kind.RAIDERS) ? army.size : level.getGameRules().get(WorldSettings.RAID_STRENGTH).crowd(Ranks.bodies(army.size));
		for (int i = 0; i < count; i++) {
			BlockPos pos = i == 0 ? spot : beside(spot);
			Mob soldier = NamedCreatures.spawnSoldier(level, pos, i == 0 ? general : null, army.orders.civ(), people);
			if (!(soldier instanceof PathfinderMob walker)) continue;
			soldier.addTag(TAG);
			if (soldiers.isEmpty() && general == null) soldier.setCustomName(Component.literal("Captain"));
			GoalSelector goals = ((MobAccessor) soldier).dfworlds$goals();
			goals.addGoal(4, new Walk(walker, () -> placeOf(walker), 1.5, i == 0 ? LEADING : FOLLOWING));
			goals.addGoal(9, new LookAtPlayerGoal(soldier, Player.class, 6));
			soldiers.add(soldier);
			// Without colors, nobody could tell two armies apart.
			if (i % 3 == 0) {
				soldier.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.BANNER.pick(Spoils.colorOf(story, army.orders.civ()))));
				soldier.setDropChance(EquipmentSlot.HEAD, 0);
			}
			Mob animal = i == 0 ? null : Cavalry.equip(level, soldier, army.orders.civ(), people, true);
			if (animal == null) continue;
			animal.addTag(TAG);
			animals.add(animal);
		}
		bodies = soldiers.size();
	}

	/** Whoever leads it now. */
	Mob leader() { return soldiers.getFirst(); }
	List<Mob> soldiers() { return List.copyOf(soldiers); }
	/** Those who can still fight. */
	List<Mob> standing() { return soldiers.stream().filter(m -> m.isAlive() && !Surrender.hasSurrendered(m)).toList(); }
	boolean has(Entity entity) { return soldiers.contains(entity) || animals.contains(entity); }
	/** True the first time only. */
	boolean meets(ServerPlayer player) { return met.add(player.getUUID()); }
	boolean isBusy() { return Listening.isListening(leader()); }
	/** The share of those who came that can still fight. */
	double left() { return bodies == 0 ? 0 : 1 - (double) fallen / bodies; }
	boolean isFighting() { return inBattle || soldiers.stream().anyMatch(m -> m.getTarget() != null && isAwake(m.getTarget())); }
	/** The fire of its camp, or null. */
	void campAt(BlockPos fire) { this.fire = fire; }

	/** True if the land around them went to sleep. */
	boolean isOutOfReach() { return leader().isRemoved() || !level.isPositionEntityTicking(leader().blockPosition()); }

	/** Counts who is left, and keeps them moving. False if nobody is left. */
	boolean tick(int ticks) {
		for (Mob soldier : List.copyOf(soldiers)) {
			if (soldier.isAlive() && !Surrender.hasSurrendered(soldier)) continue;
			// Someone who left with the land around them is not dead.
			boolean fell = soldier.isDeadOrDying() || Surrender.hasSurrendered(soldier);
			if (fell) fallen++;
			else if (soldiers.size() == 1) break;
			if (soldiers.size() == 1) {
				army.size = 1;
				return false;
			}
			soldiers.remove(soldier);
		}
		army.size = Math.min(army.size, Ranks.left(strength, bodies, fallen));
		if (!inBattle && !isOutOfReach()) recall();
		if (isFighting()) {
			still = 0;
			aim = null;
			return true;
		}
		aim = ahead();
		soldiers.stream().skip(1).filter(m -> m.distanceTo(leader()) > STRAGGLER).forEach(m -> bring(m, leader().blockPosition()));
		if (!army.isMarching() || isBusy() || waits()) {
			still = 0;
			return true;
		}
		double now = army.way.progress(army.travelled, leader().getX(), leader().getZ());
		still = now > army.travelled + 0.5 ? 0 : still + ticks;
		army.travelled = now;
		if (still >= STUCK) skipAhead();
		return true;
	}

	/** Where the land sleeps, nobody moves and nobody can win. The army would wait for ever for a fight there. */
	private void recall() {
		for (Mob soldier : soldiers) {
			boolean lost = !isAwake(soldier);
			if (lost || soldier.getTarget() != null && !isAwake(soldier.getTarget())) soldier.setTarget(null);
			if (lost) bring(soldier, leader().blockPosition());
		}
	}

	private boolean isAwake(Entity entity) { return level.isPositionEntityTicking(entity.blockPosition()); }

	/** Where someone should stand or walk now, or null to stay. */
	private Vec3 placeOf(Mob soldier) {
		if (inBattle || soldiers.isEmpty()) return null;
		int number = soldiers.indexOf(soldier);
		if (number < 0) return null;
		if (!army.isMarching() && fire != null) {
			double angle = Math.PI * 2 * number / soldiers.size();
			return Vec3.atBottomCenterOf(fire).add(Math.cos(angle) * RING, 0, Math.sin(angle) * RING);
		}
		if (number == 0) return aim;
		Road.Point from = army.way.at(army.travelled - 6), to = army.way.at(army.travelled + 6);
		Vec3 heading = new Vec3(to.x() - from.x(), 0, to.z() - from.z());
		if (heading.lengthSqr() < 1) heading = new Vec3(1, 0, 0);
		heading = heading.normalize();
		double back = ROW * ((number + 1) / 2), side = number % 2 == 0 ? 1.2 : -1.2;
		return leader().position().add(-heading.x * back - heading.z * side, 0, -heading.z * back + heading.x * side);
	}

	/** No general marches into cursed weather, unless it has caught them already. */
	private boolean waits() {
		Road.Point next = army.way.at(army.travelled + SIGHT);
		return CursedLands.isUnsafe(level, next.x(), next.z()) && !CursedLands.isUnsafe(level, leader().getBlockX(), leader().getBlockZ());
	}

	private Vec3 ahead() {
		if (!army.isMarching() || isBusy() || waits()) return null;
		Road.Point at = army.way.at(army.travelled + 12);
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return null;
		return SafeGround.near(level, story.ground(), at.x(), at.z(), 6).map(Vec3::atBottomCenterOf).orElse(null);
	}

	/** Something is in the way that they cannot get past. */
	private void skipAhead() {
		still = 0;
		army.travelled = Math.min(army.way.length(), army.travelled + 12);
		Road.Point at = army.position();
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return;
		SafeGround.near(level, story.ground(), at.x(), at.z(), 14).ifPresent(spot -> soldiers.forEach(m -> bring(m, spot)));
	}

	private void bring(Mob mob, BlockPos to) {
		BlockPos spot = beside(to);
		Entity body = mob.getRootVehicle();
		body.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		mob.getNavigation().stop();
	}

	private BlockPos beside(BlockPos pos) {
		int dx = level.getRandom().nextIntBetweenInclusive(-3, 3), dz = level.getRandom().nextIntBetweenInclusive(-3, 3);
		return SafeGround.near(level, story.ground(), pos.getX() + dx, pos.getZ() + dz, 3).filter(p -> Math.abs(p.getY() - pos.getY()) <= 4).orElse(pos);
	}

	/** Turns everyone on a player. */
	void fightBack(LivingEntity attacker) {
		if (attacker instanceof ServerPlayer player) Challenge.call(player, army.orders.civ());
		for (Mob soldier : standing()) {
			soldier.setLastHurtByMob(attacker);
			soldier.setTarget(attacker);
		}
	}

	/** Has whoever looks for a fight find one. */
	void charge(Host enemy) {
		List<Mob> foes = enemy.standing();
		for (Mob soldier : standing()) {
			LivingEntity target = soldier.getTarget();
			if (target != null && target.isAlive()) continue;
			foes.stream().min((a, b) -> Double.compare(a.distanceTo(soldier), b.distanceTo(soldier))).ifPresent(soldier::setTarget);
		}
	}

	/** They know what they are up against. */
	void hearten(int ticks) { soldiers.forEach(m -> m.addEffect(new MobEffectInstance(MobEffects.STRENGTH, ticks, 0, true, false))); }

	/** They run, away from this place. */
	void rout(BlockPos from) {
		for (Mob soldier : standing()) {
			soldier.setTarget(null);
			Vec3 away = soldier.position().subtract(Vec3.atBottomCenterOf(from));
			away = away.horizontalDistanceSqr() < 1 ? new Vec3(1, 0, 0) : away.normalize();
			March.sendTo(soldier, BlockPos.containing(soldier.position().add(away.scale(80))));
		}
	}

	/** Everyone who is still there. The caller sends them away. */
	List<Mob> letGo() {
		inBattle = false;
		List<Mob> all = new ArrayList<>(soldiers);
		all.addAll(animals);
		return all.stream().filter(Mob::isAlive).toList();
	}

	/** Takes the bodies out of the world. The army goes on without them. */
	void putAway() { letGo().forEach(Mob::discard); }
}
