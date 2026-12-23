package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.travel.Danger;
import java.util.List;

/**
 * What a journey would be like, worked out on the server.
 *
 * @param problem why the player cannot go, or an empty string. If there is one, the rest can be empty.
 * @param hours   how long it takes, in words
 * @param arrival such as "in the evening"
 * @param dangers what may wait on the way, such as "bandits"
 * @param company who comes along, in words, or an empty string
 * @param behind  companions who stay where they are, or an empty string
 * @param path    the way on the map, from the player to the destination
 */
public record TravelView(Goal goal, String name, String problem, int blocks, String hours, String arrival, Danger.Level danger,
		List<String> dangers, String company, String behind, List<Point> path) {
	/** A place or one of the player's own markers, by its id. */
	public record Goal(boolean marker, int id) {
	}

	/** A block position. */
	public record Point(int x, int z) {
	}

	public static TravelView impossible(Goal goal, String name, String problem) {
		return new TravelView(goal, name, problem, 0, "", "", Danger.Level.SAFE, List.of(), "", "", List.of());
	}
}
