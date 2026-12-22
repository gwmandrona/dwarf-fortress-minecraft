package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import java.util.List;

/**
 * Everything the journal screens show about one player, worked out on the server. It holds only what the player has
 * found or been told, so the client never learns about a place before the player does.
 *
 * @param place where the player is, or an empty string in the wilds
 */
public record AdventurerView(String name, int year, String place, SkillSheet skills, List<Civilization> civilizations,
		List<Promise> promises, List<Place> places) {
	/** @param people such as "dwarves" */
	public record Civilization(String name, String people, int score) {
		public Reputation.Rank rank() {
			return new Reputation(java.util.Map.of(0, score)).rank(0);
		}
	}

	public enum State { OPEN, RETURN, KEPT }

	/** @param placeId where to go next, or -1 if nobody knows */
	public record Promise(String title, String giver, String giverPlace, String plea, State state, int placeId, String direction) {
	}

	/**
	 * @param type  such as "town"
	 * @param fate  one sentence on how it fares
	 * @param x     block position of its centre
	 * @param known what the player has learned about it, oldest first
	 */
	public record Place(int id, String name, String type, String fate, boolean ruined, boolean visited, int x, int z,
			String direction, List<String> known) {
	}

	public Place place(int id) {
		return places.stream().filter(p -> p.id() == id).findFirst().orElse(null);
	}
}
