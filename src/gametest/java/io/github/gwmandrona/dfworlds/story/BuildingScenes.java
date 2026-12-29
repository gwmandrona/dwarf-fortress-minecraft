package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Architect;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Decay;
import io.github.gwmandrona.dfworlds.building.Depths;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.fortress.Stock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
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
		Kind[] kinds = {Kind.TAVERN, Kind.LIBRARY, Kind.MARKET, Kind.GUILDHALL, Kind.MEAD_HALL, Kind.TOMB, Kind.SHRINE, Kind.TOWER, Kind.GATE, Kind.KEEP, Kind.TEMPLE, Kind.TRADING_HALL};
		int[][] sizes = {{29, 13, 2}, {29, 13, 2}, {29, 13, 2}, {13, 13, 2}, {13, 27, 2}, {13, 13, 1}, {9, 9, 1}, {13, 13, 6}, {13, 13, 3}, {29, 29, 3}, {25, 29, 3}, {29, 29, 2}};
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
		settlers(level, views, new BlockPos(-140, ground + 1, 60));
		int at = 40;
		for (Object[] old : new Object[][] {{Kind.LOST_HALL, 14, Region.OAK}, {Kind.LOST_HALL, 8, Region.SAND}, {Kind.BARROW, 10, Region.OAK}, {Kind.MAZE, 12, Region.JUNGLE}, {Kind.LAIR, 5, Region.OAK}}) {
			int half = (int) old[1];
			Look look = new Look(Culture.HUMAN, (Region) old[2], (Kind) old[0], 1, at);
			at += half;
			put(level, look, Architect.draw(look, 2 * half + 1, 2 * half + 1, 1), new BlockPos(at, ground, 60 - half));
			views.add(new View(old[0] + "-" + half, at + half + 0.5, ground + 8, 60 + half + 2, 140, 22, 60));
			at += half + 8;
		}
		tents(level, views, new BlockPos(0, ground + 1, 60));
		return views;
	}

	/** Only the trading halls: one of each people, a second one as they build it elsewhere, and one in the rock. */
	public static List<View> halls(ServerLevel level) {
		List<View> views = new ArrayList<>();
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, 0, 0) - 1, size = TradeFloor.SIZE, x = -120;
		Region[][] regions = {{Region.OAK, Region.SAND}, {Region.SPRUCE, Region.OAK}, {Region.OAK, Region.SPRUCE}, {Region.BADLANDS, Region.SPRUCE}};
		for (Culture culture : Culture.values()) {
			for (int second = 0; second < 2; second++) {
				Look look = new Look(culture, regions[culture.ordinal()][second], Kind.TRADING_HALL, 2, 7 * x + second);
				int z = -second * 70;
				put(level, look, Architect.draw(look, size, size, 2), new BlockPos(x, ground, z));
				String name = culture + (second == 0 ? "" : "-2");
				views.add(new View(name, x + 0.5 + 21, ground + 11, z + 31, 145, 12, 40));
				if (second == 0) {
					views.add(new View("front-" + name, x + 0.5, ground + 2, z + 34, 180, -6, 10));
					views.add(new View("in-" + name, x + 0.5, ground + 1, z + 11.5, 180, 0, 10));
					views.add(new View("stalls-" + name, x + 0.5, ground + 1, z - 5, 40, 0, 10));
				}
			}
			x += 60;
		}
		Look look = new Look(Culture.DWARF, Region.SPRUCE, Kind.TRADING_HALL, 2, 5);
		BlockPos rock = new BlockPos(x, ground, 0);
		for (BlockPos pos : BlockPos.betweenClosed(rock.offset(-18, 0, -18), rock.offset(18, 15, 18))) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		put(level, look, Depths.room(look, size, size, Decay.WHOLE), rock);
		views.add(new View("in-rock", x + 0.5, ground + 1, 11.5, 180, 0, 40));
		views.add(new View("stalls-rock", x + 0.5, ground + 1, -5, 40, 0, 10));
		return views;
	}

	/** Houses as settlers build them in a fortress of the player's. */
	private static void settlers(ServerLevel level, List<View> views, BlockPos at) {
		Stock stores = new Stock() {
			@Override
			public int count(String item) { return item.equals("spruce_log") || item.equals("glass_pane") ? 64 : 0; }

			@Override
			public void take(String item, int count) {}

			@Override
			public int put(String item, int count) { return 0; }
		};
		int x = 0;
		for (Object[] house : new Object[][] {{7, 7, 3, "stone_bricks"}, {13, 8, 4, "spruce_planks"}, {6, 10, 3, "cobblestone"}, {14, 14, 4, "bricks"}}) {
			Spot low = Groundwork.spotOf(at.offset(x, -1, -(int) house[1])), high = Groundwork.spotOf(at.offset(x + (int) house[0] - 1, -1, -1));
			Plan plan = Plan.of(PlanKind.HOUSE, new Plan.Click(low, Side.UP), new Plan.Click(high, Side.UP), (int) house[2], Side.SOUTH, (String) house[3]);
			plan.pieces().stream().filter(p -> p.part().isLaid()).forEach(p -> level.setBlockAndUpdate(Groundwork.posOf(p.at()), Groundwork.shape(plan, p, Groundwork.itemFor(plan, p, stores))));
			x += (int) house[0] + 4;
		}
		views.add(new View("settlers", at.getX() + 26.5, at.getY() + 8, at.getZ() + 15, 180, 20, 100));
		views.add(new View("settlers-side", at.getX() - 9, at.getY() + 6, at.getZ() + 8, -130, 15, 40));
	}

	private static void tents(ServerLevel level, List<View> views, BlockPos at) {
		Camps.longTent(at, Direction.NORTH, DyeColor.RED).forEach(level::setBlockAndUpdate);
		Camps.pavilion(at.east(12), Direction.NORTH, DyeColor.RED).forEach(level::setBlockAndUpdate);
		views.add(new View("tents", at.getX() + 6.5, at.getY() + 3, at.getZ() + 11, 180, 10, 100));
	}
}
