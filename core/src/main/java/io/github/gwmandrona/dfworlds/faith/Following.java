package io.github.gwmandrona.dfworlds.faith;

import java.util.*;

/**
 * What the people of one town believe.
 *
 * @param shares percent of the people by {@link Creed}. What is missing to a hundred belongs to those who pray to nobody.
 * @param temple the faith that holds the town's temple, or -1. It changes hands only once most people have turned away from it.
 */
public record Following(SortedMap<Integer, Integer> shares, int temple) {
	public static final Following NONE = new Following(new TreeMap<>(), -1);
	/** Fewer than this many percent do not hold together. */
	private static final int FEWEST = 3;

	public Following {
		shares = Collections.unmodifiableSortedMap(new TreeMap<>(shares));
	}

	public int of(int creed) { return shares.getOrDefault(creed, 0); }

	/** The faith of most people, or -1 if they have none. */
	public int largest() {
		// The one that has the temple stays ahead when it is even.
		return shares.entrySet().stream().max(Comparator.comparingInt((Map.Entry<Integer, Integer> e) -> e.getValue()).thenComparing(e -> e.getKey() == temple)
			.thenComparing(e -> -Math.abs(e.getKey()))).map(Map.Entry::getKey).orElse(-1);
	}

	/** Some people take up a faith, or leave it if {@code by} is negative. Those who join come from all others alike. */
	public Following with(int creed, int by) {
		int before = of(creed), now = Math.clamp(before + by, 0, 100);
		SortedMap<Integer, Integer> after = new TreeMap<>();
		if (now > before) {
			double left = (100.0 - now) / (100 - before);
			shares.forEach((id, share) -> { if (id != creed && share * left >= FEWEST) after.put(id, (int) Math.round(share * left)); });
		} else {
			after.putAll(shares);
			after.remove(creed);
		}
		if (now >= FEWEST) after.put(creed, now);
		// Rounding must not make more people than there are.
		int over = after.values().stream().mapToInt(i -> i).sum() - 100;
		if (over > 0) after.entrySet().stream().filter(e -> e.getKey() != creed).max(Map.Entry.comparingByValue()).ifPresent(e -> after.merge(e.getKey(), -over, Integer::sum));
		return new Following(after, temple);
	}

	public Following templeOf(int creed) { return new Following(shares, creed); }

	/** Without the faiths that nobody may know of. */
	public Following without(Collection<Integer> creeds) {
		SortedMap<Integer, Integer> open = new TreeMap<>(shares);
		open.keySet().removeAll(creeds);
		return new Following(open, temple);
	}

	/**
	 * What one of them believes. It fits the shares, and as those change, only as many people as it takes change with them.
	 *
	 * @param own what this person believed at first, or -1. They hold on to it longer than others.
	 * @return a {@link Creed}, or -1 if they pray to nobody
	 */
	public int faithOf(int person, int own) {
		int best = -1;
		double most = Double.NEGATIVE_INFINITY;
		int nobody = 100 - shares.values().stream().mapToInt(i -> i).sum();
		SortedMap<Integer, Integer> all = new TreeMap<>(shares);
		if (nobody > 0) all.put(-1, nobody);
		for (Map.Entry<Integer, Integer> each : all.entrySet()) {
			double weight = each.getValue() * (each.getKey() == own && own != -1 ? 2 : 1);
			double luck = new Random((person * 7_919L + each.getKey()) * 0x9E3779B97F4A7C15L).nextDouble();
			double score = Math.log(Math.max(luck, 1e-9)) / weight;
			if (score > most) {
				most = score;
				best = each.getKey();
			}
		}
		return best;
	}

	public String write() {
		StringBuilder text = new StringBuilder().append(temple);
		shares.forEach((creed, share) -> text.append(',').append(creed).append(':').append(share));
		return text.toString();
	}

	public static Following read(String text) {
		if (text == null || text.isEmpty()) return NONE;
		String[] parts = text.split(",");
		SortedMap<Integer, Integer> shares = new TreeMap<>();
		for (int i = 1; i < parts.length; i++) shares.put(Integer.valueOf(parts[i].substring(0, parts[i].indexOf(':'))), Integer.valueOf(parts[i].substring(parts[i].indexOf(':') + 1)));
		return new Following(shares, Integer.parseInt(parts[0]));
	}
}
