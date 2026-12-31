package io.github.gwmandrona.dfworlds.rune;

/** What two powers become that stand side by side and get on with each other. A great word has no direction: it happens where the bearer stands. */
public enum Great {
	WILDFIRE(Sense.FIRE, Sense.WIND, "Wildfire", "a ring of fire runs outward from you"),
	BLIZZARD(Sense.FROST, Sense.WIND, "Blizzard", "a blizzard slows and hurts your foes and drops their arrows"),
	TEMPEST(Sense.STORM, Sense.WIND, "Tempest", "lightning strikes one foe after another"),
	SANCTUARY(Sense.STONE, Sense.LIFE, "Sanctuary", "the ground around you shelters and heals you and your friends"),
	THUNDERSTEP(Sense.STORM, Sense.ROAD, "Thunderstep", "you flash forward and strike whoever stands in your way"),
	NIGHTGATE(Sense.SHADOW, Sense.ROAD, "Nightgate", "you step out of the shadow behind your foe, unseen"),
	WINTER_SLEEP(Sense.FROST, Sense.LIFE, "Winter Sleep", "ice closes around you, and while it holds you heal and cannot be hurt or move"),
	GRAVE(Sense.STONE, Sense.SHADOW, "Grave", "the ground takes hold of your foes and blinds them"),
	EMBERHEART(Sense.FIRE, Sense.LIFE, "Emberheart", "every foe on fire near you gives you some of its life");

	private final Sense one, other;
	private final String title, words;

	Great(Sense one, Sense other, String title, String words) {
		this.one = one;
		this.other = other;
		this.title = title;
		this.words = words;
	}

	public String title() { return title; }

	/** Such as "a ring of fire runs outward from you". */
	public String words() { return words; }

	/** Null if these two make nothing special. */
	public static Great of(Sense a, Sense b) {
		for (Great each : values()) if (each.one == a && each.other == b || each.one == b && each.other == a) return each;
		return null;
	}
}
