package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;

/** Where people walk in a settlement. Trees may still grow in the yards between. Coordinates are from the centre of the site. */
public final class Streets {
	/** Half the width of a path to a door. */
	private static final int PATH = 1;
	/** Half the width of a street, which runs between two rows of plots. */
	private static final int STREET = 2;
	/** Half the width of the open square in the middle. */
	private static final int SQUARE = 6;
	private static final int CELL = TownPlan.CELL;

	private Streets() {}

	/** No street lies further from the centre than this. */
	public static int reach(TownPlan plan) { return plan.radius() + CELL; }

	/**
	 * @param wooded true if this people lives among trees and only keeps the way to its doors open
	 * @param margin also counts places this near to a street, for things wider than one block
	 */
	public static boolean covers(TownPlan plan, boolean wooded, int x, int z, int margin) {
		int ring = Math.max(Math.abs(x), Math.abs(z));
		// Nobody keeps the land around a lair.
		if (plan.plots().stream().anyMatch(p -> p.use() == Use.DEN)) return false;
		if (plan.plots().stream().anyMatch(p -> p.use() == Use.FIRE)) return ring <= plan.radius() + margin;
		if (!wooded && !plan.underground()) {
			int offX = Math.abs(Math.floorMod(x, CELL) - CELL / 2), offZ = Math.abs(Math.floorMod(z, CELL) - CELL / 2);
			if (ring <= SQUARE + margin || ring <= plan.radius() + STREET + 2 + margin && Math.min(offX, offZ) <= STREET + margin) return true;
		}
		for (Plot plot : plan.plots()) {
			// Rooms in the rock have no way on the surface.
			if (plan.underground() && plot.use() != Use.GATE) continue;
			// Every door is in the middle of a south wall.
			int out = z - plot.z() - plot.depth() / 2;
			if (Math.abs(x - plot.x()) <= PATH + margin && out > -margin && out <= CELL / 2 + STREET - plot.depth() / 2 + margin) return true;
		}
		return false;
	}
}
