package io.github.gwmandrona.dfworlds.legend;

import java.util.List;

/**
 * An adventurer whose time is over, as history should write them down.
 *
 * @param home    where they live from now on, or where they came from if they died, or -1
 * @param cause   how they died, in the words that Dwarf Fortress uses, or an empty string if they retired
 * @param site    where they died, or -1
 * @param slayer  the figure who killed them, or -1
 * @param friends figures who liked them, and {@code foes} those who did not
 */
public record Farewell(String name, String race, int home, String cause, int site, int slayer, List<Integer> friends, List<Integer> foes) {
	/** What history says they did for a living. */
	public static final String JOB = "adventurer";

	public static Farewell retired(String name, String race, int home, List<Integer> friends, List<Integer> foes) {
		return new Farewell(name, race, home, "", -1, -1, friends, foes);
	}

	public boolean died() { return !cause.isEmpty(); }
}
