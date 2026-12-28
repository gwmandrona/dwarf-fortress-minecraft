package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.scar.Scar;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import java.util.Comparator;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Finds old battlefields and the tracks of beasts, for the test in the real client. */
public final class ScarScenes {
	private ScarScenes() {}

	private static StoryLevel story(ServerPlayer player) { return StoryModule.storyOf(player.level()).orElseThrow(); }

	/** The scar with the most of this sort of thing, or the one of a slain beast. */
	private static Battleground find(ServerPlayer player, String sort) {
		StoryLevel story = story(player);
		return story.scars().stream().map(story::ground).max(Comparator.comparingLong((Battleground g) -> count(g, sort)).thenComparingInt(g -> g.pieces().size())).orElseThrow();
	}

	private static long count(Battleground ground, String sort) { return ground.pieces().stream().filter(p -> p.piece().sort().name().equals(sort)).count(); }

	/** From where the enemy came, over all of it. Returns what it is called. */
	public static String overlook(ServerPlayer player, String sort) {
		Scar scar = find(player, sort).scar();
		look(player, new BlockPos(scar.x(), story(player).ground().at(scar.x(), scar.z()), scar.z()), scar.turnX(12, 30), scar.turnZ(12, 30), 14);
		return story(player).remembrance().title(scar) + ", " + scar.x() + " " + scar.z();
	}

	/** Right in front of one thing of this sort. */
	public static void closeUp(ServerPlayer player, String sort, int away, int up) {
		Battleground ground = find(player, sort);
		Battleground.Placed placed = ground.pieces().stream().filter(p -> p.piece().sort() == ScarPlan.Sort.valueOf(sort)).min(Comparator.comparingDouble(p -> Math.abs(p.piece().x()) + Math.abs(p.piece().z()))).orElseThrow();
		look(player, placed.at(), ground.scar().turnX(away / 3, away), ground.scar().turnZ(away / 3, away), up);
	}

	private static void look(ServerPlayer player, BlockPos at, int dx, int dz, int up) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		int x = at.getX() + dx, z = at.getZ() + dz;
		double y = Math.max(at.getY(), story(player).dry().at(x, z)) + up;
		player.teleportTo(player.level(), x + 0.5, y, z + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)),
			(float) Math.toDegrees(Math.atan2(y + player.getEyeHeight() - at.getY() - 1, Math.hypot(dx, dz))), true);
	}

	/** Uses the nearest thing of this sort with an empty hand. */
	public static boolean read(ServerPlayer player, String sort) {
		return find(player, sort).pieces().stream().filter(p -> p.piece().sort().name().equals(sort)).min(Comparator.comparingDouble(p -> p.at().distSqr(player.blockPosition())))
			.filter(p -> p.blocks().keySet().stream().anyMatch(pos -> StoryModule.livingOf(player.level()).orElseThrow().bygones().read(player, pos))).isPresent();
	}
}
