package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.building.Waterfront;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.github.gwmandrona.dfworlds.story.Ports;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Traders, harbormasters and pirates for the tests. */
public final class SeaScenes {
	private static Ship mine;
	private static Raider raider;
	private static Voyage voyage;

	private SeaScenes() {}

	public static void prepare(ServerPlayer player) {
		player.level().getGameRules().set(HistoryRules.CARAVANS, true, player.level().getServer());
		SeaTrade.of(player.level()).quiet = true;
		SeaTrade.of(player.level()).harbors();
	}

	public static boolean isReady(ServerPlayer player) { return !SeaTrade.of(player.level()).harbors().isEmpty(); }

	/** A ship that comes in from her partner in a moment. @param before blocks she still has to go */
	public static void expect(ServerPlayer player, int site, double before) {
		SeaTrade trade = SeaTrade.of(player.level());
		Ports ports = trade.ports().orElseThrow();
		Harbor here = ports.harbors().of(site).orElseThrow(), there = trade.partners(ports, trade.harbors(), here).stream().max(java.util.Comparator.comparing(Harbor::large)).orElseThrow();
		Road way = trade.way(ports, there, here).join().orElseThrow();
		voyage = trade.send(ports, there, here, way, Math.max(0, way.length() - before));
	}

	/** Hovers beside the ship that is expected. */
	public static void beside(ServerPlayer player, double aside, double up, double along) {
		Ship ship = SeaTrade.of(player.level()).crewOf(voyage).orElseThrow().ship;
		Vec3 eye = ship.position().add(ship.outward(new Vec3(aside, up, along))), way = ship.position().add(0, 9, 0).subtract(eye);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), eye.x, eye.y, eye.z, Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
	}

	public static void above(ServerPlayer player, double before) {
		Road.Point at = voyage.way.at(voyage.way.length() - before);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(at.x() + 40, 85, at.z() + 10);
	}

	public static String voyage(ServerPlayer player) {
		Crew crew = SeaTrade.of(player.level()).crewOf(voyage).orElse(null);
		return voyage.name() + " " + voyage.kind + " " + voyage.left() + " to go, rests " + voyage.rest + ", " + (crew == null ? "on paper" : "at " + crew.ship.position() + " yaw " + crew.ship.getYRot() + " with " + crew.souls().size() + " souls");
	}

	public static Entity captain(ServerPlayer player) { return SeaTrade.of(player.level()).crewOf(voyage).orElseThrow().trader(); }

	public static void besideMaster(ServerPlayer player, int site) {
		Harbor harbor = HarborScenes.of(player, site);
		int[] spot = harbor.large() ? Waterfront.MASTER : Waterfront.SMALL_MASTER;
		player.getAbilities().flying = false;
		player.onUpdateAbilities();
		player.teleportTo(harbor.worldX(spot[0], spot[1] + 2) + 0.5, Harbor.LEVEL + 1, harbor.worldZ(spot[0], spot[1] + 2) + 0.5);
	}

	public static Villager master(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(16), v -> v.entityTags().contains("dfworlds.harbormaster")).stream().findFirst().orElse(null);
	}

	public static void look(ServerPlayer player, Entity at) {
		Vec3 way = at.getEyePosition().subtract(player.getEyePosition());
		player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), false);
	}

	public static void rich(ServerPlayer player) { Money.give(player, Coins.silver(9000)); }

	/** Goes on board of a ship of one's own in deep water, and meets pirates. */
	public static void hunted(ServerPlayer player, String kind) {
		player.setGameMode(GameType.SURVIVAL);
		player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 99999, 4));
		ShipScenes.launch(player, kind);
		mine = ShipScenes.ship();
		mine.setOwner(player.getUUID());
		ShipScenes.aboard(player, "deck");
		SeaTrade trade = SeaTrade.of(player.level());
		raider = trade.attack(mine, ShipKind.valueOf(kind), null);
	}


	public static String pirates() {
		if (raider == null) return "no pirates";
		return raider.ship().title() + " " + (int) raider.ship().distanceTo(mine) + " away, yaw " + raider.ship().getYRot() + " speed " + raider.ship().speed() + ", " + raider.crew().size() + " pirates, "
			+ raider.crew().stream().filter(p -> p.getVehicle() == mine).count() + " on board of mine, hull " + mine.strength() + ", age " + raider.ship().tickCount + " mine " + mine.tickCount + " time " + mine.level().getGameTime()
			+ " ticking " + ((ServerLevel) mine.level()).isPositionEntityTicking(raider.ship().blockPosition()) + " at " + raider.ship().position() + " removed " + raider.ship().isRemoved();
	}

	public static List<? extends LivingEntity> pirateCrew() { return raider.crew(); }

	public static Ship raiderShip() { return raider.ship(); }

	static BlockPos quay(ServerLevel level, int site) {
		Harbor harbor = Ports.of(level).orElseThrow().harbors().of(site).orElseThrow();
		return new BlockPos(harbor.worldX(0, 0), Harbor.LEVEL + 1, harbor.worldZ(0, 0));
	}

	static AABB around(BlockPos pos, int blocks) { return new AABB(pos).inflate(blocks); }
}
