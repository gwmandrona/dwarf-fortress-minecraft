package io.github.gwmandrona.dfworlds.society;

/**
 * What one person is to another.
 *
 * @param other    the figure's id
 * @param word     what they call the other, such as "wife" or "old rival"
 * @param recorded false if the export does not say so and it was made up
 */
public record Tie(Kind kind, int other, String word, boolean recorded) {
	public enum Kind {
		SPOUSE(80), LOVER(70), PARENT(60), CHILD(70), SIBLING(40), FRIEND(45), GRUDGE(-50);

		private final int bond;

		Kind(int bond) {
			this.bond = bond;
		}

		/** From -100 to 100. */
		public int bond() { return bond; }
		public boolean isFamily() { return this != FRIEND && this != GRUDGE; }
	}

	/** What the two think of each other before anything happens between them, from -100 to 100. */
	public int bond() { return kind.bond; }
}
