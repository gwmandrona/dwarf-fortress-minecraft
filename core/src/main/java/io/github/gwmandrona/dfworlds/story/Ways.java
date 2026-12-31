package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.IntPredicate;
import java.util.stream.Stream;

/**
 * The streets of a place that grew without a plan. A few main roads wander from the square to where the gateways of a town wall
 * would be, and lanes branch off from them. Houses stand along both sides and look at the street. Everything here is always the
 * same for the same site, however often it is asked. Coordinates are blocks from the centre of the site.
 */
public final class Ways {
	/** Nothing of a town lies further out than this, which is inside its largest wall. */
	private static final int FAR = 104, SIZE = 2 * FAR + 1;
	/** Buildings leave this much of the middle open, for markets, festivals and whoever wants to talk. */
	static final int SQUARE = 11;
	private static final double PAVED = 9.2;
	/** Where a main road meets a wall. See {@link TownWall#gates}. */
	private static final int GATEWAY = TownPlan.CELL / 2;
	/** Half the width of a main road, and of a lane. */
	private static final double ROAD = 2.3, LANE = 1.5;
	private static final int MAIN = 1, SIDE = 2;
	/** Longest way from a door to the street, and how far most houses stand from it at most. */
	private static final int DOORWAY = 23, NEAR = 8;
	/** Blocks that stay free between two buildings. */
	private static final int GAP = 3;
	/** Half the size of an estate. */
	private static final int LARGE = 14;

	/** A place for a building beside a street. */
	record Spot(int x, int z, Side facing) {}

	/** One step along a street, and the direction of one of its sides. @param near how early somebody would build there */
	private record Bank(double x, double z, double out, double down, double near, int lane, int step) {}

	/** @param far how far from the middle one gets on the way to each step */
	private record Lane(int from, int step, List<double[]> steps, double[] far) {}

	/** What takes up ground, as the block in the middle and half its size. @param path true for the way to a door, which may lie between two houses */
	record Box(int x, int z, int reachX, int reachZ, boolean path) {
		Box(int x, int z, int reachX, int reachZ) { this(x, z, reachX, reachZ, false); }

		static Box of(Plot plot) { return new Box(plot.x(), plot.z(), plot.reachX(), plot.reachZ()); }

		boolean touches(Box other, int gap) { return Math.abs(x - other.x) <= reachX + other.reachX + gap && Math.abs(z - other.z) <= reachZ + other.reachZ + gap; }

		boolean isOn(double atX, double atZ, double gap) { return Math.abs(atX - x) <= reachX + gap && Math.abs(atZ - z) <= reachZ + gap; }
	}

	private final long seed;
	/** How far out there are streets, and how far there are when the place is laid out. */
	private final int reach;
	private final byte[] ground = new byte[SIZE * SIZE];
	private final List<Bank> banks = new ArrayList<>();
	/** Every lane, by its number: how it goes, and which lane it leaves at which step, or -1. */
	private final List<Lane> lanes = new ArrayList<>();
	/** Which lane is where, and which of its steps, plus one. Only for blocks that no road covers. */
	private final short[] laneAt = new short[SIZE * SIZE], stepAt = new short[SIZE * SIZE];
	/** Streets that are in use on the first day. */
	private int[] used;
	/** The same as sums from the north-west corner, to count what lies in a box. */
	private int[] all;
	/** Blocks from the centre to the edge when it was laid out. */
	private int first;

	/** Only the square and the main roads. @param rings of plots that the place fills at first */
	Ways(long seed, int rings) {
		this.seed = seed;
		reach = Math.min(FAR - 1, (Math.min(6, rings + 3)) * TownPlan.CELL + 7);
		Random random = new Random(seed ^ 0x57415953L);
		for (int x = -SQUARE - 1; x <= SQUARE + 1; x++) {
			for (int z = -SQUARE - 1; z <= SQUARE + 1; z++) {
				// A square with round corners that nobody measured.
				double wobble = Math.sin(Math.atan2(z, x) * 3 + (seed & 7)) * 0.7 + Math.sin(Math.atan2(z, x) * 5 + (seed >> 3 & 7)) * 0.5;
				if (Math.cbrt(Math.pow(Math.abs(x), 3) + Math.pow(Math.abs(z), 3)) <= PAVED + wobble) mark(x, z, MAIN);
			}
		}
		for (int i = -SQUARE; i <= SQUARE; i += 2) {
			bank(i, -SQUARE + 1, 0, -1, random);
			bank(i, SQUARE - 1, 0, 1, random);
			bank(-SQUARE + 1, i, -1, 0, random);
			bank(SQUARE - 1, i, 1, 0, random);
		}
		boolean[] open = {true, true, true, true};
		// Not every place lies at a crossing.
		if (random.nextInt(3) > 0) open[random.nextInt(4)] = false;
		if (rings < 3 && random.nextInt(3) == 0) for (int i = 0, start = random.nextInt(2); i < 4; i++) open[i] = i % 2 == start;
		int edge = rings * TownPlan.CELL + 13;
		for (int side = 0; side < 4; side++) if (open[side]) road(side, edge, random);
		sum();
	}

