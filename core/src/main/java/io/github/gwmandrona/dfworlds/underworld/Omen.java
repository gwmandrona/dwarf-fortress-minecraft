package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.terrain.Spire;

/** What a player notices on the way down a spire. Nobody opens the underworld without having had {@link #LAST}. */
public enum Omen {
	FIRST(Integer.MAX_VALUE, "This is the deep metal, in glass as black as night. Dwarves have a saying: take what the spire gives you, and never follow it to its root."),
	WARMTH(-180, "The rock is warm, and it hums under your hands."),
	SCRATCHING(-192, "Something scratches on the other side of the rock. It has heard you."),
	LAST(-201, "The rock below rings hollow. Dig on, and you open the underworld. Turn back now, or be ready for what lives there.");

	private final int from;
	private final String words;

	Omen(int from, String words) {
		this.from = from;
		this.words = words;
	}

	public String words() {
		return words;
	}

	/** What goes with digging at this height in a spire. */
	public static Omen at(int y) {
		Omen found = FIRST;
		for (Omen omen : values()) {
			if (y <= omen.from) {
				found = omen;
			}
		}
		return found;
	}

	/** True if a block taken out of the middle of a spire at this height opens the way down. */
	public static boolean opens(int y) {
		return y <= Spire.ROOT;
	}
}
