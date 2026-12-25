package io.github.gwmandrona.dfworlds.fortress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DealTest {
	@Test
	void tradersMakeSeveralFairOffers() {
		for (String race : List.of("DWARF", "ELF", "HUMAN", "SERPENT_MAN")) {
			Set<List<Deal>> all = new HashSet<>();
			for (long seed = 0; seed < 2_000; seed++) {
				List<Deal> offers = Deal.offers(race, seed);
				assertEquals(offers, Deal.offers(race, seed));
				assertEquals(Deal.OFFERS, offers.size());
				assertEquals(Deal.OFFERS, new HashSet<>(offers).size());
				for (Deal deal : offers) {
					assertNotEquals(deal.given(), deal.gotten());
					assertTrue(deal.givenCount() >= 8 && deal.givenCount() <= 128 && deal.gottenCount() > 0, race + " " + deal);
				}
				assertTrue(offers.stream().map(Deal::given).distinct().count() > 1, race + " wants only " + offers.getFirst().given() + " with seed " + seed);
				all.add(offers);
			}
			assertTrue(all.size() > 50, race + " always offers the same");
		}
	}

	@Test
	void noblesComeToLargerPlaces() {
		assertEquals(Rank.NONE, Rank.of(11));
		assertEquals(Rank.BARON, Rank.of(12));
		assertEquals(Rank.COUNT, Rank.of(30));
		assertEquals("baroness", Rank.BARON.title(0));
		assertEquals("count", Rank.COUNT.title(1));
		assertTrue(Rank.COUNT.deals() > Rank.BARON.deals() && Rank.BARON.deals() > Rank.NONE.deals());
	}
}
