package io.github.gwmandrona.dfworlds.fortress;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** What a settler gets done in one shift, and what a fortress eats and drinks in a day. Nothing here knows of Minecraft. */
public final class Work {
	/** Stands for the drinks of whoever lives there. */
	public static final String ALE = "ale";
	/** Nobody makes more of a thing than this. */
	static final int ENOUGH = 128;
	/** Times a job is done in one shift. */
	private static final int ROUNDS = 4;
	/** What each person eats in a day. */
	static final int PORTIONS = 2;
	/** Chance to get twice as much done, for each level of skill. */
	private static final double GIFTED = 0.04;

	/** @param made how many came of it, or 0 if {@code problem} says why none did */
	public record Result(String item, int made, String problem) {
		static Result none(String problem) {
			return new Result("", 0, problem);
		}
	}

	private record Recipe(String from, int needed, String to, int made) {
	}

	private static final List<Recipe> COOKING = List.of(new Recipe("beef", 1, "cooked_beef", 1), new Recipe("porkchop", 1, "cooked_porkchop", 1),
		new Recipe("mutton", 1, "cooked_mutton", 1), new Recipe("chicken", 1, "cooked_chicken", 1), new Recipe("rabbit", 1, "cooked_rabbit", 1),
		new Recipe("cod", 1, "cooked_cod", 1), new Recipe("salmon", 1, "cooked_salmon", 1), new Recipe("potato", 1, "baked_potato", 1),
		new Recipe("wheat", 2, "bread", 1));
	private static final List<Recipe> BREWING = List.of(new Recipe("wheat", 2, ALE, 2), new Recipe("sweet_berries", 3, ALE, 2),
		new Recipe("apple", 2, ALE, 2), new Recipe("sugar_cane", 3, ALE, 2), new Recipe("potato", 2, ALE, 2));
	private static final List<Recipe> CUTTING = List.of(new Recipe("cobblestone", 2, "stone_bricks", 2), new Recipe("cobbled_deepslate", 2, "deepslate_bricks", 2));
	private static final List<Recipe> SAWING = List.of("oak", "spruce", "birch", "dark_oak", "jungle", "acacia", "cherry", "mangrove").stream()
		.map(wood -> new Recipe(wood + "_log", 1, wood + "_planks", 4)).toList();
	/** Cooked food, which people are glad of, and then what they eat when there is nothing better. */
	private static final List<String> MEALS = List.of("cooked_beef", "cooked_porkchop", "cooked_mutton", "cooked_chicken", "cooked_rabbit", "cooked_salmon",
		"cooked_cod", "pumpkin_pie", "baked_potato", "bread");
	private static final List<String> SCRAPS = List.of("carrot", "apple", "potato", "beetroot", "sweet_berries", "melon_slice");
	/** Ingots for what a guard can use. */
	private static final Map<String, Integer> ARMS = Map.of("iron_sword", 2, "iron_helmet", 5, "iron_chestplate", 8, "iron_leggings", 7, "iron_boots", 4);

	private static final String TIN = "dfworlds:tin_ingot", BRONZE = "dfworlds:bronze_ingot", STEEL = "dfworlds:steel_ingot";
	private static final Map<String, String> SMELTING = new TreeMap<>(Map.of("raw_iron", "iron_ingot", "raw_copper", "copper_ingot", "dfworlds:raw_tin", TIN));
	private static final List<String> FLUX = List.of("calcite", "dripstone_block");
	/** Iron that nobody turns into steel, for everything else that needs it. */
	private static final int SPARE_IRON = 16;

	private Work() {
	}

	/**
	 * Does one shift of a job that needs nothing but the stores. Not for farmers, whose work is in the fields.
	 *
	 * @param level  how skilled the worker is
	 * @param wood   the kind of tree that grows around here, such as "oak"
	 * @param wanted what the guards lack, for a smith
	 */
	public static Result shift(Job job, Stock stock, int level, String wood, List<String> wanted, Random random) {
		boolean twice = random.nextDouble() < level * GIFTED;
		return switch (job) {
			case MINER -> dig(stock, twice ? 2 : 1, random);
			case WOODCUTTER -> bring(stock, wood + "_log", twice ? 6 : 3);
			case COOK -> make(stock, COOKING, twice, "Nothing to cook");
			case BREWER -> make(stock, BREWING, twice, "Nothing to brew from");
			case MASON -> make(stock, CUTTING, twice, "No cobblestone");
			case CARPENTER -> make(stock, SAWING, twice, "No logs");
			case SMITH -> forge(stock, wanted, twice);
			default -> Result.none("");
		};
	}

	private static Result bring(Stock stock, String item, int count) {
		if (stock.count(item) >= ENOUGH) return Result.none("There is enough of it");
		int stored = stock.put(item, count);
		return stored == 0 ? Result.none("The stores are full") : new Result(item, stored, "");
	}

