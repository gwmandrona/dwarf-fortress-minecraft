package io.github.gwmandrona.dfworlds.smithing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AlloyTest {
	private static final Ring RING = new Ring("The Realms of Soul");

	/** Whoever changes this changes the metals in every world that somebody plays in. */
	@Test
	void aWorldKeepsItsRules() {
		StringBuilder rules = new StringBuilder();
		for (Addition addition : Addition.values()) rules.append(RING.trait(addition)).append(RING.distance(Addition.COPPER, addition)).append(' ');
		assertEquals(KEPT, rules.toString().strip());
	}

	private static final String KEPT = "QUIET0 KEEN2 WISE4 LIVING2 SEARING1 BEASTBANE3 WARLIKE3 THIRSTY1";

	@Test
	void worldsDiffer() {
		Set<Trait> copper = EnumSet.noneOf(Trait.class);
		for (int i = 0; i < 60; i++) {
			Ring ring = new Ring("World " + i);
			copper.add(ring.trait(Addition.COPPER));
			Set<Trait> all = EnumSet.noneOf(Trait.class);
			for (Addition addition : Addition.values()) {
				all.add(ring.trait(addition));
				assertEquals(2, ring.neighbors(addition).size());
			}
			assertEquals(Ring.SIZE, all.size(), "Two metals give the same");
		}
		assertTrue(copper.size() > 8, "Copper is nearly always the same");
	}

	@Test
	void distanceDecidesWhatBecomesOfTwo() {
		Set<String> names = new HashSet<>();
		int trueOnes = 0;
		for (Addition a : Addition.values()) {
			for (Addition b : Addition.values()) {
				Alloy steel = RING.melt(Metal.STEEL, a, b), bronze = RING.melt(Metal.BRONZE, a, b);
				assertEquals(steel, RING.melt(Metal.STEEL, b, a), "The order matters");
				if (a == b) {
					assertEquals(2, Grant.level(steel.traits(), RING.trait(a)));
					assertTrue(steel.wear() < 1 && bronze.wear() == 1);
					continue;
				}
				int distance = RING.distance(a, b);
				assertEquals(distance == Ring.OPPOSITE, steel.isSpoiled());
				assertFalse(bronze.isSpoiled(), "Bronze is not forgiving");
				assertEquals(distance == 1, steel.isTrue());
				if (steel.isTrue()) {
					trueOnes++;
					names.add(steel.name());
					assertEquals(2, Grant.level(steel.traits(), RING.trait(a)));
					assertEquals(2, Grant.level(steel.traits(), RING.trait(b)));
				}
				assertEquals(distance == 3 ? 0.75 : 1, steel.wear());
			}
		}
		assertEquals(16, trueOnes);
		assertEquals(8, names.size(), "Two true alloys share a name");
		assertThrows(IllegalArgumentException.class, () -> RING.melt(Metal.ADAMANTINE, Addition.TIN, null));
	}

	/** Trying has to pay off long before all 28 pairs are through. */
	@Test
	void notesDrawConclusions() {
		Random random = new Random(3);
		int most = 0, sum = 0;
		for (int i = 0; i < 20; i++) {
			Ring ring = new Ring("World " + i);
			Assay notes = new Assay();
			int trials = 0;
			while (!notes.isRingKnown()) {
				Addition a = Addition.values()[random.nextInt(8)], b = Addition.values()[random.nextInt(8)];
				if (a == b || notes.distance(a, b) > 0) continue;
				notes.observe(ring.melt(Metal.STEEL, a, b));
				trials++;
			}
			for (Addition a : Addition.values()) for (Addition b : Addition.values()) assertEquals(ring.distance(a, b), notes.distance(a, b));
			most = Math.max(most, trials);
			sum += trials;
			Assay saved = new Assay(notes.facts(), notes.made());
			assertTrue(saved.isRingKnown());
			assertEquals(notes.made(), saved.made());
		}
		assertTrue(most <= 20 && sum / 20 >= 7, "At most " + most + ", usually " + sum / 20);
	}

	@Test
	void notesOnlyHoldWhatWasSeen() {
		Assay notes = new Assay();
		assertTrue(notes.observe(RING.melt(Metal.IRON, Addition.ZINC, null)));
		assertFalse(notes.observe(RING.melt(Metal.IRON, Addition.ZINC, null)), "It is news twice");
		assertTrue(notes.knowsTrait(Addition.ZINC) && !notes.knowsTrait(Addition.LEAD));
		Addition other = List.of(Addition.values()).stream().filter(a -> RING.distance(a, Addition.LEAD) == Ring.OPPOSITE).findFirst().orElseThrow();
		notes.observe(RING.melt(Metal.IRON, other, Addition.LEAD));
		assertEquals(Ring.OPPOSITE, notes.distance(Addition.LEAD, other));
		assertFalse(notes.knowsTrait(Addition.LEAD), "Nothing came out, so nothing was seen");
		assertTrue(new Assay(List.of("nonsense", "ZINC LEAD 9", "ZINC ZINC 1"), List.of()).facts().isEmpty());
	}

	@Test
	void levelsAddUpToAPoint() {
		List<Grant> grants = List.of(new Grant(Trait.KEEN, 2, Grant.ALLOY), new Grant(Trait.KEEN, 1, Grant.MAKER), new Grant(Trait.KEEN, 1, "runes"), new Grant("SOMETHING_NEW", 1, "runes"));
		assertEquals(3, Grant.level(grants, Trait.KEEN));
		assertEquals(0, Grant.level(grants, Trait.WISE));
		for (Trait trait : Trait.values()) {
			for (int level = 1; level <= Trait.MOST; level++) {
				assertFalse(trait.words(true, level).contains("%s") || trait.words(false, level).contains("%s"), trait.toString());
				if (level > 1 && trait != Trait.LIVING) assertTrue(trait.onWeapon(level) > trait.onWeapon(level - 1) && trait.onArmor(level) > trait.onArmor(level - 1), trait.toString());
			}
		}
		assertEquals("Keen II", Trait.KEEN.title(2));
	}

	@Test
	void smithsHaveDifferentHands() {
		Set<Trait> hands = EnumSet.noneOf(Trait.class);
		for (int figure = 0; figure < 300; figure++) hands.add(Smith.hand(figure));
		assertEquals(13, hands.size());
	}

	@Test
	void aWeaponGrowsWithItsDeeds() {
		Past past = Past.NONE;
		assertNull(past.earned());
		for (int i = 0; i < 29; i++) past = past.slew(Foe.DEAD, 1, "", "Urist", 100);
		assertFalse(past.earnsName());
		past = past.slew(Foe.BEAST, 1, "Smokefang", "Urist", 101);
		assertTrue(past.earnsName());
		assertEquals("Killed 30: 29 of the dead, 1 beasts", past.tally(false));
		past = past.called(past.deserved(Arms.HAMMER, new Random(1)));
		assertFalse(past.earnsName() || past.name().isBlank());
		for (int i = 0; i < 30; i++) past = past.slew(Foe.DEAD, 1, "", "Urist", 102);
		assertNotNull(past.earned());
		assertEquals(Trait.HALLOWED.name(), past.earned().trait());
		past = past.slew(Foe.ARMED, 1, "Zon", "Snodub the goblin", 103);
		assertTrue(past.lines().contains("Snodub the goblin took it from Urist in the year 103."), past.lines().toString());
		assertEquals("Slew Smokefang in the year 101.", past.lines().getFirst());
	}

	@Test
	void whatIsFoundHasAPast() {
		Random random = new Random(2);
		for (int i = 0; i < 200; i++) {
			Past past = Past.madeUp("Duskfang", random);
			assertTrue(past.total() > 12 && past.renown() > Past.NAMED && !past.earnsName());
		}
	}
}
