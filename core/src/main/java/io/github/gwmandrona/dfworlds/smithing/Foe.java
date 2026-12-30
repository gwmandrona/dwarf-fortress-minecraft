package io.github.gwmandrona.dfworlds.smithing;

/** Kinds of enemies that weapons and armor tell apart. Saved by name, so never rename one. */
public enum Foe {
	DEAD("of the dead", Trait.HALLOWED, "Grave", "Tomb", "Hush"),
	BEAST("beasts", Trait.BEASTBANE, "Fang", "Hide", "Wyrm"),
	ARMED("who bore arms", Trait.WARLIKE, "War", "Oath", "Feud"),
	OTHER("others", null, "Blood", "Doom", "Raven");

	private final String words;
	private final Trait bane;
	private final String[] names;

	Foe(String words, Trait bane, String... names) {
		this.words = words;
		this.bane = bane;
		this.names = names;
	}

	/** Goes after a number. */
	String words() {
		return words;
	}

	/** What a thing gets that met many of them, or null. */
	public Trait bane() {
		return bane;
	}

	/** Beginnings of names for such a thing. */
	String[] names() {
		return names;
	}
}