	private static boolean isInside(int x, int z) { return Math.abs(x) <= FAR && Math.abs(z) <= FAR; }

	private static int at(int x, int z) { return (z + FAR) * SIZE + x + FAR; }

	private void mark(int x, int z, int what) {
		if (isInside(x, z) && (ground[at(x, z)] == 0 || what < ground[at(x, z)])) ground[at(x, z)] = (byte) what;
	}

	private void bank(double x, double z, double out, double down, Random random) { bank(x, z, out, down, -1, 0, random); }

	private void bank(double x, double z, double out, double down, int lane, int step, Random random) {
		double far = Math.hypot(x, z);
		banks.add(new Bank(x, z, out, down, far * (0.85 + 0.3 * random.nextDouble()) + 4 * random.nextDouble(), lane, step));
	}

	/** Marks a round spot of a street. */
	private void pave(double x, double z, double half, int what) {
		round(x, z, half, (bx, bz) -> mark(bx, bz, what));
	}

	@FunctionalInterface
	private interface Block { void at(int x, int z); }

	private static void round(double x, double z, double half, Block each) {
		for (int bx = (int) Math.floor(x - half); bx <= Math.ceil(x + half); bx++) {
			for (int bz = (int) Math.floor(z - half); bz <= Math.ceil(z + half); bz++) if (Math.hypot(bx - x, bz - z) <= half && isInside(bx, bz)) each.at(bx, bz);
		}
	}

	/** From the square to one side of the map. It swings from left to right, but goes straight through the gateway of any wall. */
	private void road(int side, int edge, Random random) {
		double start = random.nextInt(9) - 4, gate = random.nextBoolean() ? GATEWAY : -GATEWAY, swing = Math.min(20, edge * 0.22) * (0.6 + 0.6 * random.nextDouble());
		double slow = 24 + random.nextInt(12), fast = 11 + random.nextInt(5), turn = random.nextDouble() * 7, twist = random.nextDouble() * 7;
		double lastX = 0, lastZ = 0;
		for (double far = SQUARE - 4; far <= reach + 1; far += 0.5) {
			double along = Math.clamp((far - SQUARE + 4) / (edge - SQUARE + 4), 0, 1), free = Math.sin(along * Math.PI);
			double off = start * (1 - smooth(along)) + gate * smooth(along) + free * (swing * Math.sin(far / slow + turn) + 2.5 * Math.sin(far / fast + twist)) + (along == 1 ? 0.6 * Math.sin(far / 9) : 0);
			double x = side == 0 ? far : side == 1 ? off : side == 2 ? -far : off, z = side == 0 ? off : side == 1 ? far : side == 2 ? off : -far;
			pave(x, z, ROAD, MAIN);
			if (far > SQUARE - 4 && far % 2 == 0) beside(x, z, x - lastX, z - lastZ, -1, 0, random);
			lastX = x;
			lastZ = z;
		}
	}

	private static double smooth(double share) { return share * share * (3 - 2 * share); }

	private void beside(double x, double z, double dx, double dz, int lane, int step, Random random) {
		double length = Math.hypot(dx, dz);
		if (length == 0) return;
		bank(x, z, -dz / length, dx / length, lane, step, random);
		bank(x, z, dz / length, -dx / length, lane, step, random);
	}

