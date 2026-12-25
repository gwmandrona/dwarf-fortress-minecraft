package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Regard;
import java.util.List;

/**
 * Everything the journal screens show about one player, worked out on the server. It holds only what the player has
 * found or been told, so the client never learns about a place before the player does.
 *
 * @param origin such as "human of Goldenwood", or an empty string for an outsider
 * @param place  where the player is, or an empty string in the wilds
 * @param inquiry the trail of a villain that the player follows, or null
 */
public record AdventurerView(String name, String origin, int year, String place, SkillSheet skills, List<Civilization> civilizations,
		List<Promise> promises, List<Place> places, List<Companion> party, List<MapMarker> markers, Borders borders,
		List<Person> people, Inquiry inquiry) {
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

	/**
	 * Someone the player has dealt with.
	 *
	 * @param entityId   the body in the game if the player is near it, or -1
	 * @param people     such as "dwarf of Ashenlantern"
	 * @param direction  the way to their home, or an empty string
	 * @param mood       such as "happy", or an empty string if they are not near
	 * @param friendship from -100 to 100
	 * @param met        such as "Talked today"
	 * @param likes      what they like to be given, or an empty string until the player hears of it
	 * @param ties       who is close to them, empty until the player hears of it
	 * @param memories   what they remember the player for, newest first
	 * @param age        such as "weaver, 43"
	 * @param family     their family tree, empty until the player hears of it
	 */
	public record Person(int figureId, int entityId, String name, String people, String direction, boolean alive, String mood, int friendship,
			String met, String likes, List<String> ties, List<String> memories, String age, List<Lineage.Relative> family) {
		public Regard.Rank rank() {
			return Regard.Rank.of(friendship);
		}
	}

	/**
	 * What the player knows about a villain's plot.
	 *
	 * @param title     such as "the kidnapping of Urist"
	 * @param links     those who were found out, the first one first
	 * @param wanted    who to look for now, in one sentence
	 * @param town      where to look for them
	 * @param direction the way there, or an empty string
	 * @param clues     what is known about them
	 * @param asked     how many people there were asked already
	 * @param people    how many could be asked
	 * @param motive    what it is all about, or an empty string as long as nobody has told
	 */
	public record Inquiry(String title, List<String> links, String wanted, String town, String direction, List<String> clues, int asked, int people, String motive) {
	}

	/** What a player can tell a companion to do. */
	public enum Order { FOLLOW, WAIT, PART }

	/** Whether a companion can be reached. */
	public enum Reach {
		/** Close enough to take orders. */
		NEAR,
		/** Too far away to hear any. */
		FAR,
		/** Nobody knows more than where they were last. */
		LOST
	}

	/**
	 * Someone who travels with the player. Only the name, people and direction are known of a {@link Reach#LOST} one.
	 *
	 * @param figureId  the historical figure
	 * @param entityId  the body in the game, or -1
	 * @param people    such as "dwarf of Ashenlantern"
	 * @param direction where they are, or were last seen, or an empty string if nobody knows
	 * @param wounds    such as "broken left leg", or an empty string
	 */
	public record Companion(int figureId, int entityId, String name, String people, Reach reach, boolean waiting, float health,
			float maxHealth, int armor, String direction, SkillSheet skills, List<Gear> gear, String wounds) {
	}

	/**
	 * @param item the item's id, such as "minecraft:iron_sword"
	 * @param lent true if the player handed it over and gets it back when they part
	 */
	public record Gear(String item, String name, boolean lent) {
	}

	public MapMarker marker(int id) {
		return markers.stream().filter(m -> m.id() == id).findFirst().orElse(null);
	}

	public Place place(int id) {
		return places.stream().filter(p -> p.id() == id).findFirst().orElse(null);
	}
}
