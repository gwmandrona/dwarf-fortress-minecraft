package io.github.gwmandrona.dfworlds.creature;

import java.util.Locale;
import java.util.Set;

/**
 * What a named monster is like in a fight.
 *
 * @param title what the health bar calls it, such as "dragon"
 */
public record BeastKind(String title, Body body, double scale, double health, double damage, Set<Power> powers) {
	/** The shape it takes. */
	public enum Body { BRUTE, GIANT, SPIDER, STATUE, WOLF, BEAR }

	public enum Power {
		FIRE_BREATH, POISON_BREATH,
		/** Fire and lava do nothing to it. */
		FIREPROOF,
		/** Arrows glance off. */
		ARROWPROOF,
		/** Bites everyone around it at once. */
		MANY_HEADS
	}

	/**
	 * @param race     creature id from the export, such as DRAGON. Procedural ones carry a number, such as FORGOTTEN_BEAST_12.
	 * @param figureId decides the powers of forgotten beasts and titans, which differ from one to the next
	 */
	public static BeastKind of(String race, int figureId) {
		String id = race.toUpperCase(Locale.ROOT);
		if (id.equals("DRAGON")) {
			return new BeastKind("dragon", Body.BRUTE, 1.6, 250, 14, Set.of(Power.FIRE_BREATH, Power.FIREPROOF));
		}
		if (id.equals("HYDRA")) {
			return new BeastKind("hydra", Body.BRUTE, 1.5, 220, 12, Set.of(Power.MANY_HEADS));
		}
		if (id.equals("COLOSSUS_BRONZE")) {
			return new BeastKind("bronze colossus", Body.STATUE, 2, 300, 18, Set.of(Power.FIREPROOF, Power.ARROWPROOF));
		}
		if (id.equals("GIANT") || id.equals("CYCLOPS") || id.equals("ETTIN")) {
			return new BeastKind(id.toLowerCase(Locale.ROOT), Body.GIANT, 2.2, 160, 12, Set.of());
		}
		if (id.startsWith("DEMON")) {
			return new BeastKind("demon", Body.BRUTE, 1.4, 220, 14, Set.of(Power.FIRE_BREATH, Power.FIREPROOF));
		}
		if (id.startsWith("FORGOTTEN_BEAST") || id.startsWith("TITAN")) {
			return new BeastKind(id.startsWith("TITAN") ? "titan" : "forgotten beast", Body.BRUTE, 1.6, 250, 14,
				switch (Math.floorMod(figureId, 3)) {
					case 0 -> Set.of(Power.FIRE_BREATH, Power.FIREPROOF);
					case 1 -> Set.of(Power.POISON_BREATH);
					default -> Set.of(Power.ARROWPROOF);
				});
		}
		String title = id.replaceAll("_\\d+$", "").replace('_', ' ').toLowerCase(Locale.ROOT);
		if (id.startsWith("WERE")) {
			return id.contains("WOLF") ? new BeastKind(title, Body.WOLF, 1.9, 60, 8, Set.of())
				: id.contains("BEAR") ? new BeastKind(title, Body.BEAR, 1.25, 70, 9, Set.of())
				: new BeastKind(title, Body.BRUTE, 0.7, 70, 9, Set.of());
		}
		if (id.contains("SPIDER")) {
			return new BeastKind(title, Body.SPIDER, 1.8, 100, 8, Set.of());
		}
		if (id.contains("WOLF") || id.contains("DINGO")) {
			return new BeastKind(title, Body.WOLF, 1.9, 60, 8, Set.of());
		}
		if (id.contains("BEAR")) {
			return new BeastKind(title, Body.BEAR, id.contains("GIANT") ? 1.5 : 1.1, id.contains("GIANT") ? 90 : 50, 9, Set.of());
		}
		if (id.equals("TROLL") || id.equals("SASQUATCH") || id.equals("YETI")) {
			return new BeastKind(title, Body.GIANT, 1.5, 90, 10, Set.of());
		}
		if (id.equals("TROGLODYTE")) {
			return new BeastKind(title, Body.GIANT, 0.9, 30, 5, Set.of());
		}
		return new BeastKind(title, Body.BRUTE, 1.4, 200, 14, Set.of());
	}

	public boolean has(Power power) {
		return powers.contains(power);
	}
}
