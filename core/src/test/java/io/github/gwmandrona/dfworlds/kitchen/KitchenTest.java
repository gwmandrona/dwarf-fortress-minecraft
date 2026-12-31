package io.github.gwmandrona.dfworlds.kitchen;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Cooking is easy to see through, recipes are worth learning, every town has a dish of its own, and nobody loses anything by eating. */
class KitchenTest {
	private static List<Ingredient> parts(String... items) { return Arrays.stream(items).map(Ingredient::of).toList(); }

	/** Something that this recipe takes. */
	private static List<Ingredient> partsFor(Recipe recipe) {
		return recipe.needs().stream().map(need -> Ingredient.ALL.stream().filter(i -> Recipe.takes(need, i)).findFirst().orElseThrow(() -> new AssertionError("Nothing is " + need + " for " + recipe.title()))).toList();
	}

	@Test
	void whatGoesInDecidesWhatComesOut() {
		Dish stew = Kitchen.improvise(parts("beef", "carrot", "potato"));
		assertEquals("Beef and Carrot Stew", stew.title());
		assertEquals(Map.of(Boon.WALL, 1), stew.boons(), "the first wins a tie");
		assertEquals(Map.of(Boon.WAVES, 2), Kitchen.improvise(parts("cod", "salmon", "potato", "cod")).boons(), "three for the same are stronger");
		assertEquals(Style.PIE, Kitchen.improvise(parts("wheat", "apple")).style());
		assertEquals(Style.BISCUITS, Kitchen.improvise(parts("wheat", "wheat")).style());
		assertEquals("Wheat Biscuits", Kitchen.improvise(parts("wheat", "wheat")).title());
		assertEquals(Style.SOUP, Kitchen.improvise(parts("carrot", "beetroot")).style());
		assertEquals(Style.COMPOTE, Kitchen.improvise(parts("apple", "sugar")).style());
		// More variety feeds and lasts longer.
		assertTrue(Kitchen.improvise(parts("beef", "carrot", "potato")).minutes() > Kitchen.improvise(parts("beef", "beef", "beef")).minutes());
	}

	@Test
	void everyBoonCanBeCooked() {
		assertEquals(EnumSet.allOf(Boon.class), Ingredient.ALL.stream().map(Ingredient::boon).collect(Collectors.toSet()));
		assertEquals(EnumSet.allOf(Fare.class), Ingredient.ALL.stream().map(Ingredient::fare).collect(Collectors.toSet()));
		assertEquals(EnumSet.allOf(Boon.class), Recipe.KNOWN.stream().flatMap(r -> r.boons().keySet().stream()).collect(Collectors.toSet()));
	}

	@Test
	void recipesArePossibleAndBetter() {
		assertEquals(Recipe.KNOWN.size(), Recipe.KNOWN.stream().map(Recipe::key).distinct().count());
		for (Recipe recipe : Recipe.KNOWN) {
			List<Ingredient> parts = partsFor(recipe);
			assertTrue(recipe.fits(parts), recipe.title());
			List<Ingredient> turned = new ArrayList<>(parts);
			Collections.reverse(turned);
			assertTrue(recipe.fits(turned), recipe.title() + " in another order");
			assertFalse(recipe.fits(parts.subList(1, parts.size())), recipe.title() + " without something");
			assertSame(recipe, Kitchen.find(parts, Recipe.KNOWN));
			assertTrue(parts.size() >= Kitchen.LEAST && parts.size() <= Kitchen.MOST);
			Dish made = recipe.dish(parts), plain = Kitchen.improvise(parts);
			assertTrue(made.minutes() > plain.minutes() && made.boons().size() == 2, recipe.title());
			if (recipe.people().equals("ELF")) assertFalse(made.fares().contains(Fare.MEAT), recipe.title());
		}
	}

	@Test
	void everyTownHasItsOwnDish() {
		Set<String> titles = new HashSet<>();
		Set<Boon> boons = new HashSet<>();
		for (String people : List.of("DWARF", "HUMAN", "ELF", "GOBLIN")) {
			for (int site = 0; site < 60; site++) {
				Recipe recipe = Recipe.local("The Realms of Soul", site, people + site, people);
				assertEquals(recipe, Recipe.local("The Realms of Soul", site, people + site, people));
				assertTrue(recipe.fits(partsFor(recipe)), recipe.toString());
				assertEquals(Boon.MOST, recipe.boons().values().iterator().next());
				assertEquals(2, recipe.boons().size(), recipe.toString());
				if (people.equals("ELF")) assertFalse(recipe.dish(List.of()).fares().contains(Fare.MEAT));
				titles.add(recipe.title());
				boons.add(recipe.boons().keySet().iterator().next());
			}
		}
		assertEquals(240, titles.size());
		assertEquals(Boon.values().length, boons.size());
		int same = 0;
		for (int site = 0; site < 60; site++) if (Recipe.local("One World", site, "T", "HUMAN").needs().equals(Recipe.local("Another", site, "T", "HUMAN").needs())) same++;
		assertTrue(same < 10, "Two worlds cook alike: " + same);
		// What players learned depends on this. If it fails, the dice fall in another order.
		assertEquals("[mutton, mutton, dfworlds:quarry_bush, DAIRY]", Recipe.local("The Realms of Soul", 7, "T", "DWARF").needs().toString());
	}

