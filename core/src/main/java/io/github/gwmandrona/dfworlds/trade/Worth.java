package io.github.gwmandrona.dfworlds.trade;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What every item is worth, in copper. {@code dfworlds/worth.txt} says it for what is gathered. What is made from that is
 * worth what it takes to make it, by the cheapest recipe, so that no recipe turns bought goods into money.
 */
public final class Worth {
	/**
	 * One way to make something.
	 *
	 * @param ingredients for each thing it takes, the items that will do
	 */
	public record Recipe(String result, int count, List<List<String>> ingredients) {
	}

	private record Line(Pattern item, double worth) {
	}

	private static final String MINECRAFT = "minecraft:";
	/** Below this a change does not count, or two recipes that undo each other would go on for ever. */
	private static final double SMALLEST = 1e-9;

	private static final Map<String, Double> ANIMALS = lines("worth.txt").stream().filter(line -> line.startsWith(Stock.ANIMAL)).map(line -> line.split(" "))
		.collect(Collectors.toUnmodifiableMap(parts -> parts[0], parts -> Double.parseDouble(parts[1])));

	private final Map<String, Double> worth;

	private Worth(Map<String, Double> worth) {
		this.worth = worth;
	}

	/**
	 * @param items ids of all items there are
	 * @param left  what stays behind of an ingredient, such as the bucket of milk
	 */
	public static Worth of(Collection<String> items, Collection<Recipe> recipes, Map<String, String> left) {
		List<Line> table = table();
		Map<String, Double> worth = new HashMap<>();
		Set<String> never = new HashSet<>();
		for (String full : items) {
			String item = brief(full);
			for (Line line : table) {
				if (line.item.matcher(item).matches()) {
					worth.put(item, line.worth);
				}
			}
			if (worth.getOrDefault(item, 1.0) == 0) {
				worth.remove(item);
				never.add(item);
			}
		}
		Map<String, String> rest = new HashMap<>();
		left.forEach((item, stays) -> rest.put(brief(item), brief(stays)));
		boolean changed = true;
		while (changed) {
			changed = false;
			for (Recipe recipe : recipes) {
				String result = brief(recipe.result);
				double price = never.contains(result) ? Double.MAX_VALUE : cost(recipe, worth, rest) / recipe.count;
				if (price < worth.getOrDefault(result, Double.MAX_VALUE) - SMALLEST) {
					worth.put(result, price);
					changed = true;
				}
			}
		}
		return new Worth(Map.copyOf(worth));
	}

	private static double cost(Recipe recipe, Map<String, Double> worth, Map<String, String> left) {
		double all = 0;
		for (List<String> choices : recipe.ingredients) {
			double least = choices.stream().map(Worth::brief).filter(worth::containsKey)
				.mapToDouble(item -> Math.max(0, worth.get(item) - (left.containsKey(item) ? worth.getOrDefault(left.get(item), 0.0) : 0))).min().orElse(Double.MAX_VALUE);
			if (least == Double.MAX_VALUE) {
				return Double.MAX_VALUE;
			}
			all += least;
		}
		return recipe.ingredients.isEmpty() ? Double.MAX_VALUE : all;
	}

	/** 0 for what is not traded. */
	public double of(String item) {
		return worth.getOrDefault(brief(item), 0.0);
	}

	/** What a living animal is worth, or 0 if nobody buys that kind. @param kind such as cow */
	public static double ofAnimal(String kind) {
		return ANIMALS.getOrDefault(Stock.ANIMAL + kind, 0.0);
	}

	private static String brief(String item) {
		return item.startsWith(MINECRAFT) ? item.substring(MINECRAFT.length()) : item;
	}

	private static List<Line> table() {
		List<Line> table = new ArrayList<>();
		for (String line : lines("worth.txt")) {
			String[] parts = line.split(" ");
			table.add(new Line(Pattern.compile(parts[0].replace("*", "[a-z0-9_]*")), Double.parseDouble(parts[1])));
		}
		return table;
	}

	/** Without notes and empty lines. */
	/** The lines of a file of the mod, without comments and empty ones. */
	public static List<String> lines(String file) {
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(Worth.class.getResourceAsStream("/dfworlds/" + file), StandardCharsets.UTF_8))) {
			return reader.lines().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
