package io.github.gwmandrona.dfworlds.kitchen;

import java.util.List;
import java.util.Map;

/**
 * What came out of a pot.
 *
 * @param recipe  the key of its {@link Recipe}, or an empty string for something made up
 * @param boons   what it does, the main one first, with levels
 * @param minutes how long a fresh one works
 * @param filling points of hunger
 * @param fares   what is in it, for people with opinions
 */
public record Dish(String recipe, String title, Style style, Map<Boon, Integer> boons, int minutes, int filling, int color, List<Fare> fares) {
	public Boon main() { return boons.keySet().iterator().next(); }

	/** Seconds that it works. @param skill share that a good cook adds */
	public int seconds(Freshness freshness, double skill) { return (int) Math.round(minutes * 60 * freshness.time() * (1 + skill)); }
}
