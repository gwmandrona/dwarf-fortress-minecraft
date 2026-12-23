package io.github.gwmandrona.dfworlds.living;

/** What becomes of someone whose strange mood came to nothing. Saved by name, so never rename one. */
public enum Madness {
	MELANCHOLY("was struck by melancholy", "(They look through you, and do not answer.)"),
	RAVING("went stark raving mad", "The bars! The bars are singing! Can you not hear them? They are under the floor!"),
	/** Attacks everyone in reach. */
	BERSERK("went berserk", "");

	private final String told;
	private final String words;

	Madness(String told, String words) {
		this.told = told;
		this.words = words;
	}

	public String told() { return told; }
	/** All that can still be got out of them. */
	public String words() { return words; }
}
