package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * A building as a set of blocks. Coordinates are from the middle of the building, with its door in the south wall and
 * y 0 as the floor. What is not drawn stays as it is, and air is drawn where there must be nothing.
 */
public final class Drawing {
	private static final int HALF = 512;

	private final Map<Integer, Brick> bricks = new HashMap<>();

	@FunctionalInterface
	public interface Visitor {
		void see(int x, int y, int z, Brick brick);
	}

	private static int key(int x, int y, int z) { return (x + HALF) << 20 | (z + HALF) << 10 | y + HALF; }

	public Brick get(int x, int y, int z) { return bricks.get(key(x, y, z)); }

	Stuff stuff(int x, int y, int z) {
		Brick brick = get(x, y, z);
		return brick == null ? null : brick.stuff();
	}

	/** True if nothing was drawn here, or air. */
	boolean isFree(int x, int y, int z) {
		Brick brick = get(x, y, z);
		return brick == null || brick.isAir();
	}

	boolean isSolid(int x, int y, int z) {
		Brick brick = get(x, y, z);
		return brick != null && brick.isSolid();
	}

	Drawing set(int x, int y, int z, Brick brick) {
		bricks.put(key(x, y, z), brick);
		return this;
	}

	Drawing set(int x, int y, int z, Stuff stuff) { return set(x, y, z, Brick.of(stuff)); }

	Drawing set(int x, int y, int z, Stuff stuff, Side side) { return set(x, y, z, Brick.of(stuff, side)); }

	Drawing set(int x, int y, int z, Stuff stuff, Shape shape, Side side) { return set(x, y, z, Brick.of(stuff, shape, side)); }

	/** Only where nothing is yet. */
	Drawing add(int x, int y, int z, Brick brick) { return isFree(x, y, z) ? set(x, y, z, brick) : this; }

	void erase(int x, int y, int z) { bricks.remove(key(x, y, z)); }

	Drawing fill(int x0, int y0, int z0, int x1, int y1, int z1, Stuff stuff) { return fill(x0, y0, z0, x1, y1, z1, Brick.of(stuff)); }

	Drawing fill(int x0, int y0, int z0, int x1, int y1, int z1, Brick brick) {
		for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
			for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
				for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, brick);
			}
		}
		return this;
	}

	/** A lamp under whatever is above it, on a chain if that is far up. */
	void hang(int x, int y, int z, Stuff lamp) {
		if (!isFree(x, y, z)) return;
		int up = y + 1;
		while (up < y + 12 && isFree(x, up, z)) up++;
		if (up == y + 12) return;
		Brick holder = get(x, up, z);
		// Leaves hold nothing, but a branch between them does.
		if (holder.stuff() == Stuff.LEAVES || holder.stuff() == Stuff.BLOSSOM) set(x, up, z, Brick.of(Stuff.BEAM, Side.UP));
		else if (up == y + 1 && !(holder.stuff().solid && holder.shape() != Shape.LID && holder.shape() != Shape.SHELF && holder.shape() != Shape.ARCH)) return;
		for (int link = y + 1; link < up; link++) set(x, link, z, Brick.of(Stuff.CHAIN, Side.UP));
		set(x, y, z, Brick.of(lamp, Side.UP));
	}

	public void each(Visitor visitor) {
		bricks.forEach((key, brick) -> visitor.see((key >> 20) - HALF, (key & 1023) - HALF, (key >> 10 & 1023) - HALF, brick));
	}

	public int size() { return bricks.size(); }

	/** The highest block that is not air. */
	public int top() {
		int[] top = {0};
		each((x, y, z, brick) -> {
			if (!brick.isAir()) top[0] = Math.max(top[0], y);
		});
		return top[0];
	}

	void put(Drawing other, int dx, int dy, int dz) { other.each((x, y, z, brick) -> set(x + dx, y + dy, z + dz, brick)); }

	void each(BiConsumer<int[], Brick> visitor) { each((x, y, z, brick) -> visitor.accept(new int[] {x, y, z}, brick)); }

	// --- How blocks join ---------------------------------------------------------------------------------------------

	private static final Side[] ROUND = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};

	/** Call this last: fences, panes and stairs take their form from what is beside them. */
	Drawing finish() {
		Map<Integer, Brick> joined = new HashMap<>();
		each((x, y, z, brick) -> {
			int joints = brick.isStair() ? turn(x, y, z, brick) : isThin(brick) ? join(x, y, z, brick) : 0;
			if (joints != brick.joints()) joined.put(key(x, y, z), brick.joined(joints));
		});
		bricks.putAll(joined);
		return this;
	}

	private static boolean isThin(Brick brick) {
		return brick.shape() == Shape.FENCE || brick.shape() == Shape.WALL || brick.stuff() == Stuff.GLASS || brick.stuff() == Stuff.BARS;
	}

	private Brick beside(int x, int y, int z, Side side) { return get(x + side.dx(), y, z + side.dz()); }

	private int join(int x, int y, int z, Brick brick) {
		int joints = 0;
		for (int i = 0; i < 4; i++) {
			Brick other = beside(x, y, z, ROUND[i]);
			if (other == null || other.isAir()) continue;
			boolean joins = other.isSolid() && other.stuff() != Stuff.PUMPKIN
				|| other.isStair() && other.side() == ROUND[i].opposite()
				|| other.shape() == Shape.GATE && brick.shape() != Shape.FULL && (other.side().dx() == 0) == (ROUND[i].dz() == 0)
				|| (brick.shape() == Shape.FENCE ? other.shape() == Shape.FENCE : other.shape() != Shape.FENCE && isThin(other));
			if (joins) joints |= 1 << i;
		}
		if (brick.shape() == Shape.WALL && (joints != 5 && joints != 10 || !isFree(x, y + 1, z))) joints |= 16;
		return joints;
	}

	/** The same rules as in Minecraft, so that nothing changes its form when a neighbour is touched. */
	private int turn(int x, int y, int z, Brick brick) {
		Side facing = brick.side();
		Brick front = beside(x, y, z, facing), back = beside(x, y, z, facing.opposite());
		if (front != null && front.shape() == brick.shape() && isAcross(front.side(), facing) && isFreeToTurn(x, y, z, brick, front.side().opposite())) {
			return front.side() == left(facing) ? 3 : 4;
		}
		if (back != null && back.shape() == brick.shape() && isAcross(back.side(), facing) && isFreeToTurn(x, y, z, brick, back.side())) {
			return back.side() == left(facing) ? 1 : 2;
		}
		return 0;
	}

	private boolean isFreeToTurn(int x, int y, int z, Brick brick, Side side) {
		Brick other = beside(x, y, z, side);
		return other == null || other.shape() != brick.shape() || other.side() != brick.side();
	}

	private static boolean isAcross(Side a, Side b) { return (a.dx() == 0) != (b.dx() == 0); }

	static Side left(Side side) {
		return switch (side) {
			case NORTH -> Side.WEST;
			case WEST -> Side.SOUTH;
			case SOUTH -> Side.EAST;
			default -> Side.NORTH;
		};
	}

	static Side right(Side side) { return left(side).opposite(); }
}
