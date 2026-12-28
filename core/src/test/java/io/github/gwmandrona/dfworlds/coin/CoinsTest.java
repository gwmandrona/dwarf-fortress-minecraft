package io.github.gwmandrona.dfworlds.coin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CoinsTest {
	@Test
	void amountsAreToldInTheFewestCoins() {
		assertEquals("2 gold and 5 silver", Coins.words(250));
		assertEquals("1 gold, 2 silver and 3 copper", Coins.words(123));
		assertEquals("4 silver", Coins.silverWords(4));
		assertEquals("nothing", Coins.words(0));
	}

	@Test
	void pricesFitInOneSlot() {
		for (int copper = 1; copper < 7000; copper++) {
			Coins.Pile price = Coins.price(copper);
			assertTrue(price.count() >= 1 && price.count() <= Coins.STACK, copper + " is " + price);
			if (copper <= 6400) assertTrue(price.worth() >= copper && price.worth() < copper + price.coin().worth(), copper + " is " + price);
		}
		assertEquals(new Coins.Pile(Coins.Coin.SILVER, 12), Coins.price(120));
		assertEquals(new Coins.Pile(Coins.Coin.COPPER, 5), Coins.price(5));
	}

	@Test
	void moneyNeverRunsOver() {
		assertEquals(Integer.MAX_VALUE, Coins.add(Integer.MAX_VALUE, 5));
		assertEquals(0, Coins.add(3, -5));
	}

	/** An hour in the fields against an hour on the road. */
	@Test
	void questsPayBetterThanWheat() {
		int earned = 0;
		// Three days pass in an hour. On each, a farmer empties two fields of 200 wheat and sells it in one town.
		for (int day = 0; day < 3; day++) {
			int today = 0;
			for (int wheat = 400; wheat > 0; ) {
				wheat -= Math.min(64, 20 + Prices.glut(20, today));
				if (wheat >= 0) today += Prices.LOAD_COPPER;
			}
			earned += today;
		}
		assertTrue(earned > Coins.silver(10), "Farmers starve: " + earned);
		assertTrue(earned < Coins.silver(Prices.quest(50) + Prices.quest(75)) / 2, "Wheat beats two hunts: " + earned);
		assertTrue(Prices.glut(20, 300) >= 40, "A town never has enough");
	}

	@Test
	void nobodyGainsBetweenTwoStalls() {
		assertTrue(Prices.LOAD_COPPER < Prices.GOODS_COPPER && Prices.CARAVAN_LOAD_COPPER < Prices.GOODS_COPPER);
	}
}
