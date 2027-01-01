package io.github.gwmandrona.dfworlds.terrain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The sample world with rock layers from tools/make_test_geology.lua: two profiles, side by side. */
class RealRockTest {
	private static final int HEIGHT = DfTerrain.MAX_Y - DfTerrain.MIN_Y;
	private static final String PREFIX = "sample-00125-01-01";

	@TempDir
	static Path folder;
	private static DfWorld world;
	private static DfTerrain terrain;

	@BeforeAll
	static void load() throws IOException {
		for (String file : new String[] {"/dfworlds/sample/" + PREFIX + "-legends.xml", "/dfworlds/sample/" + PREFIX + "-legends_plus.xml",
				"/dfworlds/sample/" + PREFIX + "-world_map.csv", "/geology/" + PREFIX + "-geology.csv"}) {
			try (InputStream in = RealRockTest.class.getResourceAsStream(file)) {
				Files.copy(in, folder.resolve(file.substring(file.lastIndexOf('/') + 1)));
			}
		}
		world = new ExportLibrary(folder).load(PREFIX);
		terrain = new DfTerrain(world, 1);
	}

	/** Counts the blocks between two heights in the middle of a tile. */
	private static Map<Block, Integer> count(int tileX, int tileY, int minY, int maxY) {
		Map<Block, Integer> counts = new EnumMap<>(Block.class);
		Block[] out = new Block[HEIGHT];
		int[] centre = terrain.centreOf(new Coord(tileX, tileY));
		for (int x = -60; x < 60; x += 3) {
			for (int z = -60; z < 60; z += 3) {
				terrain.fill(centre[0] + x, centre[1] + z, terrain.column(centre[0] + x, centre[1] + z), out);
				for (int y = minY; y <= maxY; y++) {
					counts.merge(out[y - DfTerrain.MIN_Y], 1, Integer::sum);
				}
			}
		}
		return counts;
	}

	@Test
	void layersFollowTheExport() {
		// Limestone, marble and gabbro are equally thick, so each fills about 100 blocks.
		Map<Block, Integer> high = count(8, 16, 15, 30);
		// Much is open here: the first cavern and the common caves above it. What is left is limestone.
		int solid = high.entrySet().stream().filter(e -> e.getKey() != Block.AIR && e.getKey() != Block.WATER).mapToInt(Map.Entry::getValue).sum();
		assertTrue(high.get(Block.LIMESTONE) > 5000 && high.get(Block.LIMESTONE) > 0.95 * solid, high.toString());
		assertTrue(high.containsKey(Block.IRON_ORE) && high.containsKey(Block.COAL_ORE) && high.containsKey(Block.LAPIS_ORE), high.toString());
		assertFalse(high.containsKey(Block.STONE), high.toString());
		Map<Block, Integer> middle = count(8, 16, -110, -90);
		assertTrue(middle.get(Block.CHALK) > 10000, middle.toString());
		assertTrue(middle.containsKey(Block.REDSTONE_ORE) && !middle.containsKey(Block.IRON_ORE), middle.toString());
		Map<Block, Integer> deep = count(8, 16, -200, -175);
		assertTrue(deep.get(Block.GABBRO) > 10000, deep.toString());
		assertTrue(deep.containsKey(Block.DEEP_DIAMOND_ORE) && !deep.containsKey(Block.REDSTONE_ORE), deep.toString());

		Map<Block, Integer> east = count(24, 16, -190, -175);
		assertTrue(east.get(Block.GRANITE) > 10000 && !east.containsKey(Block.GABBRO), east.toString());
	}

	@Test
	void aTileWithoutLayersGetsMadeUpRock() {
		DfTerrain madeUp = new DfTerrain(world, 1, false);
		assertSameColumn(madeUp, terrain, new Coord(16, 8));
	}

