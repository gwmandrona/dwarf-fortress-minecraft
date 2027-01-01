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
				if (here.feature() != Feature.RIVER && here.feature() != Feature.LAKE && here.feature() != Feature.POND) {
					continue;
				}
				wet++;
				for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					Column next = terrain.column(x + side[0], z + side[1]);
					boolean leak = next.isWater() ? here.waterY() - next.waterY() > (here.feature() == Feature.RIVER ? 9 : 4) : next.groundY() < here.waterY();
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
			while (!isRiver(terrain, west, z)) {
				west++;
			}
			int east = west;
			while (isRiver(terrain, east, z)) {
				east++;
			}
			// The river can cross the row at a slant, so measure to the nearest bank instead of along the row.
			int middle = (west + east) / 2;
			double nearest = Double.MAX_VALUE;
			for (int dz = -40; dz <= 40; dz++) {
				for (int dx = -40; dx <= 40; dx++) {
					if (Math.hypot(dx, dz) < nearest && !isRiver(terrain, middle + dx, z + dz)) {
						nearest = Math.hypot(dx, dz);
					}
				}
			}
			sum += 2 * nearest;
			rows++;
		}
		return sum / rows;
	}

	private static boolean isRiver(DfTerrain terrain, int x, int z) {
		return terrain.column(x, z).feature() == Feature.RIVER;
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
		int x = TERRAIN.scale().blockX(10);
		for (int z = -1500; z < 1500; z += 11) {
			assertEquals(0, TERRAIN.cavernHeight(0, x, z), "open at " + z);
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

	/** A save keeps its land for good. If this fails, the change belongs behind a new kind of land. */
	@Test
	void oldSavesKeepTheirLand() {
		DfTerrain old = new DfTerrain(WORLD, 7, true, DfTerrain.FIRST_LAND);
		Block[] out = new Block[HEIGHT];
		long sum = 0;
		for (int k = 0; k < 3000; k++) {
			int x = (int) (Noise.mix(k) % 6000);
			int z = (int) (Noise.mix(k + 99999) % 6000);
			Column column = old.column(x, z);
			old.fill(x, z, column, out);
			sum = sum * 31 + column.groundY() * 7L + column.waterY() * 13L + column.biome().hashCode() + column.feature().name().hashCode();
			for (Block block : out) sum = sum * 31 + block.name().hashCode();
			sum = sum * 31 + old.biomeAt(x, 8, z, column).hashCode();
		}
		assertEquals(-1769886568185806081L, sum);
	}

	/** Water underground, whether in a cave or below a pond, has rock or more water on every side and below. */
	@Test
	void cavesHoldTheirWater() {
		int size = 40;
		int wet = 0;
		int hollow = 0;
		List<String> leaks = new ArrayList<>();
		for (int place = 0; place < 40; place++) {
			int startX = (int) (Noise.mix(place) % 5000);
			int startZ = (int) (Noise.mix(place + 777) % 5000);
			Block[][] blocks = new Block[size * size][HEIGHT];
			for (int i = 0; i < blocks.length; i++) {
				int x = startX + i % size;
				int z = startZ + i / size;
				TERRAIN.fill(x, z, TERRAIN.column(x, z), blocks[i]);
			}
			for (int i = 0; i < blocks.length; i++) {
				if (i % size == 0 || i % size == size - 1 || i / size == 0 || i / size == size - 1) continue;
				for (int y = -200; y < DfTerrain.MAX_Y; y++) {
					Block block = blocks[i][y - DfTerrain.MIN_Y];
					if (block == Block.AIR && y < TERRAIN.column(startX + i % size, startZ + i / size).groundY()) hollow++;
					if (block != Block.WATER) continue;
					wet++;
					if (blocks[i - 1][y - DfTerrain.MIN_Y] == Block.AIR || blocks[i + 1][y - DfTerrain.MIN_Y] == Block.AIR || blocks[i - size][y - DfTerrain.MIN_Y] == Block.AIR
						|| blocks[i + size][y - DfTerrain.MIN_Y] == Block.AIR || blocks[i][y - 1 - DfTerrain.MIN_Y] == Block.AIR) {
						leaks.add((startX + i % size) + "," + y + "," + (startZ + i / size) + " " + TERRAIN.column(startX + i % size, startZ + i / size).feature());
					}
				}
			}
		}
		assertTrue(wet > 10000 && hollow > 10000, wet + " wet, " + hollow + " hollow");
		assertTrue(leaks.size() < wet / 2000, leaks.size() + " of " + wet + ", such as " + leaks.stream().limit(12).toList());
	}

	@Test
	void mountainsHaveWallsAndValleys() {
		int steep = 0;
		int all = 0;
		int[] range = {Integer.MAX_VALUE, Integer.MIN_VALUE};
		for (WorldTile tile : WORLD.tiles()) {
			if (tile.biome() != Biome.MOUNTAIN) continue;
			int[] at = TERRAIN.centreOf(new Coord(tile.x(), tile.y()));
			for (int d = 0; d < 200; d += 3) {
				int here = TERRAIN.column(at[0] + d, at[1]).groundY();
				steep += Math.abs(here - TERRAIN.column(at[0] + d + 3, at[1]).groundY()) >= 6 ? 1 : 0;
				all++;
				range[0] = Math.min(range[0], here);
				range[1] = Math.max(range[1], here);
			}
		}
		assertTrue(steep > all / 20, steep + " steep of " + all);
		assertTrue(range[1] - range[0] > 110 && range[1] < 300, range[0] + " to " + range[1]);
	}
}
