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
	 * @param wooded true if this people lives among trees and only keeps the way to its doors open, unless its streets wind
	 * @param margin also counts places this near to a street, for things wider than one block
	 */
	public static boolean covers(TownPlan plan, boolean wooded, int x, int z, int margin) {
		int ring = Math.max(Math.abs(x), Math.abs(z));
		// Nobody keeps the land around a lair.
		if (plan.plots().stream().anyMatch(p -> p.use() == Use.DEN)) return false;
		if (plan.plots().stream().anyMatch(p -> p.use() == Use.FIRE)) return ring <= plan.radius() + margin;
		if (!plan.underground() && plan.ways() != null && plan.ways().covers(plan, x, z, margin)) return true;
		if (!wooded && !plan.underground() && plan.ways() == null) {
			int offX = Math.abs(Math.floorMod(x, CELL) - CELL / 2), offZ = Math.abs(Math.floorMod(z, CELL) - CELL / 2);
			boolean large = plan.look() != null && plan.plots().stream().anyMatch(p -> (p.reachX() > CELL / 2 || p.reachZ() > CELL / 2)
				&& Math.abs(x - p.x()) <= p.reachX() + 1 - margin && Math.abs(z - p.z()) <= p.reachZ() + 1 - margin);
			if (ring <= SQUARE + margin || !large && ring <= plan.radius() + STREET + 2 + margin && Math.min(offX, offZ) <= STREET + margin) return true;
		}
		for (Plot plot : plan.plots()) {
			// Rooms in the rock have no way on the surface.
			if (plan.underground() && plot.use() != Use.GATE) continue;
			if (plan.ways() != null && !plan.underground()) {
				if (plan.ways().covers(plot, x, z, PATH, margin)) return true;
				continue;
			}
			// Every door is in the middle of a wall.
			int half = plot.depth() / 2, out = plot.ownZ(x - plot.x(), z - plot.z()) - half;
			int far = CELL / 2 + STREET - (half < CELL / 2 ? half : half - CELL / 2);
			if (Math.abs(plot.ownX(x - plot.x(), z - plot.z())) <= PATH + margin && out > -margin && out <= far + margin) return true;
		}
		return false;
	}
}
