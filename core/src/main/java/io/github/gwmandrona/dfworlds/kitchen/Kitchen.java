package io.github.gwmandrona.dfworlds.kitchen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** What becomes of what is in a pot. No dice and no secrets: what a cook puts in is what they get. */
public final class Kitchen {
	/** The least and the most that make a dish. Each thing that goes in makes one serving. */
	public static final int LEAST = 2, MOST = 5;
	private static final int MINUTES = 5, FILLING = 3;
	/** So many that are good for the same make it stronger. */
	private static final int STRONG = 3;

	private Kitchen() {}

	/** Something without a recipe. @param parts in the order they went in, at least {@link #LEAST} */
	public static Dish improvise(List<Ingredient> parts) {
		Map<Boon, Integer> count = new LinkedHashMap<>();
		for (Ingredient part : parts) count.merge(part.boon(), 1, Integer::sum);
		// What went in first wins a tie.
		Map.Entry<Boon, Integer> best = null;
		for (Map.Entry<Boon, Integer> each : count.entrySet()) if (best == null || each.getValue() > best.getValue()) best = each;
		int kinds = new LinkedHashSet<>(parts).size();
		Style style = Style.of(parts);
		List<Fare> fares = List.copyOf(new LinkedHashSet<>(parts.stream().map(Ingredient::fare).toList()));
		return new Dish("", title(parts, style), style, Map.of(best.getKey(), best.getValue() >= STRONG ? 2 : 1), MINUTES + kinds, FILLING + kinds, color(fares), fares);
	}

	/** What these make, for somebody who may not know the recipe yet. The better recipe wins if two fit. */
	public static Recipe find(List<Ingredient> parts, List<Recipe> recipes) {
		Recipe found = null;
		for (Recipe recipe : recipes) if (recipe.fits(parts) && (found == null || recipe.site() >= 0 && found.site() < 0)) found = recipe;
		return found;
	}

	private static String title(List<Ingredient> parts, Style style) {
		List<String> words = new ArrayList<>(new LinkedHashSet<>(parts.stream().filter(p -> p.fare() != Fare.SPICE && p.fare() != Fare.DRINK && !(style != Style.BISCUITS && p.fare() == Fare.GRAIN)).map(Ingredient::word).toList()));
		if (words.isEmpty()) words.add(parts.getFirst().word());
		return words.getFirst() + (words.size() > 1 ? " and " + words.get(1) : "") + " " + style.title();
	}

	/** The first two things in it show the most. */
	static int color(List<Fare> fares) {
		int a = fares.getFirst().color(), b = fares.get(Math.min(1, fares.size() - 1)).color(), mixed = 0;
		for (int shift = 0; shift <= 16; shift += 8) mixed |= ((a >> shift & 255) * 2 + (b >> shift & 255)) / 3 << shift;
		return mixed;
	}

	/**
	 * What a whole table does: all that the best dish does, and the main boon of every other one as well.
	 *
	 * @param dishes different ones, the best first
	 */
	public static Map<Boon, Integer> feast(List<Dish> dishes) {
		if (dishes.isEmpty()) return Map.of();
		Map<Boon, Integer> all = new LinkedHashMap<>(dishes.getFirst().boons());
		for (Dish more : dishes.subList(1, dishes.size())) if (all.size() < Boon.MOST + 1 || all.containsKey(more.main())) all.merge(more.main(), 1, Math::max);
		return Collections.unmodifiableMap(all);
	}
}
