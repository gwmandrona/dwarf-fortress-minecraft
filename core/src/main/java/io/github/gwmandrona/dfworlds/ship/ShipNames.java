package io.github.gwmandrona.dfworlds.ship;

import java.util.Random;

/** Names for ships. */
public final class ShipNames {
	private static final String[] FIRST = {"Gray", "Merry", "Patient", "Golden", "Bold", "Quiet", "Salty", "Lucky", "Northern", "Silver", "Stubborn", "Swift", "Gentle", "Proud", "Red", "Wandering"};
	private static final String[] SECOND = {"Gull", "Widow", "Heron", "Anchor", "Tide", "Porpoise", "Lantern", "Herring", "Maiden", "Barrel", "Star", "Otter", "Promise", "Swan", "Hammer", "Whale"};
	private static final String[] GRIM = {"Drowned", "Black", "Bloody", "Hungry", "Howling", "Crooked", "Last", "Bitter", "Rotten", "Pale"};
	private static final String[] GRIMMER = {"Shark", "Noose", "Crow", "Skull", "Gallows", "Cutlass", "Laugh", "Kraken", "Regret", "Jackal"};

	private static final String[] CAPTAINS = {"Saltbeard", "One-Eye", "Red Hand", "Bilge", "Half-Ear", "Blacktooth", "Barnacle", "Grin", "Storm", "Hook", "Rust", "Silence"};

	private ShipNames() {}

	/** What pirates call the one who leads them. */
	public static String captain(long seed) { return "Captain " + CAPTAINS[new Random(seed * 0x9E3779B97F4A7C15L ^ 0xCAFE).nextInt(CAPTAINS.length)]; }

	public static String of(long seed, boolean pirate) {
		// Neighboring seeds begin nearly the same.
		Random dice = new Random(seed * 0x9E3779B97F4A7C15L ^ 0x5EAF00D);
		String[] first = pirate ? GRIM : FIRST, second = pirate ? GRIMMER : SECOND;
		return "The " + first[dice.nextInt(first.length)] + " " + second[dice.nextInt(second.length)];
	}
}
