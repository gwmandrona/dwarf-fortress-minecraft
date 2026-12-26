package io.github.gwmandrona.dfworlds.fortress;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An area that a player marked, and what the settlers are to do with it. They touch nothing outside of it,
 * except that the roof of a house sticks out by one block.
 *
 * @param low      the corner with the smallest coordinates
 * @param high     the opposite corner. It belongs to the area too.
 * @param way      where a tunnel or stairs lead, or the side of a house that has the door
 * @param material the item that it is built of, without the namespace. Empty if it is only dug.
 */
public record Plan(PlanKind kind, Spot low, Spot high, Side way, String material) {
	public static final int LONGEST = 32;
	/** Blocks in one plan. Larger ones would take days. */
	public static final int MOST = 4096;
	/** What stairs are made of, because every miner finds it. */
	private static final String STAIR_STONE = "cobblestone";
	/** Trees higher than this keep their tops. */
	private static final int TREES = 32;
	private static final int HEADROOM = 3;
	private static final int SMALLEST_HOUSE = 4;
	/** Walls longer than this get a torch of their own. */
	private static final int LONG_WALL = 9;
	/** Roofs of wide houses are flat on top from this height on. */
	private static final int STEEPEST = 5;
	/** Posts stand this far apart, with a window between them. */
	private static final int BAY = 4;
	/** With lower walls, the edge of the roof would be in the way of heads. */
	private static final int WALLS_FOR_EAVES = 3;

	/** A block that a player clicked, and which side of it. */
	public record Click(Spot at, Side face) {
		private Spot before() {
			return at.towards(face);
		}
	}

	/**
	 * What two clicks mean.
	 *
	 * @param size how deep or high it goes, as {@link PlanKind#sizeName} says
	 * @param door the side of a house where its door goes
	 */
	public static Plan of(PlanKind kind, Click one, Click other, int size, Side door, String material) {
		Spot first = one.at(), second = other.at();
		size = Math.clamp(size, kind.smallest(), kind.largest());
		if (kind == PlanKind.DIG) {
			Side in = other.face().opposite();
			Spot low = low(first, second), high = high(first, second);
			int more = size - 1;
			return new Plan(kind, new Spot(low.x() + Math.min(0, in.dx * more), low.y() + Math.min(0, in.dy * more), low.z() + Math.min(0, in.dz * more)),
				new Spot(high.x() + Math.max(0, in.dx * more), high.y() + Math.max(0, in.dy * more), high.z() + Math.max(0, in.dz * more)), in, "");
		}
		if (kind == PlanKind.STAIRS) {
			int dx = second.x() - first.x(), dz = second.z() - first.z();
			Side down = Side.towards(dx, dz);
			int steps = Math.max(Math.abs(dx), Math.abs(dz)) + 1;
			Spot low = low(first, second), high = high(first, second);
			return new Plan(kind, new Spot(low.x(), first.y() - steps + 1, low.z()), new Spot(high.x(), first.y(), high.z()), down, STAIR_STONE);
		}
		if (kind == PlanKind.FLOOR) {
			// A click on the ground means that ground, and one on a wall means the spot in front of it.
			Spot from = one.face() == Side.UP ? first : one.before(), to = other.face() == Side.UP ? second : other.before();
			Spot low = low(from, to), high = high(from, to);
			return new Plan(kind, new Spot(low.x(), from.y(), low.z()), new Spot(high.x(), from.y(), high.z()), Side.UP, material);
		}
		if (kind == PlanKind.FELL) {
			Spot low = low(first, second), high = high(first, second);
			return new Plan(kind, low, new Spot(high.x(), low.y() + TREES - 1, high.z()), Side.UP, "");
		}
		Spot low = low(one.before(), other.before()), high = high(one.before(), other.before());
		// A house has its roof on top of the height that the player chose.
		int top = low.y() + size - 1 + (kind == PlanKind.HOUSE ? 1 + rise(high.x() - low.x() + 1, high.z() - low.z() + 1) : 0);
		return new Plan(kind, low, new Spot(high.x(), top, high.z()), kind == PlanKind.HOUSE ? door : Side.UP, material);
	}

