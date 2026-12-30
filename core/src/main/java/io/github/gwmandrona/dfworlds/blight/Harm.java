package io.github.gwmandrona.dfworlds.blight;

/** What cursed rain or a cursed cloud does to whoever it touches. */
public enum Harm {
	NONE("does no harm, but turns every stomach", 40),
	SICKENS("makes you sick and hungry", 40),
	BLISTERS("raises blisters on bare skin", 40),
	NUMBS("numbs hands and feet", 40),
	WEAKENS("takes the strength out of your arms", 40),
	BLINDS("clouds your eyes", 40),
	/** This one can kill. */
	HUSKS("makes a mindless husk of whatever breathes it", 20);

	private final String words;
	private final int seconds;

	Harm(String words, int seconds) {
		this.words = words;
		this.seconds = seconds;
	}

	/** Follows the name of the rain or the cloud. */
	public String words() { return words; }
	/** Seconds until someone without any protection has all of it on them. */
	public int seconds() { return seconds; }
}
