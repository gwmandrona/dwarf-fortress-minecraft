package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.monster.Breed;
import java.util.Locale;

/**
 * What a named monster is like in a fight.
 *
 * @param title what the health bar calls it, such as "dragon"
 */
public record BeastKind(String title, Body body, double scale, double health, double damage) {
	/** The shape it takes. */
	public enum Body { BRUTE, GIANT, SPIDER, WOLF, BEAR }

	/**
	 * Of forgotten beasts, titans and demons this only knows the title, because no two of them are alike: see {@code beast.Forms}.
	 * The same goes for those that have a {@link Breed}.
	 *
	 * @param race creature id from the export, such as DRAGON. Procedural ones carry a number, such as FORGOTTEN_BEAST_12.
	 */
	public static BeastKind of(String race) {
		String id = race.toUpperCase(Locale.ROOT);
		String title = Breed.of(id).map(Breed::title).orElse(id.replaceAll("_\\d+$", "").replace('_', ' ').toLowerCase(Locale.ROOT));
		if (id.startsWith("WERE")) {
			return id.contains("WOLF") ? new BeastKind(title, Body.WOLF, 1.9, 60, 8)
				: id.contains("BEAR") ? new BeastKind(title, Body.BEAR, 1.25, 70, 9)
				: new BeastKind(title, Body.BRUTE, 0.7, 70, 9);
		}
		if (id.contains("SPIDER")) {
			return new BeastKind(title, Body.SPIDER, 1.8, 100, 8);
		}
		if (id.contains("WOLF") || id.contains("DINGO")) {
			return new BeastKind(title, Body.WOLF, 1.9, 60, 8);
		}
		if (id.contains("BEAR")) {
			return new BeastKind(title, Body.BEAR, id.contains("GIANT") ? 1.5 : 1.1, id.contains("GIANT") ? 90 : 50, 9);
		}
		if (id.equals("TROLL") || id.equals("SASQUATCH") || id.equals("YETI")) {
			return new BeastKind(title, Body.GIANT, 1.5, 90, 10);
		}
		if (id.equals("TROGLODYTE")) {
			return new BeastKind(title, Body.GIANT, 0.9, 30, 5);
		}
		return new BeastKind(title, Body.BRUTE, 1.4, 200, 14);
	}
}
