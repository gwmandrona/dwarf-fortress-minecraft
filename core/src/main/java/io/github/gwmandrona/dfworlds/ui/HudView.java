package io.github.gwmandrona.dfworlds.ui;

import java.util.Comparator;
import java.util.List;

/**
 * What the screen says about the player's character during play, as far as only the server knows it.
 *
 * @param conditions the most urgent first
 * @param goals      everything the player promised, in the order in which it was promised
 * @param followers  animals and raised dead that follow the player, or an empty string
 */
public record HudView(Place place, List<Condition> conditions, List<Goal> goals, List<Mate> party, String followers) {
	public static final HudView NOTHING = new HudView(new Place("", "", "", Mood.PLAIN, ""), List.of(), List.of(), List.of(), "");

	/** How something bears on the player, which decides its color. */
	public enum Mood { GOOD, PLAIN, NOTABLE, BAD }

	/**
	 * Where the player is.
	 *
	 * @param name     a town, or the region around them, or an empty string where neither has a name
	 * @param about    such as "Town of The Bronze League"
	 * @param standing what its people think of the player, such as "Honored here", or what is wrong with the land
	 * @param season   such as "Autumn 252"
	 */
	public record Place(String name, String about, String standing, Mood mood, String season) {
	}

	/** Something that is going on with the player, such as a curse. */
	public record Condition(String title, String detail, Mood mood) {
	}

	/**
	 * @param done  true if all that is left is to go back to whoever asked
	 * @param known false if nobody knows the way, and then x and z mean nothing
	 */
	public record Goal(String title, boolean done, boolean known, int x, int z) {
		double distance(double fromX, double fromZ) {
			return known ? Math.hypot(x + 0.5 - fromX, z + 0.5 - fromZ) : Double.MAX_VALUE;
		}
	}

	/** A companion. {@code entityId} is -1 and {@code health} is 0 while they are not loaded. */
	public record Mate(int entityId, String name, float health, float maxHealth, boolean waiting, boolean hurt) {
		public boolean isAway() {
			return entityId < 0;
		}
	}

	/** What is done first, because it only has to be told, and then whatever is nearest. */
	public List<Goal> goalsFrom(double x, double z) {
		return goals.stream().sorted(Comparator.comparing((Goal goal) -> !goal.done()).thenComparingDouble(goal -> goal.distance(x, z))).toList();
	}
}