	/**
	 * Lets lanes branch off, around whatever already stands there. Call it once, after the large buildings have their places.
	 *
	 * @param built what was laid out so far
	 */
	void branch(List<Plot> built) {
		Random random = new Random(seed ^ 0x4C414E45L);
		List<Box> boxes = built.stream().map(Box::of).toList();
		List<Bank> from = new ArrayList<>(banks.stream().filter(b -> Math.max(Math.abs(b.x), Math.abs(b.z)) > SQUARE + 4).toList());
		int wanted = 8 + reach * reach / 200;
		List<double[]> mouths = new ArrayList<>();
		for (int attempt = 0; attempt < 2500 && lanes.size() < wanted && !from.isEmpty(); attempt++) {
			Bank bank = from.get(random.nextInt(from.size()));
			// Two mouths side by side would leave no room for a house.
			if (mouths.stream().anyMatch(m -> Math.hypot(m[0] - bank.x, m[1] - bank.z) < 19)) continue;
			List<double[]> steps = lane(bank, boxes, random);
			if (steps == null) continue;
			mouths.add(new double[] {bank.x, bank.z});
			int number = lanes.size();
			double[] far = new double[steps.size()];
			double most = bank.lane < 0 ? Math.max(Math.abs(bank.x), Math.abs(bank.z)) : lanes.get(bank.lane).far[bank.step];
			for (int i = 0; i < far.length; i++) far[i] = most = Math.max(most, Math.max(Math.abs(steps.get(i)[0]), Math.abs(steps.get(i)[1])));
			lanes.add(new Lane(bank.lane, bank.step, steps, far));
			for (int i = 0; i < steps.size(); i++) {
				double[] step = steps.get(i);
				pave(step[0], step[1], LANE, SIDE);
				trace(step[0], step[1], number, i);
				if (i % 2 != 0 || i == 0) continue;
				int before = banks.size();
				beside(step[0], step[1], step[0] - steps.get(i - 1)[0], step[1] - steps.get(i - 1)[1], number, i, random);
				if (i > 5) from.addAll(banks.subList(before, banks.size()));
			}
		}
		sum();
	}

	private void trace(double x, double z, int lane, int step) {
		round(x, z, LANE, (bx, bz) -> {
			if (laneAt[at(bx, bz)] > 0) return;
			laneAt[at(bx, bz)] = (short) (lane + 1);
			stepAt[at(bx, bz)] = (short) step;
		});
	}

	/** The steps of a lane that begins here, or null if it would lead nowhere. */
	private List<double[]> lane(Bank bank, List<Box> boxes, Random random) {
		double heading = Math.atan2(bank.down, bank.out) + (random.nextDouble() - 0.5) * 0.9, bend = (random.nextDouble() - 0.5) * 0.05;
		int longest = 26 + random.nextInt(44);
		List<double[]> steps = new ArrayList<>();
		double x = bank.x, z = bank.z;
		for (int i = 0; i < longest; i++) {
			bend = Math.clamp(bend + (random.nextDouble() - 0.5) * 0.025, -0.06, 0.06);
			heading += bend;
			x += Math.cos(heading);
			z += Math.sin(heading);
			double atX = x, atZ = z;
			if (Math.max(Math.abs(x), Math.abs(z)) > reach || Math.max(Math.abs(x), Math.abs(z)) < SQUARE + 3 || boxes.stream().anyMatch(b -> b.isOn(atX, atZ, LANE + 2))) break;
			steps.add(new double[] {x, z});
			if (i < 6) continue;
			// It ends where it meets another street, and does not run beside one.
			if (isStreet(x + Math.cos(heading) * 2, z + Math.sin(heading) * 2)) return steps.size() > 15 ? steps : null;
			boolean beside = false;
			for (int off = 4; off <= 12 && !beside; off += 2) {
				beside = i > 14 && (isStreet(x - Math.sin(heading) * off, z + Math.cos(heading) * off) || isStreet(x + Math.sin(heading) * off, z - Math.cos(heading) * off));
			}
			if (beside && !leadsToStreet(x, z, heading)) {
				steps.subList(Math.max(0, steps.size() - 6), steps.size()).clear();
				break;
			}
		}
		return steps.size() > 15 ? steps : null;
	}

	private boolean leadsToStreet(double x, double z, double heading) {
		for (int ahead = 2; ahead <= 18; ahead++) if (isStreet(x + Math.cos(heading) * ahead, z + Math.sin(heading) * ahead)) return true;
		return false;
	}

	private boolean isStreet(double x, double z) {
		int bx = (int) Math.round(x), bz = (int) Math.round(z);
		return isInside(bx, bz) && ground[at(bx, bz)] > 0;
	}

