package io.github.gwmandrona.dfworlds.terrain;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UnderworldTerrainTest {
	private static final DfTerrain TERRAIN = new DfTerrain(SyntheticWorld.create(), 1);

	@Test
	void spiresAreWhereTheirBlocksAre() {
		Spire spire = TERRAIN.spireNear(0, 0, 600).orElseThrow();
		assertSame(true, spire.contains(spire.x(), spire.z()));
		Block[] blocks = new Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y];
		int metal = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				int x = spire.x() + dx;
				int z = spire.z() + dz;
				assertTrue(TERRAIN.spireAt(x, z).orElseThrow().isCore(x, z));
				TERRAIN.fill(x, z, TERRAIN.column(x, z), blocks);
				for (int y = Underground.MAGMA_SEA_FLOOR; y <= Spire.TOP - 40; y++) {
					Block block = blocks[y - DfTerrain.MIN_Y];
					assertTrue(block == Block.OBSIDIAN || block == Block.ADAMANTINE, block + " at " + y);
					metal += block == Block.ADAMANTINE ? 1 : 0;
				}
			}
		}
		assertTrue(metal > 0, "No deep metal");
		assertTrue(TERRAIN.spireAt(spire.x() + 5, spire.z()).isEmpty());
		assertTrue(TERRAIN.spireNear(spire.x() + 20, spire.z(), 10).isEmpty() || TERRAIN.spireNear(spire.x() + 20, spire.z(), 10).orElseThrow().x() != spire.x());
	}

	@Test
	void theUnderworldIsOpenAndClosedOff() {
		for (long seed = 1; seed <= 3; seed++) {
			UnderworldTerrain below = new UnderworldTerrain(seed);
			Block[] blocks = new Block[UnderworldTerrain.HEIGHT];
			Map<Block, Integer> found = new EnumMap<>(Block.class);
			int solid = 0;
			for (int x = 0; x < 600; x += 2) {
				for (int z = 0; z < 600; z += 2) {
					below.fill(x, z, blocks);
					assertEquals(Block.BEDROCK, blocks[0]);
					assertEquals(Block.BEDROCK, blocks[UnderworldTerrain.HEIGHT - 1]);
					assertTrue(below.ceiling(x, z) - below.floor(x, z) > 25, "Too low at " + x + ", " + z);
					if (below.isSolidGround(x, z)) {
						solid++;
						int floor = below.floor(x, z);
						assertNotEquals(Block.AIR, blocks[floor]);
						assertTrue(blocks[floor + 1] == Block.AIR || blocks[floor + 1] == Block.SOUL_FIRE);
						assertEquals(Block.AIR, blocks[floor + 2]);
					}
					for (Block block : blocks) {
						found.merge(block, 1, Integer::sum);
					}
				}
			}
			System.out.println("Seed " + seed + ": " + solid / 900 + "% open ground, " + found);
			assertTrue(solid > 45_000, "Hardly any open ground: " + solid);
			for (Block block : new Block[] {Block.EERIE_GLOW, Block.ADAMANTINE, Block.SOUL_FIRE, Block.OBSIDIAN}) {
				assertTrue(found.getOrDefault(block, 0) > 0, "No " + block);
			}
		}
	}
}