	private static Spot low(Spot a, Spot b) {
		return new Spot(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()));
	}

	private static Spot high(Spot a, Spot b) {
		return new Spot(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
	}

	public int width() {
		return high.x() - low.x() + 1;
	}

	public int height() {
		return high.y() - low.y() + 1;
	}

	public int depth() {
		return high.z() - low.z() + 1;
	}

	/** Who does it. */
	public Job job() {
		return kind.job(material);
	}

	/** For lists, such as "House, 7 x 5 x 4". */
	public String title() {
		return kind.title() + ", " + width() + " x " + depth() + (kind == PlanKind.FELL || kind == PlanKind.FLOOR ? "" : " x " + height());
	}

	/** Why nobody could do this, for the player. */
	public Optional<String> problem() {
		if (width() > LONGEST || depth() > LONGEST || height() > LONGEST) return Optional.of("That is too large. No side can be longer than " + LONGEST + " blocks.");
		if (kind == PlanKind.HOUSE && Math.min(width(), depth()) < SMALLEST_HOUSE) return Optional.of("A house needs at least " + SMALLEST_HOUSE + " blocks on each side.");
		if (kind == PlanKind.STAIRS && Math.max(width(), depth()) < 2) return Optional.of("Mark where the stairs begin, and then where they end.");
		if (kind != PlanKind.FELL && pieces().size() > MOST) return Optional.of("That is too much work: " + pieces().size() + " blocks. The most is " + MOST + ".");
		return Optional.empty();
	}

	/** Every spot of it that may change. */
	public List<Piece> pieces() {
		List<Piece> pieces = new ArrayList<>();
		int out = kind == PlanKind.HOUSE ? 1 : 0;
		for (int y = high.y(); y >= low.y(); y--) {
			for (int x = low.x() - out; x <= high.x() + out; x++) {
				for (int z = low.z() - out; z <= high.z() + out; z++) {
					Piece piece = pieceAt(new Spot(x, y, z));
					if (piece != null) pieces.add(piece);
				}
			}
		}
		return pieces;
	}

	private Piece pieceAt(Spot spot) {
		return switch (kind) {
			// Pits go down in layers, and tunnels forward in slices, so that whoever digs has somewhere to stand.
			case DIG -> new Piece(spot, Piece.Part.EMPTY, along(spot));
			case STAIRS -> {
				int step = along(spot), tread = high.y() - step;
				yield spot.y() == tread ? new Piece(spot, Piece.Part.STEP, step)
					: spot.y() > tread && spot.y() <= tread + HEADROOM ? new Piece(spot, Piece.Part.EMPTY, step) : null;
			}
			case FELL -> new Piece(spot, Piece.Part.TREE, 0);
			case FLOOR -> new Piece(spot, Piece.Part.GROUND, 0);
			case FILL -> new Piece(spot, Piece.Part.BLOCK, spot.y() - low.y());
			case WALLS -> isEdge(spot) ? new Piece(spot, Piece.Part.BLOCK, spot.y() - low.y()) : null;
			case HOUSE -> house(spot);
		};
	}

	/** How far in a spot lies, seen from where the work begins. */
	private int along(Spot spot) {
		return switch (way) {
			case DOWN -> high.y() - spot.y();
			case UP -> spot.y() - low.y();
			case NORTH -> high.z() - spot.z();
			case SOUTH -> spot.z() - low.z();
			case WEST -> high.x() - spot.x();
			case EAST -> spot.x() - low.x();
		};
	}

	private boolean isEdge(Spot spot) {
		return spot.x() == low.x() || spot.x() == high.x() || spot.z() == low.z() || spot.z() == high.z();
	}

	/** First the inside is cleared from the top, then the walls and the roof go up, and the door and the light come last. */
	private Piece house(Spot spot) {
		int above = spot.y() - low.y(), walls = walls();
		if (walls == 0) return flatHouse(spot);
		boolean outside = spot.x() < low.x() || spot.x() > high.x() || spot.z() < low.z() || spot.z() > high.z();
		int in = fromEaves(spot), roof = walls + Math.min(in, STEEPEST), done = 2 * height();
		if (above == roof && (in >= 0 || walls >= WALLS_FOR_EAVES)) {
			return new Piece(spot, in >= STEEPEST || 2 * in == across() - 1 ? Piece.Part.RIDGE : Piece.Part.SLOPE, height() + above);
		}
		if (outside || above > roof) return null;
		if (isEdge(spot)) {
			Spot door = door();
			if (spot.x() == door.x() && spot.z() == door.z() && above < 2) return above == 0 ? new Piece(spot, Piece.Part.DOOR, done) : null;
			return new Piece(spot, inWall(spot, above, walls), height() + above);
		}
		if (above == walls && rise(width(), depth()) > 1 && Math.floorMod(fromMiddle(spot, !isRidgeAlongX()), BAY) == 0) return new Piece(spot, Piece.Part.BEAM, height() + above);
		return above == 1 && isLit(spot) ? new Piece(spot, Piece.Part.TORCH, done + 1) : new Piece(spot, Piece.Part.EMPTY, height() - 1 - above);
	}

	/** Posts at the corners and along the walls, and a window in every other bay. */
	private Piece.Part inWall(Spot spot, int above, int walls) {
		boolean endX = spot.x() == low.x() || spot.x() == high.x(), endZ = spot.z() == low.z() || spot.z() == high.z();
		if (endX && endZ) return Piece.Part.POST;
		int off = Math.abs(fromMiddle(spot, endX));
		// There is one more under a high gable.
		if (above >= walls) return above == walls && off == 0 && endX == isRidgeAlongX() && rise(width(), depth()) >= 3 ? Piece.Part.WINDOW : Piece.Part.BLOCK;
		if (off > 0 && off % BAY == 0) return Piece.Part.POST;
		boolean window = off % BAY == BAY / 2 || off == 0 && !isDoorOrLight(spot);
		return window && above >= 1 && above <= Math.max(1, walls - 2) ? Piece.Part.WINDOW : Piece.Part.BLOCK;
	}

	private boolean isDoorOrLight(Spot wall) {
		if (wall.x() == door().x() && wall.z() == door().z()) return true;
		for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST}) {
			Spot before = wall.towards(side);
			if (before.x() > low.x() && before.x() < high.x() && before.z() > low.z() && before.z() < high.z() && isLit(before)) return true;
		}
		return false;
	}

	/** What houses were before, and what an order for one that was given then still means. */
	private Piece flatHouse(Spot spot) {
		if (spot.x() < low.x() || spot.x() > high.x() || spot.z() < low.z() || spot.z() > high.z()) return null;
		int above = spot.y() - low.y(), walls = height() - 1;
		if (above == walls) return new Piece(spot, Piece.Part.BLOCK, 2 * walls);
		if (isEdge(spot)) {
			Spot door = door();
			if (spot.x() == door.x() && spot.z() == door.z() && above < 2) return above == 0 ? new Piece(spot, Piece.Part.DOOR, 2 * walls + 1) : null;
			return new Piece(spot, Piece.Part.BLOCK, walls + above);
		}
		return above == 1 && isLit(spot) ? new Piece(spot, Piece.Part.TORCH, 2 * walls + 2) : new Piece(spot, Piece.Part.EMPTY, walls - 1 - above);
	}

	/** How much higher the top of a roof is than its edge. */
	private static int rise(int width, int depth) {
		return Math.min((Math.min(width, depth) - 1) / 2, STEEPEST);
	}

	/** How high the walls of a house are below the roof, or 0 if there is no room for a roof with a slope. */
	private int walls() {
		int walls = height() - 1 - rise(width(), depth());
		return walls < PlanKind.HOUSE.smallest() ? 0 : walls;
	}

	/** The ridge runs along the longer side, and in square houses towards the door. */
	private boolean isRidgeAlongX() {
		return width() == depth() ? way == Side.WEST || way == Side.EAST : width() > depth();
	}

	private int across() {
		return isRidgeAlongX() ? depth() : width();
	}

	/** How far in from the edge of the roof this is. The part that sticks out is at -1. */
	private int fromEaves(Spot spot) {
		return isRidgeAlongX() ? Math.min(spot.z() - low.z(), high.z() - spot.z()) : Math.min(spot.x() - low.x(), high.x() - spot.x());
	}

	private int fromMiddle(Spot spot, boolean alongZ) {
		return alongZ ? spot.z() - (low.z() + high.z()) / 2 : spot.x() - (low.x() + high.x()) / 2;
	}

	/** Where the roof goes up from this spot in it. */
	public Side upwards(Spot roof) {
		if (isRidgeAlongX()) return roof.z() - low.z() < high.z() - roof.z() ? Side.SOUTH : Side.NORTH;
		return roof.x() - low.x() < high.x() - roof.x() ? Side.EAST : Side.WEST;
	}

	/** The lower half of a house's door. */
	Spot door() {
		int x = (low.x() + high.x()) / 2, z = (low.z() + high.z()) / 2;
		return switch (way) {
			case NORTH -> new Spot(x, low.y(), low.z());
			case WEST -> new Spot(low.x(), low.y(), z);
			case EAST -> new Spot(high.x(), low.y(), z);
			default -> new Spot(x, low.y(), high.z());
		};
	}

	/** The wall that a torch at this spot hangs on. */
	public Side wallBehind(Spot torch) {
		if (torch.z() == low.z() + 1 && torch.x() == (low.x() + high.x()) / 2) return Side.NORTH;
		if (torch.z() == high.z() - 1 && torch.x() == (low.x() + high.x()) / 2) return Side.SOUTH;
		return torch.x() == low.x() + 1 ? Side.WEST : Side.EAST;
	}

	/** Across from the door, and in long houses also at the walls beside it. */
	private boolean isLit(Spot spot) {
		int x = (low.x() + high.x()) / 2, z = (low.z() + high.z()) / 2;
		boolean middleX = spot.x() == x, middleZ = spot.z() == z;
		boolean north = middleX && spot.z() == low.z() + 1, south = middleX && spot.z() == high.z() - 1;
		boolean west = middleZ && spot.x() == low.x() + 1, east = middleZ && spot.x() == high.x() - 1;
		boolean across = switch (way) {
			case NORTH -> south;
			case WEST -> east;
			case EAST -> west;
			default -> north;
		};
		if (across) return true;
		return way == Side.NORTH || way == Side.SOUTH ? width() > LONG_WALL && (west || east) : depth() > LONG_WALL && (north || south);
	}
}
