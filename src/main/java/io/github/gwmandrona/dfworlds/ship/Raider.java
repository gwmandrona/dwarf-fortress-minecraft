package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.terrain.Column;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Pirates who chase a ship, shoot at her, come alongside and board her. */
final class Raider implements Ship.Captain {
	private static final double GIVE_UP = 170, BOARDING = 4.5;
	private static final int LONGEST = 20 * 240, HOP = 26;
	private static final double SECOND_CHANCE = 0.7;

	final Ports.Gang gang;
	private final SeaTrade trade;
	private final Ship ship, target;
	private final @Nullable Crew victims;
	private final List<Mob> crew = new ArrayList<>();
	private final String captainName;
	private @Nullable Mob captain;
	/** Where their loot is buried, once that is known. */
	private final CompletableFuture<int[]> hoard;
	private int age, away, hopped, stuck, backing, tries;
	private float detour;
	private boolean beaten, hooked;

	private Raider(SeaTrade trade, Ship ship, Ship target, @Nullable Crew victims, Ports.Gang gang, long seed, CompletableFuture<int[]> hoard) {
		this.trade = trade;
		this.ship = ship;
		this.target = target;
		this.victims = victims;
		this.gang = gang;
		this.hoard = hoard;
		captainName = ShipNames.captain(seed);
	}

