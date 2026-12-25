package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Wilderness;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds land that changes, for the tests here and the one in the real client. */
public final class WildsScenes {
	/** Blocks around a spot that have to be plain land of one tile. */
	private static final int REACH = 40;

	private WildsScenes() {}

	static LivingWorld living(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow(); }

	/** Open land of this biome with no place near, in the middle of a tile. The nearest to the origin comes first. */
	public static BlockPos land(ServerLevel level, Predicate<String> biome, Predicate<Coord> tile) {
		StoryLevel story = living(level).story();
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		int half = Math.max(terrain.scale().widthTiles(), terrain.scale().heightTiles()) * 128;
		List<BlockPos> all = new ArrayList<>();
		for (int x = -half + 128; x < half; x += 64) {
			for (int z = -half + 128; z < half; z += 64) all.add(new BlockPos(x, 0, z));
		}
		all.sort(Comparator.comparingDouble(p -> Math.hypot(p.getX(), p.getZ())));
		for (BlockPos pos : all) {
			Column middle = terrain.column(pos.getX(), pos.getZ());
			Coord at = new Coord(middle.tileX(), middle.tileY());
			if (!biome.test(middle.biome()) || !tile.test(at)) continue;
			boolean plain = story.places().stream().noneMatch(p -> p.distance(pos.getX(), pos.getZ()) < p.plan().radius() + 160);
			for (int dx = -REACH; dx <= REACH && plain; dx += 8) {
				for (int dz = -REACH; dz <= REACH && plain; dz += 8) {
					Column column = terrain.column(pos.getX() + dx, pos.getZ() + dz);
					plain = column.feature() == Column.Feature.LAND && column.tileX() == at.x() && column.tileY() == at.y() && column.biome().equals(middle.biome());
				}
			}
			if (plain) return pos.atY(middle.surfaceY());
		}
		throw new IllegalStateException("No such land");
	}

	public static boolean isDone(ServerLevel level, BlockPos middle, int chunks) {
		for (int x = -chunks; x <= chunks; x++) {
			for (int z = -chunks; z <= chunks; z++) {
				var chunk = level.getChunkSource().getChunkNow((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
				if (chunk == null || !Landscape.isDone(level, chunk)) return false;
			}
		}
		return true;
	}

	public static boolean shift(ServerPlayer player, String how) { return living(player.level()).wilds().shiftHere(player, how); }

	/** Kills the beast of this land where nobody sees it, as if this player had done it. */
	public static void slay(ServerPlayer player, BlockPos at) {
		int beast = living(player.level()).wilds().now().claimOf(Landscape.tileAt(player.level(), at.getX(), at.getZ())).map(Wilderness.Claim::beast).orElseThrow();
		StoryData.of(player.level()).add(new Deed(Deed.Kind.SLEW, beast, -1, living(player.level()).story().year(), player.getGameProfile().name()));
		living(player.level()).wilds().changed(living(player.level()).wilds().now());
	}

	public static boolean hunt(ServerPlayer player) { return living(player.level()).wilds().prowler().set(player); }

	public static Mob hunter(ServerLevel level) { return living(level).wilds().prowler().body(); }

	public static void look(ServerPlayer player, BlockPos at, int dx, int dz, int up) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.level().getChunk(at.getX() + dx >> 4, at.getZ() + dz >> 4);
		int ground = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX() + dx, at.getZ() + dz);
		double y = Math.max(at.getY(), ground) + up;
		player.teleportTo(player.level(), at.getX() + dx + 0.5, y, at.getZ() + dz + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)),
			(float) Math.toDegrees(Math.atan2(y + player.getEyeHeight() - at.getY() - 2, Math.hypot(dx, dz))), true);
	}
}
