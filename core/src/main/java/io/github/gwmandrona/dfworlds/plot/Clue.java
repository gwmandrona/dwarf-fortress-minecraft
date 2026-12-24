package io.github.gwmandrona.dfworlds.plot;

/**
 * Something true about whoever is wanted in a town. Everything but a face can be checked by talking to people: what they do
 * is on the screen when they speak, and they answer when asked about their gods, their tastes and those close to them.
 */
public record Clue(Kind kind, String value) {
	public enum Kind { WORK, GOD, TASTE, TIE, INITIAL, FACE }

	/** In the words of whoever noticed it, who may be the one it is about. */
	public String words(String speaker) {
		return switch (kind) {
			case WORK -> "I saw them only from behind, but I know those clothes and those hands. Whoever it was, they are a " + value + " by trade.";
			case GOD -> "They thought that they were alone, and muttered a prayer to " + value + ". I heard the name quite clearly.";
			case TASTE -> "They sat waiting for somebody, and ate up all the " + value + " they had brought. Someone with a weakness for it, I would say.";
			case TIE -> value.equals(speaker) ? "They were arguing under my window. All I made out was my own name, and that I must never know. It has to be somebody close to me."
				: "They were arguing under my window. All I made out was that " + value + " must never know. It is somebody close to them.";
			case INITIAL -> "They dropped a scrap of a letter. It is torn, but the name below it begins with " + value + ".";
			case FACE -> "I saw their face, as clearly as I see yours. It was " + value + ". Do not tell anyone who told you.";
		};
	}

	/** In short, for the journal. */
	public String note() {
		return switch (kind) {
			case WORK -> "They work as a " + value + ".";
			case GOD -> "They pray to " + value + ".";
			case TASTE -> "They like " + value + ".";
			case TIE -> value + " is close to them.";
			case INITIAL -> "Their name begins with " + value + ".";
			case FACE -> "They were seen. It is " + value + ".";
		};
	}
}
