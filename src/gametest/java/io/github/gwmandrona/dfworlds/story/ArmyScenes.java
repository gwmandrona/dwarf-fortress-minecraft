package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.living.Campaign;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Sets up armies for the test in the real client. */
public final class ArmyScenes {
	private static List<ArmyData.Army> sent = List.of();

	private ArmyScenes() {}

	private static Armies armies(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow().armies(); }

	/** Puts the player on the road between two peoples at war, with an army on its way to them, or two that will fight there. */
	public static void onTheRoad(ServerPlayer player, boolean battle) {
		ServerLevel level = player.level();
		level.getGameRules().set(HistoryRules.ARMIES, true, level.getServer());
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel story = living.story();
		Set<Integer> friendly = story.world().sites().stream().filter(s -> !Goods.peopleOf(story.history(), s).equals("GOBLIN")).map(Site::id).collect(Collectors.toCollection(HashSet::new));
		living.armies().all().forEach(living.armies()::remove);
		while (true) {
			Campaign campaign = living.muster(friendly, battle).orElseThrow();
			living.armies().all().forEach(living.armies()::remove);
			Road way = living.caravans().wayBetween(campaign.originId(), campaign.targetId()).orElse(null);
			if (way == null || way.length() < 500) {
				friendly.remove(campaign.originId());
				continue;
			}
			double middle = way.length() / 2;
			sent = living.armies().setOut(campaign, way, battle ? middle : -1, middle - 60, battle ? middle - 45 : 0);
			sent.forEach(a -> {
				a.stage = ArmyData.Stage.MARCHES;
				a.rested = true;
			});
			Road.Point at = way.at(middle - 15);
			BlockPos spot = SafeGround.near(level, story.ground(), at.x() + 4, at.z() + 4, 24).orElseThrow();
			player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 0, 0, true);
			return;
		}
	}

	private static Host host(ServerLevel level) { return sent.isEmpty() ? null : armies(level).hostOf(sent.getFirst()).orElse(null); }

	public static Entity captain(ServerLevel level) { return host(level) == null ? null : host(level).leader(); }
	public static boolean isInBattle(ServerLevel level) { return host(level) != null && host(level).inBattle; }
	public static boolean hasCamp(ServerLevel level) { return !ArmyData.of(level).tents.isEmpty(); }
	public static double travelled() { return sent.getFirst().travelled; }

	/** They rest for a while, right where they are. */
	public static void camp(ServerLevel level) {
		sent.getFirst().stage = ArmyData.Stage.CAMPS;
		sent.getFirst().rest = 4000;
		armies(level).skip(0);
	}

	/** Near the army, looking at its captain from this side, or from another one if something is in between. */
	public static void watch(ServerPlayer player, double ahead, double aside, double up) {
		double[][] sides = {{ahead, aside}, {ahead, -aside}, {aside, ahead}, {aside, -ahead}, {-ahead, aside}, {-ahead, -aside}, {ahead / 2, aside / 2}, {ahead / 2, -aside / 2}};
		for (double[] side : sides) {
			look(player, side[0], side[1], up);
			if (player.hasLineOfSight(captain(player.level())) && player.level().noCollision(player.getBoundingBox().inflate(0.6))) return;
		}
	}

	private static void look(ServerPlayer player, double ahead, double aside, double up) {
		Entity captain = captain(player.level());
		ArmyData.Army army = sent.getFirst();
		Road.Point next = army.way.at(army.travelled + 12);
		double dx = next.x() - captain.getX(), dz = next.z() - captain.getZ(), length = Math.max(1, Math.hypot(dx, dz));
		double x = captain.getX() + (dx * ahead - dz * aside) / length, z = captain.getZ() + (dz * ahead + dx * aside) / length;
		double y = Math.max(captain.getY(), SafeGround.top(player.level(), (int) Math.floor(x), (int) Math.floor(z)).getY()) + up;
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		double tx = captain.getX() - x, tz = captain.getZ() - z, ty = captain.getEyeY() - 0.4 - (y + player.getEyeHeight());
		player.teleportTo(player.level(), x, y, z, Set.of(), (float) Math.toDegrees(Math.atan2(-tx, tz)), (float) -Math.toDegrees(Math.atan2(ty, Math.hypot(tx, tz))), true);
	}
}