	private void sum() {
		all = sums(i -> ground[i] > 0);
		banks.sort(Comparator.comparingDouble(Bank::near));
	}

	private static int[] sums(IntPredicate counts) {
		int[] sums = new int[(SIZE + 1) * (SIZE + 1)];
		for (int z = 0; z < SIZE; z++) {
			for (int x = 0; x < SIZE; x++) {
				int here = (z + 1) * (SIZE + 1) + x + 1;
				sums[here] = sums[here - 1] + sums[here - SIZE - 1] - sums[here - SIZE - 2] + (counts.test(z * SIZE + x) ? 1 : 0);
			}
		}
		return sums;
	}

	/** How many blocks of street lie in this box. */
	private static int count(int[] sums, int x, int z, int reachX, int reachZ) {
		int west = Math.clamp(x - reachX + FAR, 0, SIZE), east = Math.clamp(x + reachX + FAR + 1, 0, SIZE), north = Math.clamp(z - reachZ + FAR, 0, SIZE), south = Math.clamp(z + reachZ + FAR + 1, 0, SIZE);
		return sums[south * (SIZE + 1) + east] - sums[north * (SIZE + 1) + east] - sums[south * (SIZE + 1) + west] + sums[north * (SIZE + 1) + west];
	}

	/**
	 * Notes how the place is on its first day. Lanes end at the last door they lead to, and are overgrown from there on until the
	 * place grows.
	 *
	 * @param edge blocks from the centre to the outermost building
	 * @return the same, but further out if a lane is
	 */
	int settle(int edge, List<Plot> built) {
		int[] last = new int[lanes.size()];
		Arrays.fill(last, -1);
		for (Plot plot : built) {
			int half = plot.depth() / 2, out = doorway(plot.x(), plot.z(), half, plot.facing()) + 1;
			int here = at(plot.x() + plot.facing().dx() * (half + out), plot.z() + plot.facing().dz() * (half + out));
			if (out > 0 && ground[here] == SIDE) last[laneAt[here] - 1] = Math.max(last[laneAt[here] - 1], stepAt[here] + 2);
		}
		// Each was made after the one it leaves.
		for (int i = lanes.size() - 1; i >= 0; i--) if (last[i] >= 0 && lanes.get(i).from >= 0) last[lanes.get(i).from] = Math.max(last[lanes.get(i).from], lanes.get(i).step + 1);
		boolean[] trodden = new boolean[SIZE * SIZE];
		for (int i = 0; i < last.length; i++) lanes.get(i).steps.stream().limit(last[i] + 1).forEach(s -> round(s[0], s[1], LANE, (x, z) -> trodden[at(x, z)] = true));
		used = sums(i -> ground[i] == MAIN || trodden[i]);
		for (int i = 0; i < last.length; i++) if (last[i] >= 0) edge = Math.max(edge, (int) lanes.get(i).far[Math.min(last[i], lanes.get(i).far.length - 1)] - 4);
		return first = edge;
	}

	// --- Building beside them ----------------------------------------------------------------------------------------------

	/** What this building takes up: its ground, and the way to its door. */
	void take(Plot plot, List<Box> taken) {
		taken.add(Box.of(plot));
		Box path = path(plot.x(), plot.z(), plot.reachX(), plot.reachZ(), plot.facing());
		if (path != null) taken.add(path);
	}

	/** The way from a door to the street, or null if there is none close by or the door opens right onto it. */
	private Box path(int x, int z, int reachX, int reachZ, Side facing) {
		int length = doorway(x, z, facing.dx() == 0 ? reachZ : reachX, facing);
		if (length <= 0) return null;
		int half = (facing.dx() == 0 ? reachZ : reachX) + 1, middle = half + length / 2;
		return new Box(x + facing.dx() * middle, z + facing.dz() * middle, facing.dx() == 0 ? 0 : length / 2, facing.dx() == 0 ? length / 2 : 0, true);
	}

	/** Blocks between a wall with a door and the street in front of it, or -1 if it is too far. */
	private int doorway(int x, int z, int half, Side facing) {
		for (int out = 1; out <= DOORWAY + 1; out++) if (isStreet(x + facing.dx() * (half + out), z + facing.dz() * (half + out))) return out - 1;
		return -1;
	}

