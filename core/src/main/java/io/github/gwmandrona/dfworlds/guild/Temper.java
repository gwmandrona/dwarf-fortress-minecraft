package io.github.gwmandrona.dfworlds.guild;

import java.util.List;

/** The character of a guild: how it speaks to strangers, what it pays, and how its council votes. Never change the order. */
public enum Temper {
	OPEN("open-handed", "Come in, come in. Whoever wants to learn is welcome here.", "We hide nothing from friends."),
	JEALOUS("jealous of its secrets", "What do you want? And who sent you?", "What is said here stays here."),
	PROUD("proud", "You stand in a house of masters. Mind your boots.", "Better to do nothing than to do it badly."),
	GREEDY("fond of coin", "Good day. Buying, selling, or wasting my time?", "Every debt is written down."),
	DARING("daring", "Ha, a new face! Can you do anything, or do you only look?", "Whoever risks nothing learns nothing."),
	PATIENT("patient", "Sit down. There is no hurry in this house.", "Slowly is also a way to arrive.");

	private final String title, greeting, saying;

	Temper(String title, String greeting, String saying) {
		this.title = title;
		this.greeting = greeting;
		this.saying = saying;
	}

	public String title() { return title; }
	/** What a stranger hears at the door. */
	public String greeting() { return greeting; }
	public String saying() { return saying; }

	/** Silver more or less for every task. */
	public int pay() { return this == GREEDY ? -1 : this == OPEN ? 1 : 0; }
	/** Honor that one needs for a rank, in percent of the usual. */
	public int demands() { return switch (this) { case OPEN -> 80; case JEALOUS, PROUD -> 120; default -> 100; }; }

	/** How much one of its members likes such a motion. Never 0. */
	public int likes(Motion.Kind kind) {
		return List.of(
			switch (this) { case OPEN -> 2; case GREEDY, DARING -> 5; case PATIENT -> 3; default -> 2; },
			switch (this) { case JEALOUS -> 5; case PROUD -> 4; case DARING -> 4; default -> 1; },
			switch (this) { case OPEN, PATIENT -> 6; case GREEDY -> 4; case PROUD, JEALOUS -> 1; default -> 2; },
			switch (this) { case OPEN -> 6; case PATIENT, PROUD -> 3; default -> 1; },
			switch (this) { case GREEDY -> 1; case PROUD -> 3; default -> 2; }).get(kind.ordinal());
	}
}
