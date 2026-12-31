package io.github.gwmandrona.dfworlds.hunt;

/** What there is to know about a kind of beast. Saved by name, so never rename one. */
public enum Fact {
	/** Seeing one is enough. */
	LOOKS("What it is"),
	/** Where it lives, what it eats, and a sign of its weak moment. */
	HABITS("Habits"),
	HIDE("Hide"),
	OPENING("Weak moment"),
	/** The brew that does the most to it. */
	FRAILTY("Brew"),
	/** The metal that it cannot bear, if there is one. */
	BANE("Metal"),
	PARTS("Parts");

	private final String title;

	Fact(String title) { this.title = title; }

	public String title() { return title; }
}
