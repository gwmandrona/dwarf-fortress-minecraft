package io.github.gwmandrona.dfworlds.terrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.terrain.Column.Feature;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DfTerrainTest {
	private static final DfWorld WORLD = SyntheticWorld.create();
	private static final DfTerrain TERRAIN = new DfTerrain(WORLD, 1);
	private static final int HEIGHT = DfTerrain.MAX_Y - DfTerrain.MIN_Y;

	private static Column centre(WorldTile tile) {
		int[] block = TERRAIN.centreOf(new Coord(tile.x(), tile.y()));
		return TERRAIN.column(block[0], block[1]);
	}

	@Test
	void seaAndLandMatchTheExport() {
		int wrong = 0;
		for (WorldTile tile : WORLD.tiles()) {
			if (tile.biome().isOcean() != (centre(tile).feature() == Feature.OCEAN)) {
				wrong++;
			}
		}
		assertEquals(0, wrong);
	}

	@Test
	void higherTilesGiveHigherGround() {
		double low = 0;
		double high = 0;
		int lows = 0;
		int highs = 0;
		for (WorldTile tile : WORLD.tiles()) {
			if (tile.elevation() >= 100 && tile.elevation() < 115) {
				low += centre(tile).groundY();
				lows++;
			} else if (tile.elevation() > 200) {
				high += centre(tile).groundY();
				highs++;
			}
		}
		assertTrue(high / highs > low / lows + 60, "mountains " + high / highs + ", lowland " + low / lows);
	}

	@Test
	void riversNeverRunUphill() {
		TerrainInput in = TerrainInput.from(WORLD);
		Hydrology water = new Hydrology(in);
		int links = 0;
		for (int i = 0; i < in.riverDirs.length; i++) {
			int down = water.downTile(in, i);
			if (down >= 0) {
				links++;
				assertTrue(water.riverLevel[down] <= water.riverLevel[i]);
			}
		}
		assertTrue(links > 50);
	}

	/** Water with lower open ground beside it would flood the land once Minecraft updates it. */
	@Test
	void waterStaysBetweenItsBanks() {
		assertNoLeaks(TERRAIN, WORLD);
	}

	@Test
	void waterStaysBetweenItsBanksInTheSampleWorld() {
		DfWorld sample = new ExportLibrary(Path.of("no-exports-here")).load(ExportLibrary.SAMPLE);
		assertNoLeaks(new DfTerrain(sample, 5), sample);
	}

	private static void assertNoLeaks(DfTerrain terrain, DfWorld world) {
		List<String> leaks = new ArrayList<>();
		int wet = 0;
		int reach = terrain.scale().blockX(world.width() - 2);
		for (int z = -reach; z < reach; z += 7) {
			for (int x = -reach; x < reach; x++) {
				Column here = terrain.column(x, z);
				if (here.feature() != Feature.RIVER && here.feature() != Feature.LAKE) {
					continue;
				}
				wet++;
				for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					Column next = terrain.column(x + side[0], z + side[1]);
					boolean leak = next.isWater() ? here.waterY() - next.waterY() > 4 : next.groundY() < here.waterY();
					if (leak) {
						leaks.add(x + "," + z + " " + here + " beside " + next);
					}
				}
			}
		}
		assertTrue(wet > 1000);
		assertTrue(leaks.isEmpty(), leaks.size() + " of " + wet + ", such as " + leaks.stream().limit(5).toList());
	}

	@Test
	void greatRiversHoldTheirWater() {
		assertNoLeaks(new DfTerrain(SyntheticWorld.withGreatRivers(), 1), SyntheticWorld.withGreatRivers());
	}

	@Test
	void riversAreAsWideAsInTheGame() {
		assertEquals(5.6, riverWidth(4000), 1);
		assertEquals(24, riverWidth(20000), 2);
		assertEquals(47, riverWidth(90000), 2);
	}

	/** A straight river from north to south across a flat world. */
	private static double riverWidth(int flow) {
		TerrainInput in = new TerrainInput(9, 9);
		for (int i = 0; i < 81; i++) {
			in.biome[i] = Biome.GRASSLAND_TEMPERATE.ordinal();
			in.elevation[i] = 110;
			if (i % 9 == 4) {
				in.riverDirs[i] = TerrainInput.NORTH | TerrainInput.SOUTH;
				in.riverFlow[i] = flow;
			}
		}
		DfTerrain[] terrains = new DfTerrain[8];
		for (int seed = 0; seed < 8; seed++) {
			terrains[seed] = new DfTerrain(in, new WorldScale(9, 9, 256), seed);
		}
		// Bends squeeze and stretch a river, so this is an average over many places and several worlds.
		double sum = 0;
		int rows = 0;
		for (int k = 0; k < 160; k++) {
			DfTerrain terrain = terrains[k % 8];
			int z = -500 + k * 6;
			int west = -200;
			while (!terrain.column(west, z).isWater()) {
				west++;
			}
			int east = west;
			while (terrain.column(east, z).isWater()) {
				east++;
			}
			// The river can cross the row at a slant, so measure to the nearest bank instead of along the row.
			int middle = (west + east) / 2;
			double nearest = Double.MAX_VALUE;
			for (int dz = -40; dz <= 40; dz++) {
				for (int dx = -40; dx <= 40; dx++) {
					if (Math.hypot(dx, dz) < nearest && !terrain.column(middle + dx, z + dz).isWater()) {
						nearest = Math.hypot(dx, dz);
					}
				}
			}
			sum += 2 * nearest;
			rows++;
		}
		return sum / rows;
	}

	@Test
	void columnsAreSolidFromBedrockUpAndHoldEveryLayer() {
		Block[] out = new Block[HEIGHT];
		boolean lava = false;
		int[] open = new int[3];
		for (int x = -2000; x < 2000; x += 37) {
			for (int z = -2000; z < 2000; z += 41) {
				Column column = TERRAIN.column(x, z);
				TERRAIN.fill(x, z, column, out);
				assertEquals(Block.BEDROCK, out[0]);
				if (column.feature() == Feature.OCEAN) {
					assertEquals(Block.WATER, out[DfTerrain.SEA_LEVEL - DfTerrain.MIN_Y]);
				}
				assertEquals(Block.AIR, out[Math.min(TERRAIN.highestBlock(column) + 1, DfTerrain.MAX_Y - 1) - DfTerrain.MIN_Y]);
				lava |= out[-215 - DfTerrain.MIN_Y] == Block.LAVA;
				for (int layer = 0; layer < 3; layer++) {
					Block middle = out[8 - 74 * layer - DfTerrain.MIN_Y];
					if (middle == Block.AIR) {
						open[layer]++;
					}
				}
			}
		}
		assertTrue(lava);
		for (int layer = 0; layer < 3; layer++) {
			assertTrue(open[layer] > 1000, "cavern " + (layer + 1) + " is open in " + open[layer] + " of 10800 columns");
		}
	}

	@Test
	void cavernsKeepToTheirExportedExtent() {
		Block[] out = new Block[HEIGHT];
		int x = TERRAIN.scale().blockX(10);
		for (int z = -1500; z < 1500; z += 11) {
			TERRAIN.fill(x, z, TERRAIN.column(x, z), out);
			assertFalse(out[12 - DfTerrain.MIN_Y] == Block.AIR, "open at " + z);
		}
	}

	@Test
	void volcanoHoldsItsLava() {
		int[] centre = TERRAIN.centreOf(SyntheticWorld.VOLCANO);
		Column crater = TERRAIN.column(centre[0], centre[1]);
		assertEquals(Feature.CRATER, crater.feature());
		for (int dz = -20; dz <= 20; dz++) {
			for (int dx = -20; dx <= 20; dx++) {
				Column next = TERRAIN.column(centre[0] + dx, centre[1] + dz);
				boolean touching = next.feature() != Feature.CRATER
					&& TERRAIN.column(centre[0] + dx - Integer.signum(dx), centre[1] + dz).feature() == Feature.CRATER;
				assertTrue(!touching || next.groundY() > crater.groundY());
			}
		}
		Block[] out = new Block[HEIGHT];
		TERRAIN.fill(centre[0], centre[1], crater, out);
		assertEquals(Block.LAVA, out[crater.groundY() - DfTerrain.MIN_Y]);
		assertEquals(Block.LAVA, out[-DfTerrain.MIN_Y]);
	}

	@Test
	void townGroundIsGentle() {
		WorldScale.Area area = TERRAIN.scale().areaOf(WORLD.site(1));
		int low = Integer.MAX_VALUE;
		int high = Integer.MIN_VALUE;
		for (int z = area.minZ(); z <= area.maxZ(); z += 4) {
			for (int x = area.minX(); x <= area.maxX(); x += 4) {
				Column column = TERRAIN.column(x, z);
				if (!column.isWater()) {
					low = Math.min(low, column.groundY());
					high = Math.max(high, column.groundY());
				}
			}
		}
		assertTrue(high - low <= 8, low + " to " + high);
	}

	@Test
	void sameSeedGivesTheSameWorld() {
		DfTerrain again = new DfTerrain(SyntheticWorld.create(), 1);
		Block[] a = new Block[HEIGHT];
		Block[] b = new Block[HEIGHT];
		for (int i = 0; i < 400; i++) {
			// The second world is asked in the opposite order.
			int j = 399 - i;
			assertEquals(TERRAIN.column(i * 31 - 6000, i * 17 - 3000), again.column(i * 31 - 6000, i * 17 - 3000));
			again.fill(j * 31, j * 17, again.column(j * 31, j * 17), b);
			TERRAIN.fill(i * 31, i * 17, TERRAIN.column(i * 31, i * 17), a);
			again.fill(i * 31, i * 17, again.column(i * 31, i * 17), b);
			assertArrayEquals(a, b);
		}
	}

	@Test
	void surfaceToCavernPassagesExistAndStayOutOfTowns() {
		WorldScale.Area town = TERRAIN.scale().areaOf(WORLD.site(1));
		Block[] out = new Block[HEIGHT];
		int openings = 0;
		for (int z = -1600; z < 1600; z += 3) {
			for (int x = -1600; x < 1600; x += 3) {
				Column column = TERRAIN.column(x, z);
				if (column.feature() != Feature.LAND) {
					continue;
				}
				TERRAIN.fill(x, z, column, out);
				if (out[column.groundY() - DfTerrain.MIN_Y] == Block.AIR) {
					openings++;
					assertFalse(x >= town.minX() && x <= town.maxX() && z >= town.minZ() && z <= town.maxZ());
				}
			}
		}
		assertTrue(openings > 20, openings + " open surface columns");
	}

	@Test
	void strangePlantsKeepToTheirLand() {
		Block[] out = new Block[HEIGHT];
		int[] deadWood = new int[3];
		int[] featherWood = new int[3];
		for (int z = -4000; z < 4000; z += 9) {
			for (int x = -4000; x < 4000; x += 7) {
				Column column = TERRAIN.column(x, z);
				if (column.feature() != Feature.LAND) {
					continue;
				}
				TERRAIN.fill(x, z, column, out);
				WorldTile tile = WORLD.tile(column.tileX(), column.tileY());
				int land = tile.isEvil() ? 0 : tile.isGood() ? 2 : 1;
				for (int y = column.groundY() + 1; y < DfTerrain.MAX_Y; y++) {
					Block block = out[y - DfTerrain.MIN_Y];
					assertTrue(block == Block.AIR || y <= TERRAIN.highestBlock(column), block + " would be cut off");
					deadWood[land] += block == Block.DEAD_WOOD ? 1 : 0;
					featherWood[land] += block == Block.FEATHER_WOOD ? 1 : 0;
				}
			}
		}
		assertTrue(deadWood[0] > 200 && featherWood[2] > 50, deadWood[0] + " dead, " + featherWood[2] + " feather");
		// A branch can lean over a border, but no further.
		assertTrue(deadWood[1] + deadWood[2] < deadWood[0] / 20);
		assertEquals(0, featherWood[0]);
	}
}
