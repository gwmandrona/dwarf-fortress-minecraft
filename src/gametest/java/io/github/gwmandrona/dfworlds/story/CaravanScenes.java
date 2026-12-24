package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.caravan.Commerce;
import io.github.gwmandrona.dfworlds.caravan.Holdup;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/** Sets up caravans for the test in the real client. */
public final class CaravanScenes {
	private static CaravanData.Caravan caravan;

	private CaravanScenes() {}

	private static Caravans caravans(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow().caravans(); }

	/** Puts the player halfway between two towns, with a caravan on its way to them. Each number gives another pair of towns. */
	public static void onTheRoad(ServerPlayer player, int number) {
		ServerLevel level = player.level();
		level.getGameRules().set(HistoryRules.CARAVANS, true, level.getServer());
		Caravans caravans = caravans(level);
		caravans.quiet = true;
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		Random random = new Random(number);
		List<Integer> towns = story.world().sites().stream().map(s -> s.id()).filter(id -> story.residents().of(id).size() >= 5).toList();
		for (int attempt = 0; attempt < 100; attempt++) {
			Commerce.Trip trip = caravans.commerce().from(towns.get(random.nextInt(towns.size())), random).orElse(null);
			Road way = trip == null ? null : caravans.wayBetween(trip.from().id(), trip.to().id()).orElse(null);
			if (way == null || way.length() < 700) continue;
			caravan = caravans.send(trip.from().id(), trip.to().id(), way, way.length() / 2 - 40);
			caravan.holdup = null;
			Road.Point at = way.at(way.length() / 2);
			BlockPos spot = SafeGround.near(level, story.ground(), at.x() + 4, at.z() + 4, 24).orElseThrow();
			player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 0, 0, true);
			return;
		}
		throw new IllegalStateException("No road between two towns");
	}

	public static Entity trader(ServerLevel level) { return caravans(level).trainOf(caravan).map(Train::trader).orElse(null); }

	/** Beside the caravan, looking at it from this side, or from another one if something is in between. */
	public static void watch(ServerPlayer player, double ahead, double aside, double up) {
		double[][] sides = {{ahead, aside}, {ahead, -aside}, {aside, ahead}, {aside, -ahead}, {-ahead, aside}, {-ahead, -aside}, {ahead / 2, aside / 2}, {ahead / 2, -aside / 2}};
		for (double[] side : sides) {
			look(player, side[0], side[1], up);
			if (player.hasLineOfSight(trader(player.level())) && player.level().noCollision(player.getBoundingBox().inflate(0.6))) return;
		}
	}

	private static void look(ServerPlayer player, double ahead, double aside, double up) {
		Entity trader = trader(player.level());
		Road.Point next = caravan.way.at(caravan.travelled + 12);
		double dx = next.x() - trader.getX(), dz = next.z() - trader.getZ(), length = Math.max(1, Math.hypot(dx, dz));
		double x = trader.getX() + (dx * ahead - dz * aside) / length, z = trader.getZ() + (dz * ahead + dx * aside) / length;
		double y = Math.max(trader.getY(), SafeGround.top(player.level(), (int) Math.floor(x), (int) Math.floor(z)).getY()) + up;
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		double tx = trader.getX() - x, tz = trader.getZ() - z, ty = trader.getY() + 0.8 - (y + player.getEyeHeight());
		player.teleportTo(player.level(), x, y, z, Set.of(), (float) Math.toDegrees(Math.atan2(-tx, tz)), (float) -Math.toDegrees(Math.atan2(ty, Math.hypot(tx, tz))), true);
	}

	public static double travelled() { return caravan.travelled; }
	public static boolean isInMarket() { return caravan.isResting() && !caravan.homeward; }

	/** Robbers come out a few steps further on. */
	public static void ambush(ServerLevel level) {
		Road.Point at = caravan.position();
		caravan.holdup = Holdup.robbers(StoryModule.storyOf(level).orElseThrow().history(), caravan.travelled + 3, at.x(), at.z());
	}

	public static List<Mob> foes(ServerLevel level) { return caravans(level).trainOf(caravan).map(Train::foes).orElse(List.of()).stream().filter(Mob::isAlive).toList(); }
	public static boolean isFighting(ServerLevel level) { return caravans(level).trainOf(caravan).filter(Train::isFighting).isPresent(); }

	/** The caravan is almost where it is going, and the player is there. */
	public static void nearTown(ServerPlayer player) {
		caravan.travelled = caravan.way.length() - 60;
		caravan.holdup = null;
		StoryLevel.PlacedSite town = StoryModule.storyOf(player.level()).orElseThrow().place(caravan.market).orElseThrow();
		BlockPos middle = SafeGround.top(player.level(), town.centerX() + 5, town.centerZ() + 5);
		player.teleportTo(player.level(), middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5, Set.of(), 135, 10, true);
	}
}
