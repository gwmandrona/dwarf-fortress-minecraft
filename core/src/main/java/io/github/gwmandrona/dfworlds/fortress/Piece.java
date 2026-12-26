package io.github.gwmandrona.dfworlds.fortress;

/**
 * One block of a {@link Plan}.
 *
 * @param stage nothing is begun before all of the stages below it are done
 */
public record Piece(Spot at, Part part, int stage) {
	/** What comes to a spot. */
	public enum Part {
		/** Nothing: what is there by nature is dug away. */
		EMPTY,
		/** Nothing, if a tree stands there now. Everything else stays. */
		TREE,
		/** A block, unless something solid is there already. */
		BLOCK,
		/** The trunk of a tree on end, if there is one in the stores, and otherwise a block. */
		POST,
		/** The same, lying across the room. */
		BEAM,
		/** A pane of glass, if there is one in the stores, and otherwise a block. */
		WINDOW,
		/** A step of a sloping roof. */
		SLOPE,
		/** Half a block, on top of a roof. */
		RIDGE,
		/** A block, also in place of the ground that is there. */
		GROUND,
		/** A stair, also in place of the ground that is there. */
		STEP,
		/** Both halves of a door, of which this is the lower. */
		DOOR,
		/** A torch on the wall behind it, if there is one in the stores. */
		TORCH;

		/** True for what goes only where nothing solid is yet. */
		public boolean isLaid() {
			return switch (this) {
				case BLOCK, POST, BEAM, WINDOW, SLOPE, RIDGE -> true;
				default -> false;
			};
		}

		/** True if the ground makes way for it. */
		public boolean digs() {
			return !isLaid() && this != TREE && this != TORCH;
		}

		/** True if something is put there. */
		public boolean places() {
			return this != EMPTY && this != TREE;
		}
	}
}
