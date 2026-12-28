package io.github.gwmandrona.dfworlds.trade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.trade.Haggle.Supply;
import io.github.gwmandrona.dfworlds.trade.Worth.Recipe;

class TradeTest {
	@Test
	void nobodyGrowsRichByReselling() {
		for (Supply supply : Supply.values()) {
			for (double worth : new double[] {0.05, 0.75, 4, 45, 1500}) {
				double ask = Haggle.ask(worth, null, supply, 1), bid = Haggle.bid(worth, supply, 1);
				assertTrue(bid < ask, supply + ": pays " + bid + " and asks " + ask);
				for (int count : new int[] {1, 7, 64, 640}) {
					assertTrue(Haggle.pay(bid * count, 0, true) < Haggle.cost(ask, count), supply + " " + worth + " x" + count);
				}
			}
		}
		// Not even by waiting for a shortage where there was plenty.
		assertTrue(Haggle.bid(1, Supply.SHORT, 1) < Haggle.ask(1, null, Supply.PLENTY, 1));
	}

	@Test
	void aFullMarketPaysLess() {
		assertEquals(0, Haggle.pay(0.9, 0, true));
		assertEquals(4, Haggle.pay(4.2, 0, true));
		int atOnce = Haggle.pay(400, 0, true);
		assertEquals(200, atOnce);
		assertTrue(Haggle.pay(400, 0, false) < atOnce);
		double bitByBit = 0;
		for (int i = 0; i < 8; i++) {
			bitByBit += Haggle.pay(50, bitByBit, true);
		}
		assertTrue(bitByBit <= atOnce && bitByBit > atOnce - 8, "Sold bit by bit: " + bitByBit);
	}

	@Test
	void whatIsMadeCostsWhatItTakesToMakeIt() {
		List<String> items = List.of("minecraft:wheat", "minecraft:bread", "hay_block", "iron_ingot", "iron_block", "iron_sword", "stick", "oak_planks", "oak_log", "birch_log", "milk_bucket", "bucket", "cake",
			"written_book", "mystery");
		Worth worth = Worth.of(items, List.of(
			new Recipe("bread", 1, List.of(List.of("wheat"), List.of("wheat"), List.of("wheat"))),
			new Recipe("hay_block", 1, java.util.Collections.nCopies(9, List.of("wheat"))),
			new Recipe("wheat", 9, List.of(List.of("hay_block"))),
			new Recipe("iron_block", 1, java.util.Collections.nCopies(9, List.of("iron_ingot"))),
			new Recipe("bucket", 1, java.util.Collections.nCopies(3, List.of("iron_ingot"))),
			new Recipe("oak_planks", 4, List.of(List.of("oak_log"))),
			new Recipe("stick", 4, List.of(List.of("oak_planks"), List.of("oak_planks"))),
			new Recipe("iron_sword", 1, List.of(List.of("stick", "mystery"), List.of("iron_ingot"), List.of("minecraft:iron_ingot"))),
			new Recipe("cake", 1, List.of(List.of("milk_bucket"), List.of("wheat"))),
			new Recipe("mystery", 1, List.of(List.of("nothing_known"))),
			new Recipe("written_book", 1, List.of(List.of("stick")))), Map.of("milk_bucket", "minecraft:bucket"));
		assertEquals(0.75, worth.of("wheat"), 1e-9);
		assertEquals(2.2, worth.of("minecraft:bread"), 1e-9);
		assertEquals(6.75, worth.of("hay_block"), 1e-9);
		assertEquals(36, worth.of("iron_block"), 1e-9);
		assertEquals(8 + 0.9 / 8, worth.of("iron_sword"), 1e-9);
		assertEquals(14 - 12 + 0.75, worth.of("cake"), 1e-9);
		assertEquals(0, worth.of("mystery"));
		assertEquals(0, worth.of("written_book"));
	}

	@Test
	void everyPeopleHasFullStalls() {
		for (Culture culture : Culture.values()) {
			for (int seed = 0; seed < 40; seed++) {
				List<Stock.Goods> hall = Stock.roll(culture, true, new Random(seed)), small = Stock.roll(culture, false, new Random(seed));
				for (Stall stall : Stall.values()) {
					long there = hall.stream().filter(g -> g.stall() == stall).count();
					assertTrue(there >= 3, culture + " has " + there + " at " + stall);
				}
				assertTrue(small.size() >= 6 && small.size() < hall.size(), culture + " village: " + small);
				assertTrue(small.stream().noneMatch(g -> g.stall() == Stall.RARITIES));
				assertTrue(hall.stream().allMatch(g -> g.count() > 0));
				assertTrue(hall.stream().allMatch(g -> !g.what().startsWith(Stock.ANIMAL) || Worth.ofAnimal(g.what().substring(Stock.ANIMAL.length())) > 0), "An animal without a price: " + hall);
			}
		}
		assertFalse(Stock.roll(Culture.ELF, true, new Random(1)).stream().anyMatch(g -> g.what().contains("iron_sword") || g.what().contains("steel")));
	}
}
