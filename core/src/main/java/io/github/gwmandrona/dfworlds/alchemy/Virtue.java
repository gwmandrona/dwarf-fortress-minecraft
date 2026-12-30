package io.github.gwmandrona.dfworlds.alchemy;

/**
 * What a brew does. Each has two faces: it helps those who drink it, and harms those it is thrown at. A world knows only
 * {@link Rules#ESSENCES} of these. Saved by name, so never rename one.
 */
public enum Virtue {
	MENDING("Mending", "Wasting", "You heal, and it washes every harmful brew out of you.", "They have less life and hit more weakly."),
	LIFTING("Featherfoot", "Unmooring", "You leap high and fall softly.", "They lose the ground under their feet."),
	STONE("Stoneflesh", "Petrifying", "Hits bounce off you and nothing pushes you back, but you walk slowly.", "They cannot move from the spot."),
	EMBER("Emberblood", "Burning Blood", "Fire cannot hurt you, and whoever hits you starts to burn.", "They burn, and the fire leaps to others close by."),
	BLOOD("Bloodthirst", "Bleeding", "Your hits give you back some of the life they take.", "Every step they take costs them blood."),
	SHADE("Shadewalking", "Blinding", "Enemies only notice you when you are close.", "They lose sight of whomever they fight."),
	FURY("Fury", "Madness", "Each hit makes the next one harder, as long as you keep hitting.", "They attack whoever is next to them, friend or foe."),
	STORM("the Stormhand", "Conducting", "Every third hit throws lightning at others close by.", "Every hit they take leaps on to their friends."),
	SIGHT("Earthsight", "Marking", "You see ores and creatures through the ground.", "Everyone sees them, and their armor is worth less."),
	TIDE("the Tide", "Drowning", "You breathe and work under water, and swim fast.", "They drown on dry land."),
	FROST("Frostwalking", "Freezing", "Water freezes under your feet, and whoever comes close gets slow.", "They get slow, and heavy hits crack them."),
	GRAVE("Second Life", "Doom", "If you would die, you get up again. That uses it up.", "If they die, they burst and take others with them.");

	private final String boon, bane, helps, harms;

	Virtue(String boon, String bane, String helps, String harms) {
		this.boon = boon;
		this.bane = bane;
		this.helps = helps;
		this.harms = harms;
	}

	public String name(boolean kind) { return kind ? boon : bane; }

	/** What it does, in a sentence. */
	public String effect(boolean kind) { return kind ? helps : harms; }
}
