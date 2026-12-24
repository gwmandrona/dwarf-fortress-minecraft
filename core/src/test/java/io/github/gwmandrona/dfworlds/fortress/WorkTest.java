package io.github.gwmandrona.dfworlds.fortress;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class WorkTest {
	private static final class Heap implements Stock {
		final Map<String, Integer> items;
		int room = Integer.MAX_VALUE;

		Heap(Map<String, Integer> items) {
			this.items = new TreeMap<>(items);
		}

		@Override
		public int count(String item) {
			return items.getOrDefault(item, 0);
		}

		@Override
		public void take(String item, int count) {
			assertTrue(count(item) >= count, "Took more " + item + " than there is");
			items.merge(item, -count, Integer::sum);
		}

		@Override
		public int put(String item, int count) {
			int stored = Math.min(count, room);
			items.merge(item, stored, Integer::sum);
			return stored;
		}
	}

	private static Work.Result shift(Job job, Stock stock, String... wanted) {
		return Work.shift(job, stock, 0, "spruce", List.of(wanted), new Random(1));
	}

	@Test
	void workersTurnOneThingIntoAnother() {
		Heap stock = new Heap(Map.of("wheat", 5, "spruce_log", 10, "cobblestone", 3));
		assertEquals(new Work.Result("bread", 2, ""), shift(Job.COOK, stock));
		assertEquals(1, stock.count("wheat"));
		assertEquals("Nothing to cook", shift(Job.COOK, stock).problem());
		assertEquals(16, shift(Job.CARPENTER, stock).made());
		assertEquals(6, stock.count("spruce_log"));
		assertEquals(new Work.Result("stone_bricks", 2, ""), shift(Job.MASON, stock));
		assertEquals(3, shift(Job.WOODCUTTER, stock).made());
		assertEquals("spruce_log", shift(Job.WOODCUTTER, stock).item());
	}

	@Test
	void smithsArmGuardsFirst() {
		Heap stock = new Heap(Map.of("raw_iron", 6, "coal", 1, "iron_ingot", 6));
		assertEquals("iron_sword", shift(Job.SMITH, stock, "iron_sword", "iron_helmet").item());
		assertEquals(new Work.Result("iron_ingot", 4, ""), shift(Job.SMITH, stock, "iron_sword", "iron_helmet"));
		assertEquals(0, stock.count("coal"));
		assertEquals("iron_helmet", shift(Job.SMITH, stock, "iron_sword", "iron_helmet").item());
		assertEquals("No coal", shift(Job.SMITH, stock).problem());
	}

	@Test
	void nothingIsLostWhenTheStoresAreFull() {
		Heap stock = new Heap(Map.of("wheat", 8));
		stock.room = 0;
		assertEquals("The stores are full", shift(Job.COOK, stock).problem());
		assertEquals(8, stock.count("wheat"));
		assertEquals("The stores are full", shift(Job.WOODCUTTER, stock).problem());
	}

	@Test
	void nobodyWorksWithoutEnd() {
		Heap stock = new Heap(Map.of("wheat", 5000, "cobblestone", 5000));
		for (int i = 0; i < 500; i++) {
			for (Job job : Job.values()) shift(job, stock);
		}
		assertTrue(stock.count("spruce_planks") < 160 && stock.count("bread") < 160 && stock.count("stone_bricks") < 160, stock.items.toString());
	}

	@Test
	void peopleEatWhatIsBest() {
		Heap stock = new Heap(Map.of("bread", 3, "apple", 2));
		assertEquals(5, Work.food(stock));
		assertEquals(Work.Fare.FEAST, Work.eat(stock));
		assertEquals(Work.Fare.FED, Work.eat(stock));
		assertEquals(Work.Fare.FED, Work.eat(stock), "One portion is half a day");
		assertEquals(Work.Fare.HUNGRY, Work.eat(stock));
		assertFalse(Work.drink(stock));
	}

	@Test
	void peopleComeWhereTheyCanLive() {
		assertEquals(0, Growth.arrivals(5, 5, 100, 0), "No beds");
		assertEquals(0, Growth.arrivals(5, 9, 3, 0), "No food");
		assertEquals(0, Growth.arrivals(5, 9, 100, 1), "Word gets round");
		assertEquals(3, Growth.arrivals(5, 9, 100, 0));
		assertEquals(0, Growth.arrivals(Growth.MOST_PEOPLE, 90, 1000, 0));
		assertEquals(0, Growth.danger(4));
		assertTrue(Growth.besiegers(5) < Growth.besiegers(25));
	}

	@Test
	void tradesFromTheOldLifeCount() {
		assertEquals(Job.BREWER, Job.of("BREWER"));
		assertEquals(Job.SMITH, Job.of("weaponsmith"));
		assertEquals(Job.GUARD, Job.of("swordsman"));
		assertEquals(Job.WOODCUTTER, Job.of("woodcutter"));
		assertEquals(Job.MINER, Job.of("miner"));
		assertEquals(Job.NONE, Job.of("standard"));
	}

	@Test
	void smithsMakeBronzeAndSteel() {
		Heap stock = new Heap(Map.of("iron_ingot", 20, "coal", 8, "calcite", 2, "copper_ingot", 3, "dfworlds:tin_ingot", 3));
		Work.Result steel = Work.shift(Job.SMITH, stock, 0, "oak", List.of(), new Random(1));
		assertEquals("dfworlds:steel_ingot", steel.item());
		assertEquals(2, steel.made());
		assertEquals(18, stock.count("iron_ingot"));
		assertEquals(0, stock.count("calcite"));
		Work.Result bronze = Work.shift(Job.SMITH, stock, 0, "oak", List.of(), new Random(1));
		assertEquals("dfworlds:bronze_ingot", bronze.item());
		assertEquals(6, bronze.made());
		assertEquals(0, stock.count("dfworlds:tin_ingot"));
	}
}
