package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Architect;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Buildings side by side on flat land, for pictures. */
public final class BuildingScenes {
	public record View(String name, double x, double y, double z, float yaw, float pitch, int ticks) {}

	private BuildingScenes() {}

	private static void put(ServerLevel level, Look look, Drawing drawing, BlockPos at) {
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Masonry.lay(look, drawing, (x, y, z) -> at.offset(x, y, z), net.minecraft.world.level.block.Rotation.NONE, blocks::put);
		blocks.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
	}

	public static List<View> build(ServerLevel level) {
		List<View> views = new ArrayList<>();
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, 0, 0) - 1;
		int row = 0;
		Kind[] kinds = {Kind.TAVERN, Kind.LIBRARY, Kind.MARKET, Kind.GUILDHALL, Kind.MEAD_HALL, Kind.TOMB, Kind.SHRINE, Kind.TOWER, Kind.GATE, Kind.KEEP, Kind.TEMPLE};
		int[][] sizes = {{29, 13, 2}, {29, 13, 2}, {29, 13, 2}, {13, 13, 2}, {13, 27, 2}, {13, 13, 1}, {9, 9, 1}, {13, 13, 6}, {13, 13, 3}, {29, 29, 3}, {25, 29, 3}};
		for (Culture culture : Culture.values()) {
			int x = -140;
			for (int i = 0; i < kinds.length; i++) {
				Look look = new Look(culture, culture == Culture.ELF ? Region.OAK : Region.SPRUCE, kinds[i], 2, 100 * row + i);
				int hx = sizes[i][0] / 2, hz = sizes[i][1] / 2, z = -row * 90 - hz;
				x += hx;
				put(level, look, Architect.draw(look, sizes[i][0], sizes[i][1], sizes[i][2]), new BlockPos(x, ground, z));
				String name = culture + "-" + kinds[i];
				int back = hx > 10 ? 22 : 16;
				views.add(new View(name, x + 0.5 + hx + 3, ground + 7 + sizes[i][2], -row * 90 + back, 148, 13, 10));
				if (culture == Culture.HUMAN || i < 4) views.add(new View("in-" + name, x + 0.5, ground + 1, z + Math.min(hz - 2, 5) + 0.5, hx > 10 ? 150 : 170, 0, 5));
				x += hx + 6;
			}
			row++;
		}
		return views;
	}
}
