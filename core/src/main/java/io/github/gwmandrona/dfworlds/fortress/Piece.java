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
		/** A block, also in place of the ground that is there. */
		GROUND,
		/** A stair, also in place of the ground that is there. */
		STEP,
		/** Both halves of a door, of which this is the lower. */
		DOOR,
		/** A torch on the wall behind it, if there is one in the stores. */
		TORCH;

		/** True if the ground makes way for it. */
		public boolean digs() {
			return this != BLOCK && this != TREE && this != TORCH;
		}

		/** True if something is put there. */
		public boolean places() {
			return this != EMPTY && this != TREE;
		}
	}
}
