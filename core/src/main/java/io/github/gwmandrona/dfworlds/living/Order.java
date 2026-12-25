package io.github.gwmandrona.dfworlds.living;

import java.util.*;

/**
 * Something that a player does as the servant of a ruler, as a lord or as a ruler.
 *
 * @param target a site, or a people for those that are about one. -1 where the whole realm is meant.
 * @param word   the {@link Reign.Rate} for {@link Kind#TAX}. For {@link Kind#GRANT} and {@link Kind#CROWN}, "feminine" or "masculine".
 */
public record Order(Kind kind, int target, String word) {
	public static final String FEMININE = "feminine", MASCULINE = "masculine";

	/** What it is, and how many emeralds it takes. */
	public enum Kind {
		SWEAR(0), RENOUNCE(0), GRANT(0), YIELD(0), HEIR(0), BACK(0), CROWN(0), ABDICATE(0), TAX(0),
		FEAST(15), WALL(48), RELIEF(24), HOUSES(32), WAR(0), MARCH(20), PEACE(0);

		private final int cost;

		Kind(int cost) { this.cost = cost; }

		public int cost() { return cost; }
	}

	public static Order of(Kind kind, int target) { return new Order(kind, target, ""); }

	/** The form that {@link #read} takes, such as "tax:12:LOW". */
	public String write() { return kind.name().toLowerCase(Locale.ROOT) + ":" + target + (word.isEmpty() ? "" : ":" + word); }

	/** Empty if the text is no order. It can come from a client, so it can be anything. */
	public static Optional<Order> read(String text) {
		String[] parts = text.split(":", 3);
		Kind kind = Arrays.stream(Kind.values()).filter(k -> k.name().toLowerCase(Locale.ROOT).equals(parts[0])).findFirst().orElse(null);
		if (kind == null || parts.length < 2 || !parts[1].matches("-1|\\d{1,9}")) return Optional.empty();
		String word = parts.length < 3 ? "" : parts[2];
		if (kind == Kind.TAX ? Arrays.stream(Reign.Rate.values()).noneMatch(r -> r.name().equals(word)) : !List.of("", FEMININE, MASCULINE).contains(word)) return Optional.empty();
		return Optional.of(new Order(kind, Integer.parseInt(parts[1]), word));
	}
}
