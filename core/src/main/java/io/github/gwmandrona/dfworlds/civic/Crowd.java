package io.github.gwmandrona.dfworlds.civic;

/** How a tavern takes a tale told by a player. */
public enum Crowd {
	BORED(0, 0, "A few people look into their mugs. Someone coughs."),
	PLEASED(1, 1, "They listen to the end. Someone buys you a drink's worth."),
	THRILLED(3, 4, "They bang on the tables and shout for more!");

	/** A tale needs something to tell. More deeds help, up to this many. */
	private static final int DEEDS_THAT_COUNT = 5;

	private final int standing;
	private final int emeralds;
	private final String words;

	Crowd(int standing, int emeralds, String words) {
		this.standing = standing;
		this.emeralds = emeralds;
		this.words = words;
	}

	public int standing() {
		return standing;
	}

	public int emeralds() {
		return emeralds;
	}

	public String words() {
		return words;
	}

	/**
	 * @param die       from 1 to 20
	 * @param persuader the player's skill level
	 * @param deeds     how many deeds the player has done
	 * @param stage     a merry teller does better, and a drunk one worse
	 */
	public static Crowd judge(int die, int persuader, int deeds, Tipsiness.Stage stage) {
		int mood = switch (stage) {
			case SOBER -> 0;
			case MERRY -> 2;
			case DRUNK -> -4;
			case FLOORED -> -8;
		};
		int score = die + persuader + 2 * Math.min(deeds, DEEDS_THAT_COUNT) + mood;
		return score >= 22 ? THRILLED : score >= 10 ? PLEASED : BORED;
	}
}
