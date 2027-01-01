package io.github.gwmandrona.dfworlds.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SettingTest {
	@Test
	void theUsualStrengthChangesNothing() {
		for (double odds : new double[] {0, 0.08, 0.25, 0.6, 1}) assertEquals(odds, Strength.USUAL.odds(odds));
		for (int size = 0; size < 20; size++) {
			assertEquals(size, Strength.USUAL.crowd(size));
			assertTrue(Strength.LOW.crowd(size) <= size && Strength.HIGH.crowd(size) >= size);
		}
		assertEquals(1, Strength.HIGH.odds(0.6));
		assertEquals(1, Strength.LOW.crowd(1), "A danger that comes at all brings someone");
	}

	@Test
	void everySettingHasWordsForEachChoice() {
		for (Setting setting : Setting.values()) {
			assertTrue(setting.usual() >= 0 && setting.usual() < setting.choices().size(), setting.name());
			assertTrue(setting.about().endsWith(".") && setting.choices().stream().allMatch(c -> c.effect().endsWith(".") && !c.label().isBlank()), setting.name());
		}
		assertEquals(List.of(Setting.RAIDS, Setting.AMBUSHES, Setting.NIGHT_HUNTERS, Setting.NIGHT_CREATURES, Setting.VAMPIRES, Setting.WEREBEASTS, Setting.DEMONS, Setting.VILLAINS, Setting.CAVERNS, Setting.PROWLERS, Setting.FORGOTTEN_BEASTS, Setting.DUNGEONS, Setting.CULTS, Setting.CURSED_LANDS, Setting.PIRATES, Setting.SKILLED_FOES, Setting.DOOM), Setting.withStrength());
	}

	@Test
	void seasonsTakeOneHourUnlessChanged() {
		assertEquals("1 hour", Setting.SEASON.choices().get(Setting.SEASON.usual()).label());
		assertEquals(Setting.SEASON.usual(), Setting.seasonChoice(60));
		for (int i = 0; i < Setting.SEASON.choices().size(); i++) assertEquals(i, Setting.seasonChoice(Setting.seasonMinutes(i)));
		// Only the command can set these, and only 0 stops history.
		assertEquals(5, Setting.seasonChoice(1));
		assertEquals(1, Setting.seasonChoice(10_000));
		assertEquals("45 min", Setting.duration(45));
	}

	@Test
	void dangersAreMixedUntilTheyAgree() {
		assertEquals(2, Setting.common(List.of(2, 2, 2)));
		assertEquals(Setting.MIXED, Setting.common(List.of(2, 0, 2)));
	}
}