	private static Result dig(Stock stock, int times, Random random) {
		int find = random.nextInt(100);
		// Somebody who has stone enough still looks for ore.
		String ore = find < 25 ? "coal" : find < 45 ? "raw_iron" : find < 48 ? "raw_gold" : "";
		Result stone = bring(stock, "cobblestone", 6 * times);
		if (ore.isEmpty()) return stone;
		Result found = bring(stock, ore, (ore.equals("raw_gold") ? 1 : 2) * times);
		return found.made() > 0 ? found : stone;
	}

	/** Makes the thing there is least of. */
	private static Result make(Stock stock, List<Recipe> recipes, boolean twice, String problem) {
		Recipe best = null;
		boolean enough = false;
		for (Recipe recipe : recipes) {
			if (stock.count(recipe.from()) < recipe.needed()) continue;
			if (stock.count(recipe.to()) >= ENOUGH) enough = true;
			else if (best == null || stock.count(recipe.to()) < stock.count(best.to())) best = recipe;
		}
		if (best == null) return Result.none(enough ? "There is enough of it" : problem);
		int rounds = Math.min(ROUNDS, stock.count(best.from()) / best.needed());
		int stored = stock.put(best.to(), rounds * best.made() * (twice ? 2 : 1));
		if (stored == 0) return Result.none("The stores are full");
		stock.take(best.from(), rounds * best.needed());
		return new Result(best.to(), stored, "");
	}

	private static Result forge(Stock stock, List<String> wanted, boolean twice) {
		for (String item : wanted) {
			int cost = ARMS.getOrDefault(item, 0);
			if (cost == 0 || stock.count(item) > 0 || stock.count("iron_ingot") < cost) continue;
			if (stock.put(item, 1) == 0) return Result.none("The stores are full");
			stock.take("iron_ingot", cost);
			return new Result(item, 1, "");
		}
		// An alloy is worth more than what goes into it, so it comes first, but some iron stays iron.
		if (stock.count("iron_ingot") > SPARE_IRON && stock.count("coal") > ROUNDS && stock.count(STEEL) < ENOUGH) {
			String flux = FLUX.stream().filter(stone -> stock.count(stone) > 0).findFirst().orElse(null);
			if (flux != null) return alloy(stock, STEEL, 1, twice, "iron_ingot", "coal", flux);
		}
		if (stock.count("copper_ingot") > 0 && stock.count(TIN) > 0 && stock.count(BRONZE) < ENOUGH) {
			return alloy(stock, BRONZE, 2, twice, "copper_ingot", TIN);
		}
		String raw = null;
		boolean enough = false;
		for (String metal : SMELTING.keySet()) {
			if (stock.count(metal) == 0) continue;
			if (stock.count(SMELTING.get(metal)) >= ENOUGH) enough = true;
			else if (raw == null || stock.count(SMELTING.get(metal)) < stock.count(SMELTING.get(raw))) raw = metal;
		}
		if (raw == null) return Result.none(enough ? "There is enough of it" : "No raw metal");
		int rounds = Math.min(ROUNDS, Math.min(stock.count(raw), stock.count("coal") * 4));
		if (rounds == 0) return Result.none("No coal");
		String bar = SMELTING.get(raw);
		int stored = stock.put(bar, twice ? rounds * 2 : rounds);
		if (stored == 0) return Result.none("The stores are full");
		stock.take(raw, rounds);
		stock.take("coal", (rounds + 3) / 4);
		return new Result(bar, stored, "");
	}

	/** Melts one of each together, a few times over. */
	private static Result alloy(Stock stock, String made, int each, boolean twice, String... parts) {
		int rounds = ROUNDS;
		for (String part : parts) rounds = Math.min(rounds, stock.count(part));
		int stored = stock.put(made, rounds * each * (twice ? 2 : 1));
		if (stored == 0) return Result.none("The stores are full");
		for (String part : parts) stock.take(part, rounds);
		return new Result(made, stored, "");
	}

	/** How someone's day was. */
	public enum Fare { FEAST, FED, HUNGRY }

	/** One person eats for a day. Whoever finds less than half of what they need goes hungry. */
	public static Fare eat(Stock stock) {
		int meals = 0, eaten = 0;
		for (int i = 0; i < PORTIONS; i++) {
			String food = MEALS.stream().filter(f -> stock.count(f) > 0).findFirst().orElse(null);
			if (food != null) meals++;
			else food = SCRAPS.stream().filter(f -> stock.count(f) > 0).findFirst().orElse(null);
			if (food == null) break;
			stock.take(food, 1);
			eaten++;
		}
		return meals == PORTIONS ? Fare.FEAST : eaten * 2 >= PORTIONS ? Fare.FED : Fare.HUNGRY;
	}

	/** True if there was something to drink. */
	public static boolean drink(Stock stock) {
		if (stock.count(ALE) == 0) return false;
		stock.take(ALE, 1);
		return true;
	}

	/** Portions of food in the stores. */
	public static int food(Stock stock) {
		return MEALS.stream().mapToInt(stock::count).sum() + SCRAPS.stream().mapToInt(stock::count).sum();
	}

	/** How many days that lasts, or -1 if nobody eats. */
	public static int days(Stock stock, int people) {
		return people == 0 ? -1 : food(stock) / (people * PORTIONS);
	}
}
