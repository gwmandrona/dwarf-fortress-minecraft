package io.github.gwmandrona.dfworlds.society;

import java.util.Collection;

/** How someone feels, all in all. From worst to best. */
public enum Mood {
	MISERABLE("miserable", "I am not well at all."),
	UNHAPPY("unhappy", "I have had better days."),
	CONTENT("content", "I cannot complain."),
	HAPPY("happy", "I am doing well."),
	ELATED("elated", "I have never been better.");

	/** What one pressing need takes away. */
	private static final int NEGLECT = 6;

	private final String title;
	private final String words;

	Mood(String title, String words) {
		this.title = title;
		this.words = words;
	}

	public String title() { return title; }

	/** The answer to "How are you?". */
	public String words() { return words; }

	/** @param pressing how many needs have gone unmet for long */
	public static Mood of(Collection<Thought> thoughts, int pressing) {
		int sum = thoughts.stream().mapToInt(Thought::strength).sum() - pressing * NEGLECT;
		return sum <= -40 ? MISERABLE : sum <= -12 ? UNHAPPY : sum < 12 ? CONTENT : sum < 40 ? HAPPY : ELATED;
	}
}
