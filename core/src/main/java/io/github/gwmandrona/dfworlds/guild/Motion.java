package io.github.gwmandrona.dfworlds.guild;

/**
 * Something that a guild could do next, which its members vote on.
 *
 * @param target the town where it would open a house or feed people, or the other guild. Otherwise -1.
 */
public record Motion(Kind kind, int target) {
	/** Never change the order, see {@link Temper#likes}. */
	public enum Kind { EXPAND, FEUD, PEACE, ALMS, WAGES }

	/** What it says on the slate. */
	public String words(String targetName) {
		return switch (kind) {
			case EXPAND -> "Open a house in " + targetName;
			case FEUD -> "Start a feud with " + targetName;
			case PEACE -> "Make peace with " + targetName;
			case ALMS -> "Send help to " + targetName;
			case WAGES -> "Pay members better this season";
		};
	}
}
