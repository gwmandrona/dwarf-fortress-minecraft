package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * One battle, as the export or the history after it tells of it.
 *
 * @param id            the event that tells of it, or if there is none, the first death
 * @param site          the town that was attacked, or -1 if it was fought in the open
 * @param tile          where on the world map
 * @param origin        the settlement most attackers came from, or -1
 * @param attacker      their people, or -1, as is defender
 * @param won           true if the attackers did
 * @param attackersLost how many of them died, with those who have no name
 * @param x             where it was fought in blocks, if a player saw it, as is z. Otherwise {@link #NOWHERE}.
 */
public record Battle(int id, String name, int year, int site, Coord tile, int origin, int attacker, int defender, boolean won, int attackersLost, int defendersLost,
		Set<Integer> attackers, Set<Integer> defenders, List<Fallen> fallen, List<Outrage> outrages, List<Duel> duels, int x, int z) {
	public static final int NOWHERE = Integer.MIN_VALUE;

	/**
	 * Someone with a name who died in it, or at the hands of a beast.
	 *
	 * @param event    the event that tells of their death
	 * @param attacker the side they fought on
	 * @param slayer   whoever killed them, or -1
	 */
	public record Fallen(int figure, int event, boolean attacker, int slayer) {}

	/** What the victors did to the dead of the other side. */
	public record Outrage(Kind kind, List<Integer> bodies) {
		public enum Kind { IMPALED, HUNG, PILED, MUTILATED }
	}

	/** Two who met alone. */
	public record Duel(int one, int other) {}

	/** Everyone who died, with a name or without. */
	public int dead() { return attackersLost + defendersLost; }

	public int victor() { return won ? attacker : defender; }

	public int loser() { return won ? defender : attacker; }

	/** Such as "the Clash of Blazing". */
	public String title() { return name.isBlank() ? "a battle that nobody named" : "the " + Names.title(name).replaceFirst("^The ", ""); }

	public Optional<Outrage> outrageOn(int figure) { return outrages.stream().filter(o -> o.bodies().contains(figure)).findFirst(); }

	public boolean foughtIn(int figure) { return attackers.contains(figure) || defenders.contains(figure); }
}
