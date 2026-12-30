package io.github.gwmandrona.dfworlds.alchemy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Locale;
import io.github.gwmandrona.dfworlds.trade.Worth;

/**
 * Something that has an essence. {@code dfworlds/substances.txt} lists them all.
 *
 * @param item   its id, without a namespace for Minecraft's own
 * @param place  in its family, counted from 0
 * @param potent true for rare ones, which have more of their essence
 */
public record Substance(String item, Family family, int place, boolean potent) {
	private static final Map<String, Substance> BY_ITEM = new HashMap<>();
	/** In the order of the file. */
	public static final List<Substance> ALL = read();

	private static List<Substance> read() {
		List<Substance> all = new ArrayList<>();
		int[] places = new int[Family.values().length];
		for (String line : Worth.lines("substances.txt")) {
			String[] parts = line.split("\\|");
			Family family = Family.valueOf(parts[0].strip().toUpperCase(Locale.ROOT));
			Substance made = new Substance(parts[1].strip(), family, places[family.ordinal()]++, parts.length > 2 && parts[2].strip().equals("potent"));
			if (BY_ITEM.put(made.item, made) != null) throw new IllegalStateException(made.item + " is there twice");
			all.add(made);
		}
		return List.copyOf(all);
	}

	/** Null if there is nothing in it. */
	public static Substance of(String item) { return BY_ITEM.get(item); }

	/** How much there is of its own essence. */
	public int strength() { return potent ? 3 : 2; }
}
