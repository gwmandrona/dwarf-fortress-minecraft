package io.github.gwmandrona.dfworlds.faith;

import java.util.Random;

/** What a faith asks of those who follow it. It decides how the faith spreads, and what it does to others. */
public enum Tenet {
	SWORD("the sword", "Fight for the god, and take back what is holy.", 1, 2, 1.6),
	BREAD("shared bread", "Feed whoever is hungry, whatever they believe.", 1, 0.3, 0.25),
	ROAD("the open road", "Carry the word to those who have not heard it.", 1.35, 0.7, 0.5),
	HEARTH("the old hearth", "Keep what your parents kept, and trust no new words.", 0.8, 0.8, 1),
	VEIL("the veil", "Speak of it to nobody who has not sworn.", 0.9, 1, 1.3);

	private final String word;
	private final String law;
	private final double spread;
	private final double war;
	private final double intolerance;

	Tenet(String word, String law, double spread, double war, double intolerance) {
		this.word = word;
		this.law = law;
		this.spread = spread;
		this.war = war;
		this.intolerance = intolerance;
	}

	/** To go after "the way of". */
	public String word() { return word; }
	/** What the faithful must do, as they would say it. */
	public String law() { return law; }
	/** How well its prophets are heard, 1 being usual. */
	public double spread() { return spread; }
	/** How readily rulers who follow it begin a holy war, and how readily they drive others out. */
	public double war() { return war; }
	public double intolerance() { return intolerance; }

	/** What such a god usually asks. */
	public static Tenet of(Domain domain) {
		return switch (domain) {
			case WAR, FIRE -> SWORD;
			case NATURE, MERCY -> BREAD;
			case SKY, SEA, FORTUNE -> ROAD;
			case EARTH -> HEARTH;
			case DARKNESS -> VEIL;
		};
	}

	/** What a prophet makes of it, who does not always hear the usual. Never the veil, which is for those who hide. */
	public static Tenet heard(Domain domain, Random dice) {
		Tenet usual = of(domain);
		return usual != VEIL && dice.nextInt(4) > 0 ? usual : values()[dice.nextInt(VEIL.ordinal())];
	}
}
