package io.github.gwmandrona.dfworlds.living;

/**
 * Something that a player does as the servant of a ruler, as a lord or as a ruler.
 *
 * @param target a site, or a people for those that are about one. -1 where the whole realm is meant.
 * @param word   the {@link Reign.Rate} for {@link Kind#TAX}. For {@link Kind#SWEAR} and {@link Kind#CROWN}, "feminine" or "masculine".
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
}
