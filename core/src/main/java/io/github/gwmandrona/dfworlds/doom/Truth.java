package io.github.gwmandrona.dfworlds.doom;

/** What someone can find out about a {@link Doom}. Each of these opens another way to face it. */
public enum Truth {
	NAME("Who it is"),
	CAUSE("Why it came"),
	SEAT("Where it waits"),
	BANE("What hurts it");

	private final String title;

	Truth(String title) { this.title = title; }

	public String title() { return title; }
}
