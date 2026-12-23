package io.github.gwmandrona.dfworlds.injury;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WoundsTest {
	private static final Wound LEG = Wound.fresh(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE);
	private static final Wound HEAD = Wound.fresh(BodyPart.HEAD, Wound.Kind.CUT);

	@Test
	void lightHitsNeverWoundAndArmorHelps() {
		assertEquals(0, Blow.chance(3.5F, false));
		assertTrue(Blow.chance(4, false) > 0.1);
		assertTrue(Blow.chance(10, false) > Blow.chance(6, false));
		assertEquals(Blow.chance(8, false) / 2, Blow.chance(8, true), 1e-9);
		assertEquals(0.6, Blow.chance(1000, false));
	}

	@Test
	void everyPartCanBeHitButFallsOnlyBreakLegs() {
		assertEquals(100, Arrays.stream(BodyPart.values()).mapToInt(p -> p.weight).sum());
		Random random = new Random(1);
		Set<BodyPart> hit = EnumSet.noneOf(BodyPart.class);
		for (int i = 0; i < 1000; i++) {
			hit.add(Blow.SHARP.part(random::nextDouble));
			assertTrue(Blow.FALL.part(random::nextDouble).isLeg());
			assertEquals(Wound.Kind.FRACTURE, Blow.FALL.kind(random::nextDouble));
		}
		assertEquals(EnumSet.allOf(BodyPart.class), hit);
	}

	@Test
	void woundsHealAndStopBleeding() {
		Wounds wounds = Wounds.NONE.with(HEAD).with(LEG);
		assertTrue(wounds.areBleeding());
		assertFalse(wounds.after(60).areBleeding());
		assertEquals(2, wounds.after(20 * 60 - 1).list().size());
		assertEquals("broken left leg", wounds.after(20 * 60).describe());
		assertTrue(wounds.after(60 * 60).isEmpty());
	}

	@Test
	void treatmentHalvesTheEffectAndTheTime() {
		Wounds before = Wounds.NONE.with(LEG);
		Wounds after = before.dress(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE, 0);
		assertEquals(before.walkingLoss() / 2, after.walkingLoss(), 1e-9);
		assertEquals(30 * 60, after.list().getFirst().healsIn());
		assertEquals(15 * 60, before.dress(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE, 1).list().getFirst().healsIn());
		assertEquals(after, after.dress(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE, 1), "a second dressing does nothing");
		assertFalse(Wounds.NONE.with(HEAD).dress(BodyPart.HEAD, Wound.Kind.CUT, 0).areBleeding());
	}

	@Test
	void healersCloseCutsAndSetBones() {
		Wounds after = Wounds.NONE.with(HEAD).with(LEG).underHealer();
		assertEquals("broken left leg (treated)", after.describe());
		assertEquals(5 * 60, after.list().getFirst().healsIn());
		assertFalse(after.needHealer(), "nobody pays twice for the same bone");
		assertFalse(after.after(10).needHealer());
	}

	@Test
	void thereIsALimit() {
		Wounds wounds = Wounds.NONE;
		for (BodyPart part : BodyPart.values()) {
			wounds = wounds.with(Wound.fresh(part, Wound.Kind.FRACTURE));
		}
		assertEquals(Wounds.MOST, wounds.list().size());
		assertEquals(Wounds.MOST, wounds.after(10).with(wounds.list().getFirst()).list().size());
		Wounds legs = Wounds.NONE.with(LEG).with(Wound.fresh(BodyPart.RIGHT_LEG, Wound.Kind.FRACTURE));
		assertEquals(0.4, legs.walkingLoss());
	}
}
