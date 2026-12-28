package io.github.gwmandrona.dfworlds.loot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.smithing.Quality;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class LootTest {
	private static final int HOUR = 72_000;

	/** Exciting finds in each hour of somebody who kills so many ordinary enemies. */
	private static double finds(int killsPerHour, int nearby, Random random) {
		int hours = 4000, found = 0;
		long active = 0;
		for (int kill = 0; kill < hours * killsPerHour; kill++) {
			active += Odds.active(HOUR / killsPerHour);
			Tier tier = Odds.roll(1, active, Odds.share(nearby), random);
			if (tier != null && tier.isExciting()) {
				found++;
				active = 0;
			}
		}
		return found / (double) hours;
	}

	@Test
	void somethingExcitingIsFoundAboutOnceAnHour() {
		Random random = new Random(1);
		double calm = finds(30, 5, random), busy = finds(60, 10, random);
		assertTrue(calm >= 0.85 && calm < 1.3, "With 30 kills an hour: " + calm);
		assertTrue(busy >= 1.2 && busy < 2, "With 60 kills an hour: " + busy);
	}

	@Test
	void farmsAreNoGoldMines() {
		double farm = finds(900, 150, new Random(2));
		assertTrue(farm < 2, "A farm gives " + farm + " an hour");
	}

	@Test
	void strongEnemiesHaveMore() {
		Random random = new Random(3);
		double zombie = Odds.strength(20, true, false, false), sheep = Odds.strength(8, false, false, false), chief = Odds.strength(40, true, true, false), dragon = Odds.strength(300, true, true, true);
		assertTrue(sheep < zombie && zombie < chief && chief < dragon);
		int unique = 0;
		for (int i = 0; i < 1000; i++) {
			Tier tier = Odds.roll(dragon, 0, 1, random);
			assertTrue(tier.isExciting(), "A dragon had " + tier);
			if (tier == Tier.UNIQUE) unique++;
		}
		assertTrue(unique > 250 && unique < 450, unique + " of 1000 dragons");
	}

	@Test
	void findsAreWorthTheirTier() {
		Random random = new Random(4);
		for (int i = 0; i < 500; i++) {
			Find storied = Finder.of(Tier.STORIED, random), rare = Finder.of(Tier.RARE, random), fine = Finder.of(Tier.FINE, random);
			assertFalse(storied.name().isEmpty());
			assertTrue(storied.quality().compareTo(Quality.EXCEPTIONAL) >= 0 && storied.enchantments().size() == 2);
			assertTrue(rare.name().isEmpty() && fine.enchantments().isEmpty());
			assertFalse(rare.describe().startsWith("a a") || rare.describe().contains("  "), rare.describe());
		}
	}

	@Test
	void aTaskAlwaysHasTheSameChoice() {
		List<Find> once = Finder.choices("slay_beast/12", true);
		assertEquals(once, Finder.choices("slay_beast/12", true));
		assertEquals(3, once.stream().map(Find::item).distinct().count());
		assertEquals(Tier.STORIED, once.getFirst().tier());
		assertFalse(once.equals(Finder.choices("slay_beast/13", true)));
	}
}