	/** True if the street in front of this door leads to the square without leaving the place. */
	private boolean isInTown(int x, int z, int half, Side facing, int way, int rings) {
		int here = at(x + facing.dx() * (half + way + 1), z + facing.dz() * (half + way + 1));
		return ground[here] == MAIN || lanes.get(laneAt[here] - 1).far[stepAt[here]] <= rings * TownPlan.CELL + 14;
	}

	private boolean isFree(int x, int z, int reachX, int reachZ, int rings, List<Box> taken, int gap) {
		int far = Math.max(Math.abs(x) + reachX, Math.abs(z) + reachZ);
		if (far > Math.min(reach, rings * TownPlan.CELL + 7) || Math.abs(x) <= reachX + SQUARE - 1 && Math.abs(z) <= reachZ + SQUARE - 1) return false;
		// Large land may lie across lanes that nobody uses.
		if (count(used != null && reachX >= LARGE ? used : all, x, z, reachX + 1, reachZ + 1) > 0) return false;
		Box box = new Box(x, z, reachX, reachZ);
		return taken.stream().noneMatch(t -> t.touches(box, t.path ? 2 : gap));
	}

	/** @param back how far from the street it should stand, if there is room */
	private Spot spot(Bank bank, int width, int depth, int back, int near, int rings, List<Box> taken) {
		Side facing = Side.towards(-bank.out, -bank.down);
		int reachX = (facing.dx() == 0 ? width : depth) / 2, reachZ = (facing.dx() == 0 ? depth : width) / 2;
		int half = facing.dx() == 0 ? reachZ : reachX;
		Spot found = null;
		for (int away = half + 2, last = half + near, room = 0; away <= last && room <= back; away++) {
			int x = (int) Math.round(bank.x + bank.out * away), z = (int) Math.round(bank.z + bank.down * away);
			if (!isFree(x, z, reachX, reachZ, rings, taken, GAP)) {
				if (found != null) break;
				continue;
			}
			Box path = path(x, z, reachX, reachZ, facing);
			int way = doorway(x, z, half, facing);
			if (way < 0 || !isInTown(x, z, half, facing, way, rings) || path != null && taken.stream().anyMatch(t -> t.touches(path, 1))) continue;
			found = new Spot(x, z, facing);
			room++;
		}
		return found;
	}

	/** The first good place for one building, the closest to the square. Null if there is none. */
	Spot first(int width, int depth, int rings, List<Box> taken) {
		for (Bank bank : banks) {
			Spot spot = spot(bank, width, depth, 0, NEAR, rings, taken);
			if (spot != null) return spot;
		}
		return anywhere(width, depth, rings, taken).findFirst().orElse(null);
	}

	/** Places anywhere, with a way of their own to a street. The closest to the square first. */
	private Stream<Spot> anywhere(int width, int depth, int rings, List<Box> taken) {
		int far = Math.min(reach, rings * TownPlan.CELL + 7);
		List<int[]> all = new ArrayList<>();
		for (int x = -far + (int) (seed & 1); x <= far; x += 3) for (int z = -far + (int) (seed >> 1 & 1); z <= far; z += 3) all.add(new int[] {x, z});
		all.sort(Comparator.comparingInt(a -> a[0] * a[0] + a[1] * a[1]));
		return all.stream().map(a -> {
			Spot best = null;
			int shortest = DOORWAY;
			for (Side facing : new Side[] {Side.SOUTH, Side.EAST, Side.NORTH, Side.WEST}) {
				int reachX = (facing.dx() == 0 ? width : depth) / 2, reachZ = (facing.dx() == 0 ? depth : width) / 2;
				if (!isFree(a[0], a[1], reachX, reachZ, rings, taken, GAP)) continue;
				int way = doorway(a[0], a[1], facing.dx() == 0 ? reachZ : reachX, facing);
				Box path = way < 0 || way >= shortest ? null : path(a[0], a[1], reachX, reachZ, facing);
				if (way < 0 || way >= shortest || !isInTown(a[0], a[1], facing.dx() == 0 ? reachZ : reachX, facing, way, rings) || path != null && taken.stream().anyMatch(t -> t.touches(path, 1))) continue;
				shortest = way;
				best = new Spot(a[0], a[1], facing);
			}
			return best;
		}).filter(java.util.Objects::nonNull);
	}

