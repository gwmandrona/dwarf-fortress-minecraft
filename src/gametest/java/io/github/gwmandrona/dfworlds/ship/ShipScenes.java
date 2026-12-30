package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Puts ships and players where the tests need them. */
public final class ShipScenes {
	private static Vec3 sea;
	private static Ship ship;

	private ShipScenes() {}

	/** Deep water with room for a large ship, near the town of Goldenwood in the sample world. */
	static Vec3 sea(ServerLevel level) {
		DfTerrain land = ExportTerrain.of(level).orElseThrow().terrain();
		for (int away = 0; away < 3000; away += 32) {
			for (int turn = 0; turn < 24; turn++) {
				int x = 544 + (int) (away * Math.cos(turn * Math.PI / 12)), z = 2336 + (int) (away * Math.sin(turn * Math.PI / 12));
				boolean deep = true;
				for (int dx = -48; dx <= 48 && deep; dx += 16) for (int dz = -48; dz <= 48 && deep; dz += 16) deep = land.column(x + dx, z + dz).groundY() < 50;
				if (deep) return new Vec3(x, 100, z);
			}
		}
		throw new IllegalStateException("There is no deep water");
	}

	static Ship ship() { return ship; }

	public static void toSea(ServerPlayer player) {
		sea = sea(player.level());
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(sea.x, sea.y, sea.z);
	}

	public static void launch(ServerPlayer player, String kind) {
		if (ship != null) ship.discard();
		ServerLevel level = player.level();
		ship = Shipwright.make(level, ShipKind.valueOf(kind), new Look(Culture.HUMAN, Region.OAK, Kind.HOME, 1, 5), sea.x, sea.z, 30);
		ship.setTitle("The Gray Gull");
		if (!ship.isFree(level)) throw new IllegalStateException("The ship does not fit here");
		level.addFreshEntity(ship);
	}

	/** Looks at the ship from outside. All three numbers are parts of her length, along her axis last. */
	public static void view(ServerPlayer player, double aside, double up, double along) {
		if (player.isPassenger()) player.stopRiding();
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		int length = ship.hull().sizeZ;
		Vec3 eye = ship.position().add(ship.outward(new Vec3(aside * length, ship.hull().waterline + 3 + up * length * 0.6, along * length)));
		Vec3 way = ship.position().add(0, ship.hull().sizeY * 0.42, 0).subtract(eye);
		player.teleportTo(player.level(), eye.x, eye.y - player.getEyeHeight(), eye.z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
			(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
	}

	public static void aboard(ServerPlayer player, String where) {
		player.getAbilities().flying = false;
		player.onUpdateAbilities();
		if (player.isPassenger()) player.stopRiding();
		Hull hull = ship.hull();
		Vec3 at = switch (where) {
			case "helm" -> hull.nearestStand(ship.helmSpot());
			case "deck" -> hull.nearestStand(new Vec3(hull.sizeX / 2.0 + 2, hull.waterline + 2, hull.sizeZ * 0.36));
			default -> hull.nearestStand(new Vec3(hull.sizeX / 2.0, 1, hull.sizeZ * 0.62));
		};
		ship.board(player, at);
		player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ(), java.util.Set.of(), ship.getYRot() + (where.equals("hold") ? 180 : 0), where.equals("helm") ? 45 : 5, false);
		if (player.getVehicle() != ship) ship.board(player, at);
	}

	public static String report(ServerPlayer player) {
		return "at " + ship.position() + ", speed " + ship.speed() + ", sails " + ship.sails() + ", player " + (player.getVehicle() == ship ? "on board at " + ship.rider(player).body.at() : "not on board");
	}
}