	/** Null if there is no room for them. */
	static @Nullable Raider appear(SeaTrade trade, ServerLevel level, Ports ports, Ports.Gang gang, ShipKind kind, int size, Ship target, @Nullable Crew victims, Vec3 at) {
		long seed = level.getRandom().nextLong() >>> 1;
		Vec3 way = target.position().subtract(at);
		Ship ship = Shipwright.make(level, kind, ports.lookOf(gang.site()), at.x, at.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)));
		ship.setTitle(ShipNames.of(seed, true));
		ship.setPilot();
		if (!ship.isFree(level) || !level.addFreshEntity(ship)) return null;
		Raider raider = new Raider(trade, ship, target, victims, gang, seed, trade.hideout(at));
		List<Vec3> posts = Crew.posts(ship);
		for (int i = 0; i <= size; i++) {
			Mob pirate = NamedCreatures.spawnBandit(level, ship.blockPosition().above(ship.hull().waterline + 3), null, gang.entity(), gang.race());
			if (pirate == null) continue;
			Vec3 post = i == 0 ? ship.hull().nearestStand(ship.helmSpot()) : posts.get((i - 1) * posts.size() / Math.max(1, size));
			if (!ship.board(pirate, post)) {
				pirate.discard();
				continue;
			}
			pirate.setCustomName(Component.literal(i == 0 ? raider.captainName : "Pirate"));
			if (i == 0) {
				raider.captain = pirate;
				pirate.getAttribute(Attributes.MAX_HEALTH).setBaseValue(44);
				pirate.setHealth(44);
				pirate.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
			}
			raider.crew.add(pirate);
		}
		ship.setCaptain(raider, true);
		List<SimpleContainer> holds = ship.hull().holds();
		if (!holds.isEmpty()) {
			SimpleContainer chest = holds.getFirst();
			Money.stacks(Coins.silver(30 + size * 12 + level.getRandom().nextInt(40)), gang.name()).forEach(chest::addItem);
			chest.addItem(new ItemStack(ShipBlocks.BOLT, 6 + level.getRandom().nextInt(8)));
		}
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(target) > 64) continue;
			player.sendSystemMessage(Component.literal("Black sails! " + ship.title() + " is after " + (victims == null ? "you" : target.title()) + ", " + Compass.describe((int) (at.x - player.getX()), (int) (at.z - player.getZ())) + ".")
				.withStyle(ChatFormatting.RED));
			player.level().playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.8F, 0.8F);
		}
		return raider;
	}

	Ship ship() { return ship; }

	/** Those who still fight. */
	List<Mob> crew() { return crew.stream().filter(Mob::isAlive).toList(); }

	boolean has(Entity entity) { return crew.contains(entity); }

	boolean isBeaten() { return beaten; }

	/** Everyone on board of the ship they are after who is worth a blow. */
	private List<LivingEntity> prey() {
		List<LivingEntity> prey = new ArrayList<>();
		for (Ship there : List.of(target, ship)) {
			for (Entity entity : there.getPassengers()) {
				if (entity instanceof ServerPlayer player && player.isAlive() && !player.isCreative() && !player.isSpectator() || entity instanceof Mob mob && mob.isAlive() && !crew.contains(mob) && !(mob instanceof net.minecraft.world.entity.animal.Animal)) prey.add((LivingEntity) entity);
			}
		}
		return prey;
	}

	@Override
	public void tick(Ship ship, ServerLevel level) {
		age++;
		List<Mob> left = crew();
		if (left.isEmpty()) {
			win(level, null);
			ship.order(Ship.STOP, 0);
			return;
		}
		List<LivingEntity> prey = prey();
		boolean over = target.isRemoved() || target.isSinking() || prey.isEmpty();
		if (over || age > LONGEST || target.distanceTo(ship) > GIVE_UP) {
			leave(level);
			return;
		}
		away = 0;
		if (age % 10 == 0) choose(left, prey);
		if (left.stream().anyMatch(p -> p.getVehicle() == ship)) {
			chase(level);
			// They want her freight, so they do not sink her.
			if (target.strength() > target.soundness() * 0.35F) Gunnery.shoot(level, ship, target, left.stream().filter(p -> p.getVehicle() == ship).toList());
			if (age % HOP == 0) hop(level, left);
		} else {
			ship.order(Ship.STOP, 0);
		}
	}

	private void choose(List<Mob> left, List<LivingEntity> prey) {
		for (Mob pirate : left) {
			LivingEntity foe = prey.stream().filter(e -> e.getVehicle() == pirate.getVehicle()).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(pirate))).orElse(null);
			if (foe == null) foe = prey.stream().filter(e -> e.distanceTo(pirate) < 20).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(pirate))).orElse(null);
			if (foe != pirate.getTarget()) pirate.setTarget(foe);
		}
	}

	/** Steers for the side of the other ship. */
	private void chase(ServerLevel level) {
		double beams = (ship.hull().sizeX + target.hull().sizeX) / 2.0 + 1.8, half = (ship.hull().sizeZ + target.hull().sizeZ) / 2.0;
		Vec3 here = target.inward(ship.position().subtract(target.position()));
		double side = here.x >= 0 ? 1 : -1, end = here.z >= 0 ? 1 : -1;
		// Before her bow or behind her stern there is no way to her side but around.
		boolean around = Math.abs(here.z) > half * 0.55 && Math.abs(here.x) < beams + 2.5;
		Vec3 goal = target.position().add(target.outward(around ? new Vec3(side * (beams + 9), 0, end * Math.max(half * 0.7, Math.abs(here.z) - 12)) : new Vec3(side * beams, 0, target.speed() * 14))), way = goal.subtract(ship.position()).multiply(1, 0, 1);
		double distance = way.horizontalDistance();
		float yaw;
		int sails;
		if (around || distance > 13) {
			yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
			sails = distance > 34 ? Ship.FULL : Ship.HALF;
		} else {
			// Side by side, at the same speed. A ship that lies still can also be met head to tail.
			boolean turned = Math.abs(target.speed()) < 0.1 && Math.abs(Mth.wrapDegrees(target.getYRot() - ship.getYRot())) > 90;
			Vec3 off = target.inward(way);
			if (Math.abs(target.speed() - (turned ? -1 : 1) * ship.speed()) < 0.22 && Math.abs(off.z) < 9) {
				// They throw hooks and pull the ships together.
				if (!hooked) for (ServerPlayer player : players(level)) player.sendOverlayMessage(Component.literal("They throw grappling hooks!").withStyle(ChatFormatting.RED));
				hooked = true;
				ship.haul(level, target.outward(new Vec3(Math.clamp(off.x, -0.05, 0.05), 0, Math.clamp(off.z, -0.02, 0.02))), Math.clamp(Mth.wrapDegrees(target.getYRot() + (turned ? 180 : 0) - ship.getYRot()), -0.5F, 0.5F));
			}
			yaw = target.getYRot() + (turned ? 180 : 0) - (float) (off.x * (turned ? -3 : 3));
			double wanted = turned ? -off.z * 0.02 : Math.abs(target.speed()) + off.z * 0.02;
			sails = wanted > 0.3 ? Ship.FULL : wanted > 0.13 ? Ship.HALF : wanted > 0.04 ? Ship.OARS : wanted < -0.05 ? Ship.BACK : Ship.STOP;
		}
		float turn = Mth.wrapDegrees(yaw - ship.getYRot());
		if (isShoal(ship.position(), ship.getYRot(), 30)) {
			boolean left = isShoal(ship.position(), ship.getYRot() - 40, 34);
			turn = left ? 60 : -60;
			sails = Math.min(sails, Ship.HALF);
		}
		// Whoever touches something backs off and tries again.
		if (age < backing) {
			sails = Ship.BACK;
		} else if (age < backing + 90 && backing > 0) {
			// Not the same way again.
			turn = Mth.wrapDegrees(detour - ship.getYRot());
			sails = Ship.HALF;
		} else {
			stuck = sails >= Ship.HALF && Math.abs(ship.speed()) < 0.06 ? stuck + 1 : Math.max(0, stuck - 1);
			if (stuck > 50) {
				stuck = 0;
				backing = age + 100;
				tries++;
				detour = ship.getYRot() + (tries % 2 == 0 ? 55 : -55);
			}
		}
		ship.order(sails, Math.clamp(turn / 22, -1, 1));
	}

	private boolean isShoal(Vec3 at, float yaw, double ahead) {
		double a = Math.toRadians(yaw);
		return trade.ports().map(ports -> {
			Column column = ports.terrain().column((int) (at.x - Math.sin(a) * ahead), (int) (at.z + Math.cos(a) * ahead));
			return column.feature() != Column.Feature.OCEAN || column.groundY() > Harbor.DEEP + 1;
		}).orElse(false);
	}

	/** One of them jumps over when the ships are close. */
	private void hop(ServerLevel level, List<Mob> left) {
		if (Math.abs(target.speed() - ship.speed()) > 0.3) return;
		long over = left.stream().filter(p -> p.getVehicle() == target).count();
		if (over >= Math.max(1, Math.ceil(crew.size() * 0.75))) return;
		Mob boldest = null;
		Vec3 landing = null;
		double least = BOARDING;
		for (Mob pirate : left) {
			if (pirate.getVehicle() != ship || pirate == captain && left.size() > 1) continue;
			// They only need to get to the rail, so the nearest one is as good as there.
			for (Vec3 rail : List.of(pirate.position(), ship.toWorld(new Vec3(ship.toLocal(target.position()).x > ship.hull().sizeX / 2.0 ? ship.hull().sizeX - 0.5 : 0.5, 0, ship.toLocal(pirate.position()).z)))) {
				Vec3 at = target.toLocal(rail), edge = new Vec3(Math.clamp(at.x, 0.5, target.hull().sizeX - 0.5), target.hull().waterline + 2, Math.clamp(at.z, 0.5, target.hull().sizeZ - 0.5));
				double gap = Math.hypot(at.x - edge.x, at.z - edge.z);
				if (gap >= least) continue;
				Vec3 stand = target.hull().nearestStand(edge);
				if (stand == null || stand.y < target.hull().waterline + 1) continue;
				least = gap;
				boldest = pirate;
				landing = stand;
			}
		}
		if (boldest == null) return;
		boldest.stopRiding();
		if (!target.board(boldest, landing)) return;
		level.playSound(null, boldest.blockPosition(), SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1.2F, 0.9F);
		if (hopped++ == 0) for (ServerPlayer player : players(level)) player.sendOverlayMessage(Component.literal("They are boarding!").withStyle(ChatFormatting.RED));
	}

	private List<ServerPlayer> players(ServerLevel level) { return level.players().stream().filter(p -> p.distanceTo(ship) < 72 || p.distanceTo(target) < 48).toList(); }

	/** Nobody is left to rob, or they had enough. */
	private void leave(ServerLevel level) {
		if (away++ == 0) for (ServerPlayer player : players(level)) player.sendSystemMessage(Component.literal(ship.title() + " turns away.").withStyle(ChatFormatting.GRAY));
		trade.free(victims, false);
		float yaw = (float) Math.toDegrees(Math.atan2(-(ship.getX() - target.getX()), ship.getZ() - target.getZ()));
		ship.order(Ship.FULL, Math.clamp(Mth.wrapDegrees(yaw - ship.getYRot()) / 22, -1, 1));
		if (level.getNearestPlayer(ship, away > 1200 ? 24 : 90) == null) putAway();
	}

	/** Somebody of them died. */
	void died(ServerLevel level, LivingEntity dead, @Nullable ServerPlayer killer) {
		if (dead == captain) {
			Vec3 at = dead.position();
			ServerPlayer winner = killer != null ? killer : players(level).stream().findFirst().orElse(null);
			if (winner != null) reward(level, dead, winner);
		}
		if (crew().isEmpty()) win(level, killer);
	}

	private void reward(ServerLevel level, LivingEntity dead, ServerPlayer winner) {
		Money.stacks(Coins.silver(25 + level.getRandom().nextInt(35)), gang.name()).forEach(coins -> dead.spawnAtLocation(level, coins));
		int[] where = hoard.isDone() && !hoard.isCompletedExceptionally() ? hoard.join() : null;
		if (where == null || level.getRandom().nextDouble() > SECOND_CHANCE) return;
		dead.spawnAtLocation(level, Treasures.map(level, where[0], where[1], captainName));
		winner.sendSystemMessage(Component.literal(captainName + " carried a map with a red cross on it.").withStyle(ChatFormatting.GOLD));
	}

	private void win(ServerLevel level, @Nullable ServerPlayer killer) {
		if (beaten) return;
		beaten = true;
		trade.free(victims, true);
		for (ServerPlayer player : players(level)) {
			trade.thank(player);
			player.sendSystemMessage(Component.literal("The pirates are beaten. " + (ship.isRemoved() || ship.isSinking() ? "" : "Take the helm of " + ship.title() + ", and she is yours.")).withStyle(ChatFormatting.GOLD));
		}
	}

	@Override
	public void lost(Ship ship, @Nullable Entity by) {
		if (!(ship.level() instanceof ServerLevel level)) return;
		ServerPlayer winner = by instanceof ServerPlayer player ? player : players(level).stream().findFirst().orElse(null);
		if (captain != null && captain.isAlive() && winner != null) reward(level, captain, winner);
		win(level, winner);
		crew().stream().filter(p -> p.getVehicle() == ship).forEach(Entity::discard);
	}

	void putAway() {
		trade.free(victims, false);
		crew().forEach(Entity::discard);
		if (ship.captain() == this) ship.discard();
	}
}
