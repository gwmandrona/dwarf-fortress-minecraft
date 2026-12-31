package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Land around a town that it could sell. It lies on the street plan like everything else, and what stood at the export is
 * never part of it. What was built later can be, so look at that first.
 */
public final class Parcels {
	private static final int CELL = TownPlan.CELL;
	private static final int MORE_RINGS = 2, MOST_RINGS = 6, VILLAGE_RINGS = 3;
	/** What townspeople build for others. Fits on the smallest plot, with a strip of garden around it. */
	private static final int HOUSE = 11, STOREYS = 2;

	/** A piece of land, with its middle in blocks from the centre of the site. */
	public record Parcel(Holding.Kind kind, int x, int z) {
		/** Which ring of the street plan its far side is in. */
		public int ring() { return (Math.max(Math.abs(x), Math.abs(z)) + CELL / 2) / CELL; }

		public boolean overlaps(Parcel other) { return overlaps(other.x, other.z, other.kind.reach(), other.kind.reach()); }

		public boolean overlaps(Plot plot) { return overlaps(plot.x(), plot.z(), plot.reachX(), plot.reachZ()); }

		private boolean overlaps(int atX, int atZ, int reachX, int reachZ) { return Math.abs(atX - x) <= kind.reach() + reachX && Math.abs(atZ - z) <= kind.reach() + reachZ; }
	}

	private Parcels() {}

	/**
	 * Every piece of land, those closer to the square first. Always the same for the same site.
	 *
	 * @param built the town as it was exported, or the camp that a village began as
	 * @param wall  how many rings its wall goes around, or 0 if it has none. Nobody sells land outside of it.
	 */
	public static List<Parcel> of(TownPlan built, boolean village, int wall) {
		if (built.fate().kind() == SiteFate.Kind.WILD || !village && built.plots().stream().noneMatch(p -> p.use() == Use.HOME)) return List.of();
		Set<List<Integer>> taken = new HashSet<>();
		int rings = VILLAGE_RINGS;
		if (built.underground()) {
			// The way to the gate stays open.
			taken.add(List.of(0, 1));
			rings = Math.min(MOST_RINGS, Math.max(MORE_RINGS, (built.radius() - TownPlan.MAX_WIDTH / 2) / CELL));
		} else if (!village) {
			built.plots().forEach(p -> taken.addAll(Expansion.cellsOf(p)));
			built.open().forEach(o -> taken.add(List.of(o.x() / CELL, o.z() / CELL)));
			rings = Math.min(MOST_RINGS, MORE_RINGS + built.plots().stream().mapToInt(Expansion::ringOf).max().orElse(1));
		}
		if (wall > 0) rings = Math.min(rings, wall);
		List<Parcel> all = new ArrayList<>();
		if (built.ways() != null) {
			List<Ways.Box> ground = Expansion.ground(built, true);
			for (Holding.Kind kind : List.of(Holding.Kind.PLOT, Holding.Kind.ESTATE)) {
				int size = 2 * kind.reach() + 1, most = wall > 0 || kind == Holding.Kind.PLOT ? rings : MOST_RINGS;
				built.ways().all(size, size, most, ground).stream().map(s -> new Parcel(kind, s.x(), s.z())).filter(p -> p.ring() <= most).forEach(all::add);
			}
		}
		for (int x = -rings; x <= rings && built.ways() == null; x++) {
			for (int z = -rings; z <= rings; z++) {
				if ((x != 0 || z != 0) && !taken.contains(List.of(x, z))) all.add(new Parcel(Holding.Kind.PLOT, x * CELL, z * CELL));
				// Not across a main street, and not on the square.
				if (x == rings || z == rings || x * (x + 1) == 0 || z * (z + 1) == 0) continue;
				if (List.of(List.of(x, z), List.of(x + 1, z), List.of(x, z + 1), List.of(x + 1, z + 1)).stream().noneMatch(taken::contains)) {
					all.add(new Parcel(Holding.Kind.ESTATE, x * CELL + CELL / 2, z * CELL + CELL / 2));
				}
			}
		}
		Collections.shuffle(all, new Random(built.siteId() * 0x9E3779B97F4A7C15L ^ 0x2545F491L));
		all.sort(Comparator.comparingInt(Parcel::ring));
		return all;
	}

	/** The house that townspeople build on a piece of land, in their own way and with its door to the square or the street. */
	public static Plot house(TownPlan built, int x, int z) {
		if (built.look() == null) return new Plot(Use.HOME, "", x, z, HOUSE, HOUSE, STOREYS, -1);
		return new Plot(Use.HOME, "", x, z, HOUSE, HOUSE, STOREYS, -1, TownPlan.lookOf(built.look(), Kind.HOME, x, z), built.ways() == null ? TownPlan.inwards(x, z) : built.ways().facing(x, z));
	}

	/** Blocks of floor in a house, on all its floors. */
	public static int floorOf(Plot house) { return (house.width() - 2) * (house.depth() - 2) * Math.max(1, house.storeys()); }
}
