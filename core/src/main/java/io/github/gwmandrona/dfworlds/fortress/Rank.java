package io.github.gwmandrona.dfworlds.fortress;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Settlement;

/** Who thinks a fortress is good enough for them, once it has grown. */
public enum Rank {
	NONE("", "", 0, 2, 1),
	BARON("baron", "baroness", Settlement.VILLAGE.people(), 4, 0.75),
	COUNT("count", "countess", Settlement.TOWN.people(), 6, 0.5);

	/** Weeks in a row without what they asked for, after which a noble leaves. */
	public static final int PATIENCE = 3;

	private final String he, she;
	private final int people;
	private final int deals;
	private final double waiting;

	Rank(String he, String she, int people, int deals, double waiting) {
		this.he = he;
		this.she = she;
		this.people = people;
		this.deals = deals;
		this.waiting = waiting;
	}

	public String title(int sex) { return sex == HistoricalFigure.FEMALE ? she : he; }

	/** Trade deals that a fortress can have while such a noble speaks for it. */
	public int deals() { return deals; }

	/** The share of the usual time that passes between two caravans. Their name draws traders. */
	public double waiting() { return waiting; }

	/** The highest that would live in a place with so many people. */
	public static Rank of(int people) { return people >= COUNT.people ? COUNT : people >= BARON.people ? BARON : NONE; }
}