	@Test
	void turningRealRockOffGivesTheOldRock() throws IOException {
		DfTerrain madeUp = new DfTerrain(world, 1, false);
		DfTerrain sample = new DfTerrain(new ExportLibrary(folder.resolve("none")).load(ExportLibrary.SAMPLE), 1);
		for (int i = 1; i < 32; i++) {
			assertSameColumn(sample, madeUp, new Coord(i, i));
		}
	}

	private static void assertSameColumn(DfTerrain a, DfTerrain b, Coord tile) {
		int[] centre = a.centreOf(tile);
		Block[] first = new Block[HEIGHT];
		Block[] second = new Block[HEIGHT];
		Column column = a.column(centre[0], centre[1]);
		assertEquals(column, b.column(centre[0], centre[1]));
		a.fill(centre[0], centre[1], column, first);
		b.fill(centre[0], centre[1], column, second);
		assertArrayEquals(first, second);
	}

	/** Whatever old land gets has to end up exactly as in new land. */
	@Test
	void oldLandGetsTheSameOresAsNewLand() {
		DfTerrain madeUp = new DfTerrain(world, 1, false);
		int tin = 0;
		Block[] out = new Block[HEIGHT];
		for (DfTerrain land : new DfTerrain[] {terrain, madeUp}) {
			for (int i = 0; i < 12; i++) {
				int[] centre = land.centreOf(new Coord(8 + i, 16));
				int chunkX = centre[0] >> 4, chunkZ = centre[1] >> 4;
				for (DfTerrain.Change ore : land.newOres(chunkX, chunkZ)) {
					assertEquals(chunkX, ore.x() >> 4);
					land.fill(ore.x(), ore.z(), land.column(ore.x(), ore.z()), out);
					assertEquals(ore.now(), out[ore.y() - DfTerrain.MIN_Y]);
					boolean copper = ore.before() == Block.COPPER_ORE || ore.before() == Block.DEEP_COPPER_ORE;
					assertTrue(ore.now() == Block.ADAMANTINE ? ore.before() == Block.OLD_ADAMANTINE : land != madeUp || !copper, ore.toString());
					if (ore.now() != Block.ADAMANTINE) tin++;
				}
			}
		}
		assertTrue(tin > 200, "Only " + tin + " blocks of tin in 24 chunks");
	}

	@Test
	void oldLandGetsTheLateOresToo() {
		Block[] out = new Block[HEIGHT];
		// The rocks of the test export have none of these metals, so this land has made up ones.
		DfTerrain land = new DfTerrain(world, 1, false);
		Map<Block, Integer> found = new EnumMap<>(Block.class);
		for (int i = 0; i < 24; i++) {
			int[] centre = land.centreOf(new Coord(4 + i % 12 * 2, 10 + i / 12 * 8));
			int chunkX = centre[0] >> 4, chunkZ = centre[1] >> 4;
			for (DfTerrain.Change ore : land.lateOres(chunkX, chunkZ)) {
				assertTrue(ore.now().isLateOre() && !ore.before().isLateOre(), ore.toString());
				found.merge(ore.now(), 1, Integer::sum);
				if (i < 3) {
					land.fill(ore.x(), ore.z(), land.column(ore.x(), ore.z()), out);
					assertEquals(ore.now(), out[ore.y() - DfTerrain.MIN_Y]);
				}
			}
		}
		for (String metal : new String[] {"ZINC", "NICKEL", "BISMUTH", "SILVER", "LEAD", "PLATINUM"}) {
			int blocks = found.getOrDefault(Block.valueOf(metal + "_ORE"), 0) + found.getOrDefault(Block.valueOf("DEEP_" + metal + "_ORE"), 0);
			assertTrue(blocks > 0, "No " + metal + " in " + found);
		}
	}

	@Test
	void everySpireHasTheNewAdamantine() {
		Spire spire = terrain.spireNear(0, 0, 2000).orElseThrow();
		assertTrue(terrain.newOres(spire.x() >> 4, spire.z() >> 4).stream().anyMatch(ore -> ore.now() == Block.ADAMANTINE && ore.before() == Block.OLD_ADAMANTINE));
	}
}
