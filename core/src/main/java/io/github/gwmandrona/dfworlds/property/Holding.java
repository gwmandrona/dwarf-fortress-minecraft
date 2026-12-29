package io.github.gwmandrona.dfworlds.property;

/**
 * Land or a house that a player bought in a town. Its middle and everything else about it stay the same, however the town
 * changes.
 *
 * @param site   the town it belongs to
 * @param reachX blocks from its middle to its edge, from west to east
 * @param reachZ the same from north to south
 * @param bottom the lowest layer that belongs to it
 * @param top    the highest one
 * @param house  tells the building apart from others in the town, or -1 if the town built nothing there
 * @param paid   in copper, the house that was built on it included. It never sells for more.
 * @param civ    the people who last recognized it
 * @param year   when it was bought
 */
public record Holding(int id, int site, Kind kind, int x, int z, int reachX, int reachZ, int bottom, int top, int house, int paid, int civ, State state, int year) {
	/** Saves know them by name, so never rename one. */
	public enum Kind {
		PLOT("Plot of land", 6), ESTATE("Large plot of land", 14), HOUSE("House", 6),
		/** Carved out of the rock, with others wall to wall. */
		ROOM("Home in the rock", 0);

		private final String title;
		private final int reach;

		Kind(String title, int reach) {
			this.title = title;
			this.reach = reach;
		}

		public String title() { return title; }

		/** Blocks from the middle to the edge, or for a house, at least so many. */
		public int reach() { return reach; }

		public boolean isLand() { return this == PLOT || this == ESTATE; }
	}

	public enum State {
		HELD,
		/** Whoever conquered the town does not care what others signed. */
		TAKEN,
		/** Nobody lives in the town any more. */
		ALONE
	}

	public boolean contains(int atX, int atZ) { return Math.abs(atX - x) <= reachX && Math.abs(atZ - z) <= reachZ; }

	public boolean contains(int atX, int atY, int atZ) { return contains(atX, atZ) && atY >= bottom && atY <= top; }

	/** True if this would touch land with its middle there. */
	public boolean touches(int otherX, int otherZ, int otherReachX, int otherReachZ) {
		return Math.abs(otherX - x) <= reachX + otherReachX && Math.abs(otherZ - z) <= reachZ + otherReachZ;
	}

	public Holding with(State next) { return new Holding(id, site, kind, x, z, reachX, reachZ, bottom, top, house, paid, civ, next, year); }

	public Holding recognizedBy(int people) { return new Holding(id, site, kind, x, z, reachX, reachZ, bottom, top, house, paid, people, State.HELD, year); }

	/** The same land once the town has built a house on it. */
	public Holding built(int building) { return new Holding(id, site, kind, x, z, reachX, reachZ, bottom, top, building, paid, civ, state, year); }

	public Holding costing(int more) { return new Holding(id, site, kind, x, z, reachX, reachZ, bottom, top, house, paid + more, civ, state, year); }
}
