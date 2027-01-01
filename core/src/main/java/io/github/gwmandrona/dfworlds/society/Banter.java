package io.github.gwmandrona.dfworlds.society;

import java.util.List;

/** What townspeople say to each other. */
public final class Banter {
	private static final List<String> QUARREL = List.of("You have some nerve to show your face here.", "I have nothing to say to you. Except this: you owe me.",
		"Still telling lies about me?", "Watch where you walk.", "Say that again. Louder, so that everyone hears it.");
	private static final List<String> FAMILY = List.of("Will you be home before dark?", "There you are. I was beginning to worry.", "Eat something. You look thin.",
		"I kept some supper for you.");
	private static final List<String> FRIENDS = List.of("I was just thinking of you.", "You will never guess what I heard.", "Next round is on me.",
		"Remember that winter? We laughed for weeks.");
	private static final List<String> NEIGHBOURS = List.of("Good day to you.", "They say the weather will turn.", "Busy day?", "I do not think we have ever really talked, you and I.");

	private static final List<String> RULER = List.of("An honor, as always.", "We are in good hands with you.", "If you have a moment, there is a matter of taxes.", "I bow to the crown, as ever.");

	private Banter() {}

	/** To someone who leads the town, unless the two are close. */
	public static String toRuler(int luck) { return pick(RULER, luck); }

	/**
	 * @param bond   what the two think of each other
	 * @param family true if they are family
	 * @param mind   something on the speaker's mind, or null
	 * @param luck   any number. The same one always gives the same line.
	 */
	public static String line(int bond, boolean family, String mind, int luck) {
		if (bond < 0) return pick(QUARREL, luck);
		// Only friends hear what is really going on.
		if (mind != null && (family || bond >= 20) && luck % 2 == 0) return mind;
		return pick(family ? FAMILY : bond >= 20 ? FRIENDS : NEIGHBOURS, luck / 2);
	}

	private static String pick(List<String> lines, int luck) { return lines.get(Math.floorMod(luck, lines.size())); }
}