	@Test
	void timeIsKindToDrinkAndNotUnkindToFood() {
		assertNull(Age.of(Age.DAY / 4));
		assertEquals(Age.YOUNG, Age.of(Age.DAY));
		assertEquals(Age.VINTAGE, Age.of(20L * Age.DAY));
		for (Age age : Age.values()) if (age.next() != null) assertTrue(age.next().minutes() > age.minutes() && age.next().level() >= age.level());
		assertEquals(Freshness.HOT, Freshness.of(Style.STEW, 10, 11));
		assertEquals(Freshness.FRESH, Freshness.of(Style.STEW, 10, 18));
		assertEquals(Freshness.OLD, Freshness.of(Style.STEW, 10, 19));
		assertEquals(Freshness.FRESH, Freshness.of(Style.BISCUITS, 10, 80));
		assertEquals(Freshness.HOT, Freshness.of(Style.STEW, 10, 2), "a clock that was turned back");
		for (Liquor liquor : Liquor.values()) assertSame(liquor, Liquor.from(liquor.base()));
	}

	@Test
	void nobodyLosesByEating() {
		Meals.Course feast = new Meals.Course("Feast", Map.of(Boon.DELVE, 3, Boon.WALL, 1), 20_000), snack = new Meals.Course("Snack", Map.of(Boon.ROAD, 1), 6_000), ale = new Meals.Course("Ale", Map.of(Boon.WALL, 2), 8_000);
		Meals now = Meals.NONE.eat(feast).eat(snack);
		assertEquals(feast, now.meal(), "a snack drives out nothing");
		now = now.drink(ale);
		assertEquals(new Meals.Now(3, 8_000), now.boons().get(Boon.WALL), "a meal and a drink add up");
		assertEquals(3, now.drink(new Meals.Course("Strong", Map.of(Boon.DELVE, 2), 20_000)).boons().get(Boon.DELVE).level(), "never above the most");
		now = now.after(8_000);
		assertTrue(now.drink().isOver());
		assertEquals(new Meals.Now(1, 12_000), now.boons().get(Boon.WALL));
		assertEquals(snack, now.after(11_000).eat(snack).meal(), "once little is left, a new one takes its place");
		assertTrue(now.after(12_000).isEmpty() && now.after(12_000).boons().isEmpty());
	}

	@Test
	void aFeastIsMoreThanItsBestDish() {
		Dish roast = Recipe.of("dwarf.roast", Recipe.KNOWN).dish(List.of()), soup = Kitchen.improvise(parts("carrot", "carrot")), salad = Recipe.of("elf.salad", Recipe.KNOWN).dish(List.of()), fish = Kitchen.improvise(parts("cod", "salmon"));
		assertEquals(Map.of(Boon.DELVE, 2, Boon.WALL, 1, Boon.WATCH, 1, Boon.CHASE, 1), Kitchen.feast(List.of(roast, soup, salad, fish)));
	}

	@Test
	void peopleHaveOpinions() {
		int loved = 0, hated = 0;
		Dish stew = Recipe.of("dwarf.stew", Recipe.KNOWN).dish(List.of());
		for (int id = 0; id < 1000; id++) {
			for (String people : List.of("DWARF", "HUMAN", "ELF")) {
				Palate palate = Palate.of(id, people);
				assertNotEquals(palate.loves(), palate.hates());
				if (people.equals("ELF")) assertEquals(Palate.Verdict.HATED, palate.of(stew.fares()));
				if (people.equals("DWARF")) loved += palate.of(stew.fares()) == Palate.Verdict.LOVED ? 1 : 0;
				if (people.equals("DWARF")) hated += palate.of(stew.fares()) == Palate.Verdict.HATED ? 1 : 0;
			}
		}
		assertTrue(loved > 500 && loved < 850 && hated > 50, loved + " love it and " + hated + " hate it");
	}

	@Test
	void cooksPayFairly() {
		Set<Boon> meals = EnumSet.noneOf(Boon.class);
		for (int site = 0; site < 200; site++) {
			Wanted wanted = Wanted.of(site, 3);
			assertTrue((wanted.boon() == null) != (wanted.age() == null) && wanted.count() >= 3 && wanted.count() <= 5);
			assertTrue(wanted.pay() >= 7 && wanted.pay() <= 14, wanted.toString());
			if (wanted.boon() != null) meals.add(wanted.boon());
		}
		assertEquals(EnumSet.allOf(Boon.class), meals);
	}
}
