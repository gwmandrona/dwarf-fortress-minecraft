package io.github.gwmandrona.dfworlds.cavern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.terrain.Block;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.SyntheticWorld;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CavernTest {
	private static final int AROUND = 8;
	private static final List<List<Tribe>> TRIBES = new ArrayList<>();
	private static DfTerrain terrain;

	@BeforeAll
	static void find() {
		terrain = new DfTerrain(SyntheticWorld.create(), 1);
		for (int layer = 0; layer < 3; layer++) {
			List<Tribe> found = new ArrayList<>();
			for (int x = -AROUND; x < AROUND; x++) {
				for (int z = -AROUND; z < AROUND; z++) {
					Tribe tribe = Tribe.in(terrain, layer, x, z);
					if (tribe != null) found.add(tribe);
				}
			}
			TRIBES.add(found);
		}
	}

	@Test
	void everyLayerHasItsOwnPeoples() {
		for (int layer = 0; layer < 3; layer++) {
			List<Tribe> tribes = TRIBES.get(layer);
			assertTrue(tribes.size() > AROUND * AROUND, tribes.size() + " tribes in 256 squares of layer " + layer);
			Set<CavernPeople> peoples = new HashSet<>();
			for (Tribe tribe : tribes) {
				peoples.add(tribe.people());
				assertTrue(tribe.people().livesIn(layer));
				assertEquals(tribe, Tribe.in(terrain, layer, tribe.cellX(), tribe.cellZ()), "The same tribe each time");
				assertEquals(tribe.floor(), terrain.cavernFloor(layer, tribe.x(), tribe.z()).orElseThrow());
			}
			assertEquals(new HashSet<>(CavernPeople.in(layer)), peoples);
			assertTrue(peoples.size() >= 4 || layer == 2, peoples.toString());
		}
	}

	@Test
	void campsStandOnTheGroundAndLeaveRoom() {
		int huts = 0;
		int hamlets = 0;
		int camps = 0;
		for (List<Tribe> tribes : TRIBES) {
			for (Tribe tribe : tribes) {
				Camp camp = Camp.of(tribe, terrain);
				camps++;
				// On very uneven ground there is not always room for all huts.
				if (camp.homes().size() >= 2) hamlets++;
				huts += camp.homes().size();
				Set<Camp.Spot> taken = new HashSet<>();
				for (Camp.Piece piece : camp.pieces()) {
					assertTrue(Math.hypot(piece.at().x() - tribe.x(), piece.at().z() - tribe.z()) <= Tribe.RADIUS + 0.5, tribe + ": " + piece);
					if (piece.part() != Camp.Part.DOORWAY && piece.part() != Camp.Part.MAT) taken.add(piece.at());
				}
				assertTrue(camp.pieces().stream().anyMatch(piece -> piece.part() == Camp.Part.STORES && piece.at().equals(camp.stores())));
				for (Camp.Spot home : camp.homes()) assertFalse(taken.contains(home), tribe + ": a wall in the bed at " + home);
			}
		}
		assertTrue(huts > camps * 2.5 && hamlets > camps * 0.9, huts + " huts in " + camps + " camps, " + hamlets + " of them with more than one");
	}

	@Test
	void tribesTradeForWhatTheyLack() {
		for (List<Tribe> tribes : TRIBES) {
			for (Tribe tribe : tribes) {
				List<Barter.Deal> deals = Barter.of(tribe);
				assertEquals(deals, Barter.of(tribe));
				assertTrue(deals.stream().filter(deal -> !deal.friends()).count() >= 4 && deals.stream().anyMatch(Barter.Deal::friends));
				for (Barter.Deal deal : deals) assertTrue(deal.wantsCount() > 0 && deal.wantsCount() <= 64 && deal.givesCount() > 0, deal.toString());
			}
		}
	}

	@Test
	void giftsEarnTrustButNotAllAtOnce() {
		int trust = Tribe.Temper.WARY.trust();
		int gifts = 0;
		while (trust < Trust.TRADES && gifts < 10) trust = Trust.change(trust, Trust.gift(2, gifts++));
		assertTrue(gifts >= 1 && gifts <= 3, gifts + " good gifts until a wary tribe trades");
		assertEquals(0, Trust.gift(3, 20));
		assertTrue(Tribe.Temper.FIERCE.trust() <= Trust.HOSTILE);
		assertTrue(Trust.change(Trust.FRIEND, Trust.KILLED) < Trust.TRADES);
		assertEquals(Trust.HIGHEST, Trust.change(Trust.HIGHEST, 50));
		assertEquals(3, Barter.worth(CavernPeople.RODENT, "minecraft:bread", true));
		assertEquals(1, Barter.worth(CavernPeople.OLM, "minecraft:bread", true));
		assertEquals(0, Barter.worth(CavernPeople.OLM, "minecraft:cobblestone", false));
	}

	@Test
	void beastsDifferBetweenLayers() {
		for (int layer = 0; layer < 3; layer++) {
			for (boolean calm : new boolean[] {true, false}) {
				Set<CavernBeast> picked = EnumSet.noneOf(CavernBeast.class);
				for (double roll = 0; roll < 1; roll += 0.001) picked.add(CavernBeast.pick(layer, calm, roll));
				for (CavernBeast beast : picked) assertTrue(beast.livesIn(layer) && beast.isCalm() == calm, beast + " in layer " + layer);
				assertTrue(picked.size() >= (calm ? 2 : 3), "Layer " + layer + " has only " + picked);
			}
			assertTrue(CavernBeast.terrorOf(layer).livesIn(layer));
		}
		assertFalse(CavernBeast.in(0).equals(CavernBeast.in(1)) || CavernBeast.in(1).equals(CavernBeast.in(2)));
	}

	/** What land that is new looks like, and what is added to land from before there were plants, has to be the same. */
	@Test
	void oldLandGrowsWhatNewLandHas() {
		List<Set<Block>> grown = List.of(EnumSet.noneOf(Block.class), EnumSet.noneOf(Block.class), EnumSet.noneOf(Block.class));
		Block[] out = new Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y];
		for (int chunkX = -10; chunkX < 10; chunkX++) {
			for (int chunkZ = -10; chunkZ < 10; chunkZ++) {
				Set<Long> changed = new HashSet<>();
				int lastX = Integer.MIN_VALUE;
				int lastZ = 0;
				for (DfTerrain.Change change : terrain.newGrowth(chunkX, chunkZ)) {
					assertEquals(chunkX, change.x() >> 4);
					assertEquals(chunkZ, change.z() >> 4);
					if (change.x() != lastX || change.z() != lastZ) {
						terrain.fill(change.x(), change.z(), terrain.column(change.x(), change.z()), out);
						lastX = change.x();
						lastZ = change.z();
					}
					assertEquals(change.now(), out[change.y() - DfTerrain.MIN_Y]);
					assertTrue(changed.add((long) (change.x() & 15) << 40 | (long) (change.z() & 15) << 32 | change.y() + 1000));
					int layer = terrain.cavernLayerAt(change.x(), change.y(), change.z());
					if (layer >= 0) grown.get(layer).add(change.now());
				}
			}
		}
		for (Set<Block> blocks : grown) assertTrue(blocks.size() >= 6, grown.toString());
		assertFalse(grown.get(0).equals(grown.get(1)) || grown.get(1).equals(grown.get(2)) || grown.get(0).equals(grown.get(2)), grown.toString());
		assertTrue(grown.get(0).contains(Block.PLUMP_HELMET), grown.toString());
	}
}