	/** Every place for a building of this size, the closest to the square first. They lie on top of each other. */
	List<Spot> all(int width, int depth, int rings, List<Box> taken) {
		return Stream.concat(banks.stream().map(b -> spot(b, width, depth, 0, NEAR, rings, taken)).filter(java.util.Objects::nonNull), anywhere(width, depth, rings, taken)).distinct().toList();
	}

	/** Puts one house after the other beside the streets, from the square outwards. */
	final class Row {
		private final List<Box> taken;
		private final int back, gaps;
		private final Random random;
		private int next, rings, spare;
		/** At first with gaps, then without, and last behind the houses that look at the street. */
		private int round;

		/** @param back how far some houses stand from the street @param gaps how many of ten places stay empty at first @param spare rings to spread to once there is no room */
		Row(List<Box> taken, int rings, int spare, int back, int gaps, Random random) {
			this.taken = taken;
			this.rings = rings;
			this.spare = spare;
			this.back = back;
			this.gaps = gaps;
			this.random = random;
		}

		/** Null once there is no room. */
		Spot next(int width, int depth) {
			while (true) {
				if (next >= banks.size()) {
					if (++round > 2) {
						Spot last = anywhere(width, depth, rings, taken).findFirst().orElse(null);
						if (last != null) return last;
						if (spare-- == 0) return null;
						rings++;
						round = 0;
					}
					next = 0;
				}
				Bank bank = banks.get(next++);
				if (round == 0 && random.nextInt(10) < gaps) continue;
				Spot spot = spot(bank, width, depth, round > 1 ? 0 : random.nextInt(back + 1), round > 1 ? DOORWAY - 2 : NEAR, rings, taken);
				if (spot != null) return spot;
			}
		}

		void take(Plot plot) { Ways.this.take(plot, taken); }
	}

	/** Free ground away from the streets, for a field or a garden with this reach. */
	List<int[]> fields(int most, int size, int radius, List<Box> taken) {
		Random random = new Random(seed ^ 0x59415244L);
		List<int[]> found = new ArrayList<>();
		List<Box> all = new ArrayList<>(taken);
		int far = Math.min(reach - size, radius);
		for (int i = 0; i < 40 * most && found.size() < most; i++) {
			int x = random.nextInt(2 * far + 1) - far, z = random.nextInt(2 * far + 1) - far;
			if (Math.hypot(x, z) > far * 1.15 || !isFree(x, z, size, size, 6, all, 2)) continue;
			found.add(new int[] {x, z});
			all.add(new Box(x, z, size, size));
		}
		return found;
	}

	/** Which way a house here looks: to the nearest street. */
	Side facing(int x, int z) {
		for (int away = 1; away < 32; away++) {
			for (Side side : new Side[] {TownPlan.inwards(x, z), Side.SOUTH, Side.EAST, Side.NORTH, Side.WEST}) if (isStreet(x + side.dx() * away, z + side.dz() * away)) return side;
		}
		return TownPlan.inwards(x, z);
	}

	// --- Walking on them ---------------------------------------------------------------------------------------------------

	/** The same as {@link Streets#covers} for the square, the roads and the lanes, without the ways to doors. */
	boolean covers(TownPlan plan, int x, int z, int margin) {
		if (count(all, x, z, margin, margin) == 0) return false;
		int away = Math.max(Math.abs(x), Math.abs(z));
		if (away > plan.radius() + TownPlan.CELL - 2 + margin || away > plan.radius() + 6 + margin && isInside(x, z) && ground[at(x, z)] == MAIN) return false;
		return plan.radius() > first || used == null || count(used, x, z, margin, margin) > 0;
	}

	/** True on the way from this door to the street. */
	boolean covers(Plot plot, int x, int z, int half, int margin) {
		int aside = Math.abs(plot.ownX(x - plot.x(), z - plot.z())), out = plot.ownZ(x - plot.x(), z - plot.z()) - plot.depth() / 2;
		if (aside > half + margin || out <= -margin || out > DOORWAY + 1 + margin) return false;
		int length = doorway(plot.x(), plot.z(), plot.depth() / 2, plot.facing());
		return out <= (length < 0 ? 3 : length) + margin;
	}

	@Override
	public boolean equals(Object other) { return other instanceof Ways ways && seed == ways.seed && reach == ways.reach && first == ways.first && Arrays.equals(ground, ways.ground); }

	@Override
	public int hashCode() { return Long.hashCode(seed); }

	@Override
	public String toString() { return "Ways[" + seed + "]"; }
}
