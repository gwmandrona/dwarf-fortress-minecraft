package io.github.gwmandrona.dfworlds.smithing;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What somebody found out about the metals of their world. Draws every conclusion about the ring that has to be true. */
public final class Assay {
	/** Every order of the ring that differs from the others, as the place of each addition. The first one always has place 0. */
	private static List<int[]> orders;

	private static final int MOST_MADE = 60;

	private final Set<Addition> traits = EnumSet.noneOf(Addition.class);
	/** How far apart two metals are, for those that were melted together or that somebody told about. */
	private final Map<Integer, Integer> measured = new HashMap<>();
	private final Set<String> made = new LinkedHashSet<>();
	/** What follows from {@link #measured}. Null if it has to be worked out again. */
	private int[] known;

	public Assay() {
	}

	/** @param facts as {@link #facts} gives them. What makes no sense is left out. */
	public Assay(Collection<String> facts, Collection<String> made) {
		for (String fact : facts) {
			String[] parts = fact.split(" ");
			Addition a = Addition.of(parts[0]), b = parts.length == 3 ? Addition.of(parts[1]) : null;
			if (a != null && parts.length == 1) {
				traits.add(a);
			} else if (a != null && b != null && a != b && parts[2].matches("[1-4]")) {
				measured.put(key(a, b), Integer.parseInt(parts[2]));
			}
		}
		this.made.addAll(made);
	}

	public Assay copy() {
		return new Assay(facts(), made);
	}

	/** Everything that has to be saved. */
	public List<String> facts() {
		List<String> all = new ArrayList<>();
		traits.forEach(addition -> all.add(addition.name()));
		for (Addition a : Addition.values()) {
			for (Addition b : Addition.values()) {
				Integer distance = a.compareTo(b) < 0 ? measured.get(key(a, b)) : null;
				if (distance != null) {
					all.add(a + " " + b + " " + distance);
				}
			}
		}
		return all;
	}

	/** Names of alloys that this player made, the oldest first. */
	public List<String> made() {
		return List.copyOf(made);
	}

	public boolean knowsTrait(Addition addition) {
		return traits.contains(addition);
	}

	public void learnTrait(Addition addition) {
		traits.add(addition);
	}

	/** @return true if this is news */
	public boolean measure(Addition a, Addition b, int distance) {
		if (a == b || distance(a, b) > 0) {
			return false;
		}
		measured.put(key(a, b), distance);
		known = null;
		return true;
	}

	/** Writes down what came out of the crucible. @return true if this player never made it before */
	public boolean observe(Alloy alloy) {
		if (alloy.second() != null && alloy.second() != alloy.first()) {
			measure(alloy.first(), alloy.second(), alloy.distance());
		}
		if (alloy.isSpoiled()) {
			return false;
		}
		traits.add(alloy.first());
		if (alloy.second() != null) {
			traits.add(alloy.second());
		}
		return made.size() < MOST_MADE && made.add(alloy.name());
	}

	/** How far apart these two are, or 0 if the player cannot know yet. */
	public int distance(Addition a, Addition b) {
		if (a == b) {
			return 0;
		}
		if (known == null) {
			known = conclude();
		}
		return known[key(a, b)];
	}

	/** True once everything about the ring is known. */
	public boolean isRingKnown() {
		for (Addition a : Addition.values()) {
			for (Addition b : Addition.values()) {
				if (a != b && distance(a, b) == 0) {
					return false;
				}
			}
		}
		return true;
	}

	private int[] conclude() {
		int size = Addition.values().length;
		int[] sure = new int[size * size];
		if (measured.isEmpty()) {
			return sure;
		}
		boolean first = true;
		for (int[] order : orders()) {
			if (!measured.entrySet().stream().allMatch(e -> Ring.apart(order[e.getKey() / size], order[e.getKey() % size]) == e.getValue())) {
				continue;
			}
			for (int a = 0; a < size; a++) {
				for (int b = a + 1; b < size; b++) {
					int apart = Ring.apart(order[a], order[b]), at = a * size + b;
					// -1 once two orders that are possible disagree.
					sure[at] = first || sure[at] == apart ? apart : -1;
				}
			}
			first = false;
		}
		for (int i = 0; i < sure.length; i++) {
			sure[i] = Math.max(0, sure[i]);
		}
		return sure;
	}

	private static int key(Addition a, Addition b) {
		return Math.min(a.ordinal(), b.ordinal()) * Addition.values().length + Math.max(a.ordinal(), b.ordinal());
	}

	private static synchronized List<int[]> orders() {
		if (orders == null) {
			List<int[]> all = new ArrayList<>();
			arrange(new int[Ring.SIZE], 1, 1, all);
			orders = all;
		}
		return orders;
	}

	private static void arrange(int[] places, int next, int taken, List<int[]> all) {
		if (next == places.length) {
			all.add(places.clone());
			return;
		}
		for (int place = 1; place < places.length; place++) {
			if ((taken & 1 << place) == 0) {
				places[next] = place;
				arrange(places, next + 1, taken | 1 << place, all);
			}
		}
	}
}
