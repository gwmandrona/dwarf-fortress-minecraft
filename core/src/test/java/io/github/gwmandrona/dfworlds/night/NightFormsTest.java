package io.github.gwmandrona.dfworlds.night;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Shape;
import io.github.gwmandrona.dfworlds.beast.Telling;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NightFormsTest {
	@Test
	void trollsFitThroughADoorAndDifferByKind() {
		Set<String> looks = new HashSet<>();
		for (long seed = 1; seed < 40; seed++) {
			Form form = NightForms.troll(seed);
			assertEquals(form, NightForms.troll(seed));
			assertEquals(form, Form.read(form.write()));
			assertTrue(form.width() * form.size().scale() < 1 && form.height() * form.size().scale() > 2, "Too wide for a street, or smaller than people: " + form);
			assertTrue(form.health() >= 60 && form.health() <= 120 && form.damage() >= 7 && form.damage() <= 11, form.health() + " health, " + form.damage() + " damage");
			assertTrue(Telling.describe(form).startsWith("A lanky "), Telling.describe(form));
			looks.add(Telling.describe(form));
		}
		assertTrue(looks.size() > 30, "Only " + looks.size() + " kinds look different");
	}

	@Test
	void experimentsAreWhatTheirIdsSay() {
		assertEquals(Experiment.Sort.GREAT_BEAST, Experiment.sortOf("HFEXP2564 E_BEASTL5"));
		assertEquals(Experiment.Sort.BEAST, Experiment.sortOf("HFEXP2564 E_BEAST3"));
		assertEquals(Experiment.Sort.SMALL_FAILURE, Experiment.sortOf("HFEXP2564_E_FS2"));
		assertEquals(2564, Experiment.makerOf("HFEXP2564 E_HUM1"));
		assertFalse(Experiment.isMonster("HFEXP2564 E_HUM1"), "Those who can speak are people");
		assertEquals(-1, Experiment.makerOf("DWARF"));
		Form failure = NightForms.experiment(3, Experiment.Sort.SMALL_FAILURE, Set.of()), beast = NightForms.experiment(3, Experiment.Sort.GREAT_BEAST, Set.of("has_any_flier"));
		assertNotEquals(Shape.QUADRUPED, failure.shape());
		assertEquals(Shape.QUADRUPED, beast.shape());
		assertTrue(beast.flies() && beast.health() > 4 * failure.health());
	}
}
