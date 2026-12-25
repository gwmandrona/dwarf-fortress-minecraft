package io.github.gwmandrona.dfworlds.legend;

import java.util.List;

/**
 * What the journal's legend page shows.
 *
 * @param name     what the player's character is called
 * @param byname   what people add to it, or an empty string
 * @param standing how far word of them has spread
 * @param deeds    what they are remembered for, the latest first
 * @param statues  the towns that put one up
 * @param before   the characters this player had before, the latest first
 * @param problem  why they cannot retire now, or an empty string
 */
public record LegendView(String name, String byname, String standing, List<String> deeds, List<String> statues, List<Past> before, String problem) {
	/** @param fate what became of them, in one sentence */
	public record Past(String name, String fate) {
	}
}
