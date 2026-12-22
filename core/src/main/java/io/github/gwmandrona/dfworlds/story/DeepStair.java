package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The way from underground halls down to the first cavern: a tunnel that carries on from one of the passages, a gate,
 * and a winding stair that ends on dry cavern floor.
 *
 * @param line   x of the passage the tunnel continues, from the centre of the site
 * @param side   1 if the tunnel leaves the halls to the south, -1 to the north
 * @param length blocks of tunnel between the halls and the stair
 * @param drop   blocks from the floor of the halls down to the foot of the stair
 */
public record DeepStair(int line, int side, int length, int drop) {
	/** From the middle of the stair to the edge of the platform at its foot. */
	static final int PLATFORM = 5;
	/** How far the cavern floor may lie below the platform, which is built up to be level. */
	static final int UNEVEN = 4;
	private static final int LONGEST = 96;
	private static final int STEP = 6;
	/** Columns of cavern a player has to be able to walk to, so the stair never ends in a closed pocket. */
	private static final int ROOM_TO_WALK = 400;
	/** Rock and lining between the tunnel's floor and the open air. */
	private static final int COVER = 8;

	/** The floor of the first cavern at a column, or empty where nobody could stand on it. */
	@FunctionalInterface
	public interface CavernFloor {
		OptionalInt at(int blockX, int blockZ);
	}

	/** The stair's middle, in blocks from the centre of the site. */
	public int x() { return line + 2; }

	public int z(TownPlan plan) { return side * (plan.radius() + length + 4); }

	/** The shortest way down from these halls, or empty if no cavern is near enough. */
	public static Optional<DeepStair> find(TownPlan plan, int centerX, int centerZ, int hallY, SurfaceHeight ground, CavernFloor cavern) {
		int outermost = plan.radius() - 2;
		return IntStream.iterate(-outermost, line -> line <= outermost, line -> line + TownPlan.CELL).boxed()
			.flatMap(line -> IntStream.iterate(STEP, length -> length <= LONGEST, length -> length + STEP).boxed()
				.flatMap(length -> Stream.of(new DeepStair(line, 1, length, 0), new DeepStair(line, -1, length, 0))))
			.sorted(Comparator.comparingInt(way -> way.length + Math.abs(way.line) / 2))
			.map(way -> way.reach(plan, centerX, centerZ, hallY, ground, cavern)).flatMap(Optional::stream).findFirst();
	}

	/** This way with its depth filled in, if it leads to a cavern. */
	private Optional<DeepStair> reach(TownPlan plan, int centerX, int centerZ, int hallY, SurfaceHeight ground, CavernFloor cavern) {
		int x = centerX + x(), z = centerZ + z(plan);
		int highest = Integer.MIN_VALUE, lowest = Integer.MAX_VALUE;
		// The corners and the middle first, because most places fail there already.
		for (int step : new int[] {PLATFORM, 1}) {
			for (int dx = -PLATFORM; dx <= PLATFORM; dx += step) {
				for (int dz = -PLATFORM; dz <= PLATFORM; dz += step) {
					OptionalInt floor = cavern.at(x + dx, z + dz);
					if (floor.isEmpty()) return Optional.empty();
					highest = Math.max(highest, floor.getAsInt());
					lowest = Math.min(lowest, floor.getAsInt());
				}
			}
		}
		int drop = hallY - highest;
		if (highest - lowest > UNEVEN || drop < COVER) return Optional.empty();
		for (int along = 0; along <= length + 8; along += 2) {
			for (int across = -3; across <= 6; across += 3) {
				if (ground.at(centerX + line + across, centerZ + side * (plan.radius() + along)) < hallY + COVER) return Optional.empty();
			}
		}
		return canWalkFrom(x, z, highest, cavern) ? Optional.of(new DeepStair(line, side, length, drop)) : Optional.empty();
	}

	/** Steps off the platform wherever the ground beside it is level enough to come back, and looks around. */
	private static boolean canWalkFrom(int x, int z, int height, CavernFloor cavern) {
		record Spot(int x, int z) {}
		Map<Spot, Integer> seen = new HashMap<>();
		ArrayDeque<Spot> next = new ArrayDeque<>();
		for (int dx = -PLATFORM; dx <= PLATFORM; dx++) {
			for (int dz = -PLATFORM; dz <= PLATFORM; dz++) {
				Spot spot = new Spot(x + dx, z + dz);
				seen.put(spot, height);
				next.add(spot);
			}
		}
		int platform = seen.size();
		while (!next.isEmpty() && seen.size() < platform + ROOM_TO_WALK) {
			Spot from = next.poll();
			for (int[] way : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				Spot to = new Spot(from.x + way[0], from.z + way[1]);
				if (seen.containsKey(to)) continue;
				OptionalInt floor = cavern.at(to.x, to.z);
				if (floor.isEmpty() || Math.abs(floor.getAsInt() - seen.get(from)) > 1) continue;
				seen.put(to, floor.getAsInt());
				next.add(to);
			}
		}
		return seen.size() >= platform + ROOM_TO_WALK;
	}
}
