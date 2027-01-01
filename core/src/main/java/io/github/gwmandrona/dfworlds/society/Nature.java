package io.github.gwmandrona.dfworlds.society;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The character someone was born with. It is the same each time it is asked for, so nothing has to be saved, and people in
 * old saves have one too. Each part goes from 0 to 100, and 50 is like most others.
 *
 * @param bold     stands their ground, or runs early
 * @param warm     talks to strangers, or would rather not
 * @param cheerful laughs easily, or is a serious one
 * @param lively   walks fast and rarely sits still, or takes their time
 * @param curious  wants to see and hear everything, or minds their own business
 */
public record Nature(int bold, int warm, int cheerful, int lively, int curious) {
	/** From here on, a trait shows. */
	private static final int MUCH = 68, LITTLE = 32;
	private static final float SLOWEST = 0.4F, FASTEST = 0.58F;

	private record Trait(int value, String high, String low) {
		int strength() { return Math.abs(value - 50); }

		String word() { return value >= 50 ? high : low; }
	}

	/**
	 * @param id    of the figure, or any number that stays the same for somebody without a name
	 * @param race  creature id, such as DWARF
	 * @param trade what they do for a living, such as weaponsmith, or an empty string
	 */
	public static Nature of(int id, String race, String trade) {
		int bold = roll(id, 1), warm = roll(id, 2), cheerful = roll(id, 3), lively = roll(id, 4), curious = roll(id, 5);
		switch (race.toUpperCase(Locale.ROOT)) {
			case "DWARF" -> { bold += 10; warm -= 5; lively -= 5; }
			case "ELF" -> { warm += 5; lively += 10; curious += 5; bold -= 5; }
			case "HUMAN" -> { curious += 8; warm += 5; }
			case "GOBLIN" -> { bold += 15; warm -= 25; cheerful -= 10; }
			case "KOBOLD" -> { bold -= 20; lively += 20; curious += 15; }
			default -> { }
		}
		switch (trade) {
			case "weaponsmith", "armorer", "toolsmith", "butcher", "mason" -> bold += 12;
			case "librarian", "cartographer" -> { curious += 15; bold -= 8; }
			case "cleric" -> warm += 12;
			default -> { }
		}
		return new Nature(clamp(bold), clamp(warm), clamp(cheerful), clamp(lively), clamp(curious));
	}

	/** Most people are near the middle, and a few are far from it. */
	private static int roll(int id, int part) {
		long mixed = id * 0x9E3779B97F4A7C15L + part * 0xC2B2AE3D27D4EB4FL;
		mixed = (mixed ^ mixed >>> 30) * 0xBF58476D1CE4E5B9L;
		mixed = (mixed ^ mixed >>> 27) * 0x94D049BB133111EBL;
		mixed ^= mixed >>> 31;
		return (int) (Math.floorMod(mixed, 101) + Math.floorMod(mixed >>> 20, 101)) / 2;
	}

	private static int clamp(int value) { return Math.clamp(value, 0, 100); }

	public boolean isBrave() { return bold >= MUCH; }

	public boolean isGruff() { return warm <= LITTLE; }

	/** How fast they walk, as Minecraft counts the speed of villagers. */
	public float pace(boolean child, boolean old) {
		float pace = SLOWEST + (FASTEST - SLOWEST) * lively / 100;
		return child ? pace + 0.08F : old ? pace * 0.8F : pace;
	}

	/** What others notice about them first. One or two words, the clearest one first. */
	public List<String> traits() {
		List<Trait> all = new ArrayList<>(List.of(new Trait(bold, "brave", "timid"), new Trait(warm, "friendly", "gruff"), new Trait(cheerful, "cheerful", "solemn"),
			new Trait(lively, "restless", "easygoing"), new Trait(curious, "curious", "quiet")));
		all.sort(Comparator.comparingInt(Trait::strength).reversed());
		List<String> words = new ArrayList<>();
		for (Trait trait : all) {
			if (words.isEmpty() || words.size() < 2 && (trait.value() >= MUCH || trait.value() <= LITTLE)) words.add(trait.word());
		}
		return List.copyOf(words);
	}

	/** Such as "gruff and brave". */
	public String describe() { return String.join(" and ", traits()); }

	/** What they say when somebody asks what they are like. */
	public String words() {
		return switch (traits().getFirst()) {
			case "brave" -> "I do not run from much. Somebody has to stand in front.";
			case "timid" -> "I like a door with a good bolt. Others can be heroes.";
			case "friendly" -> "I never met a stranger I could not talk to.";
			case "gruff" -> "I say what I think, and mostly I think people talk too much.";
			case "cheerful" -> "Life is short. I would rather laugh about it.";
			case "solemn" -> "I take things seriously. Somebody should.";
			case "restless" -> "I cannot sit still. Ask anyone who shares a house with me.";
			case "easygoing" -> "I take my time. The work is still there tomorrow.";
			case "curious" -> "I want to know everything. Where you have been, for a start.";
			default -> "I keep to myself, and I hear more that way than you would think.";
		};
	}
}
