package io.github.gwmandrona.dfworlds.kitchen;

import java.util.List;
import java.util.Random;

/**
 * What the cook of a town needs from somebody else, for a few days.
 *
 * @param boon  a meal that does this, or null if they want a drink
 * @param age   a drink that is at least this old, or null if they want a meal
 * @param count servings
 * @param pay   silver
 */
public record Wanted(String key, Boon boon, Age age, int count, int pay, String reason) {
	private static final List<String> REASONS = List.of("Somebody has to feed the guard, and my own pot is full.", "There is a wedding, and half of the guests came uninvited.", "A caravan leaves tomorrow and wants to eat well once more.",
		"My helper dropped everything on the way up the stairs.", "Somebody important comes to dinner.", "I have cooked the same thing for a month, and people have begun to talk.");

	/** @param period goes up by one whenever there is a new order */
	public static Wanted of(int site, long period) {
		Random dice = new Random(site * 9_973L + period * 37);
		dice.nextInt();
		String key = site + "/" + period, reason = REASONS.get(dice.nextInt(REASONS.size()));
		if (dice.nextInt(3) == 0) {
			Age age = Age.values()[1 + dice.nextInt(3)];
			return new Wanted(key, null, age, 3, 4 + 3 * age.ordinal() + dice.nextInt(2), reason);
		}
		int count = 3 + dice.nextInt(3);
		return new Wanted(key, Boon.values()[dice.nextInt(Boon.values().length)], null, count, 4 + count + dice.nextInt(2), reason);
	}

	public String words() {
		return boon == null ? count + " bottles of " + (age == Age.VINTAGE ? "vintage drink" : "drink that is " + age.title().toLowerCase(java.util.Locale.ROOT) + " or older") + ", from a cask"
			: count + " servings of something hot or fresh that gives " + boon.title();
	}
}
