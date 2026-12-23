package io.github.gwmandrona.dfworlds.embark;

import java.util.List;

/**
 * A civilization that a new character can come from.
 *
 * @param race creature id in upper case
 * @param enemies names of the civilizations it is at war with
 * @param homes its towns that are still lived in, the best known first. Never empty.
 */
public record People(int civId, String name, String race, List<String> enemies, List<Home> homes) {
	/**
	 * @param x the middle of the town, in blocks
	 * @param about what kind of place it is and what lies around it
	 * @param story a moment of its past, or an empty string
	 */
	public record Home(int siteId, String name, String type, int people, int x, int z, String about, String story) {
	}

	public boolean isGoblin() {
		return race.equals("GOBLIN");
	}
}
