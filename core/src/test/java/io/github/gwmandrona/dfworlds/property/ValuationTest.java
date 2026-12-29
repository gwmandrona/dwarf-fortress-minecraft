package io.github.gwmandrona.dfworlds.property;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.property.Holding.Kind;
import io.github.gwmandrona.dfworlds.property.Valuation.Buyer;
import org.junit.jupiter.api.Test;

/** Checks what land and houses cost. */
class ValuationTest {
	private static final int FLOOR = 162;

	private static Valuation.Town quiet(int size) { return new Valuation.Town(size, false, false, false, false, false); }

	@Test
	void largerTownsAndBetterPlacesCostMore() {
		for (int size = 1; size < 3; size++) {
			assertTrue(Valuation.of(Kind.PLOT, 0, 2, false, quiet(size)).price() > Valuation.of(Kind.PLOT, 0, 2, false, quiet(size - 1)).price());
		}
		for (int size = 0; size < 3; size++) {
			int plot = Valuation.of(Kind.PLOT, 0, 2, false, quiet(size)).price();
			assertTrue(Valuation.of(Kind.PLOT, 0, 1, false, quiet(size)).price() > plot);
			assertTrue(Valuation.of(Kind.PLOT, 0, 3, false, quiet(size)).price() < plot);
			assertTrue(Valuation.of(Kind.ESTATE, 0, 2, false, quiet(size)).price() > 2 * plot);
			assertTrue(Valuation.of(Kind.HOUSE, FLOOR, 2, false, quiet(size)).price() > plot);
			assertTrue(Valuation.of(Kind.HOUSE, FLOOR, 2, true, quiet(size)).price() < Valuation.of(Kind.HOUSE, FLOOR, 2, false, quiet(size)).price());
		}
	}

	@Test
	void friendsPayLess() {
		Valuation land = Valuation.of(Kind.PLOT, 0, 2, false, quiet(1));
		int before = Integer.MAX_VALUE;
		for (Buyer buyer : Buyer.values()) {
			int price = land.to(buyer).price();
			assertTrue(price < before, buyer + " pays " + price);
			before = price;
		}
	}

	@Test
	void aHouseIsWorthSavingFor() {
		int easy = Prices.quest(1);
		assertTrue(Coins.silver(easy) < Valuation.of(Kind.PLOT, 0, 2, false, quiet(0)).price(), "One errand buys land");
		int house = Valuation.of(Kind.HOUSE, FLOOR, 2, false, quiet(2)).price();
		assertTrue(house >= Coins.silver(150) && house <= Coins.silver(400), "A house costs " + Coins.words(house));
	}

	@Test
	void nobodyGetsRichByMovingHouse() {
		Valuation cheap = Valuation.of(Kind.HOUSE, FLOOR, 3, true, new Valuation.Town(2, true, false, true, false, true)).to(Buyer.LORD);
		Valuation dear = Valuation.of(Kind.HOUSE, FLOOR, 1, false, new Valuation.Town(2, false, true, false, true, false));
		assertEquals(cheap.price(), dear.refund(cheap.price()));
		assertTrue(dear.refund(dear.price()) < dear.price());
		assertTrue(dear.ransom() < dear.price() / 2);
	}
}
