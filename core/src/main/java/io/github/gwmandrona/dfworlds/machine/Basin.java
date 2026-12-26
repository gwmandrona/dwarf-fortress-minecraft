package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.fortress.Spot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.Function;

/** The room that water or lava can fill, or fills already. */
public final class Basin {
	/** The most blocks of water or lava that a pump deals with. */
	public static final int MOST = 4096;

	/** What is in a place, for one kind of liquid. OPEN also stands for a place where it only flows. */
	public enum Cell { WALL, OPEN, FULL }

	/**
	 * @param cells in the order in which they are filled or emptied
	 * @param tooBig true if there is no end to it. Then there are no cells.
	 */
	public record Extent(List<Spot> cells, boolean tooBig) {
	}

	private Basin() {
	}

	/** What is still empty of the room that begins here, up to the height of this spot, the lowest first. */
	public static Extent toFill(Spot from, Function<Spot, Cell> look) {
		List<Spot> found = new ArrayList<>();
		boolean ends = explore(from, spot -> spot.y() > from.y() ? Cell.WALL : look.apply(spot), false, (spot, cell) -> {
			if (cell == Cell.OPEN) found.add(spot);
		});
		if (!ends) return new Extent(List.of(), true);
		found.sort(Comparator.comparingInt(Spot::y));
		return new Extent(found, false);
	}

	/** All full cells that hang together with this one, the highest first. */
	public static Extent toDrain(Spot from, Function<Spot, Cell> look) {
		List<Spot> found = new ArrayList<>();
		boolean ends = explore(from, look, true, (spot, cell) -> found.add(spot));
		if (!ends) return new Extent(List.of(), true);
		found.sort(Comparator.comparingInt((Spot spot) -> -spot.y()));
		return new Extent(found, false);
	}

	private interface Visitor {
		void visit(Spot spot, Cell cell);
	}

	/** False if there is more than anyone could fill. */
	private static boolean explore(Spot from, Function<Spot, Cell> look, boolean onlyFull, Visitor visitor) {
		Set<Spot> seen = new HashSet<>();
		Queue<Spot> open = new ArrayDeque<>();
		seen.add(from);
		open.add(from);
		int count = 0;
		while (!open.isEmpty()) {
			Spot spot = open.remove();
			Cell cell = look.apply(spot);
			if (cell == Cell.WALL || onlyFull && cell != Cell.FULL) continue;
			if (++count > MOST) return false;
			visitor.visit(spot, cell);
			for (Spot next : List.of(new Spot(spot.x(), spot.y() - 1, spot.z()), new Spot(spot.x() + 1, spot.y(), spot.z()), new Spot(spot.x() - 1, spot.y(), spot.z()),
					new Spot(spot.x(), spot.y(), spot.z() + 1), new Spot(spot.x(), spot.y(), spot.z() - 1), new Spot(spot.x(), spot.y() + 1, spot.z()))) {
				if (seen.add(next)) open.add(next);
			}
		}
		return true;
	}

	/** How many at the start of the list lie at the same height. */
	public static int layer(List<Spot> cells) {
		int count = 0;
		while (count < cells.size() && cells.get(count).y() == cells.getFirst().y()) count++;
		return count;
	}
}
