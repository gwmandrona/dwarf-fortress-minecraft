package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Present;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import java.util.*;
import java.util.stream.IntStream;

/**
 * Where a town can grow, and how many of its houses are lived in. What stood at the export never moves. New houses go on
 * lots around it, which are always the same for the same site, so a saved game only needs their numbers.
 */
public final class Expansion {
	/** New houses in one town. */
	public static final int MOST = 24;
	/** Rings of plots around what stood at the export, and around the middle at most. */
	private static final int MORE_RINGS = 2, MOST_RINGS = 6;
	private static final int VILLAGE_RINGS = 4;
	/** Houses of a new village once it is as large as others of its kind. */
	public static final int VILLAGE_HOMES = 8;
	/** This lot of a new village is for its tavern. */
	private static final int TAVERN = 4;
	private static final int CELL = TownPlan.CELL;

	private Expansion() {}

	/** What the founders of a village put up on the first day: a fire, and tents around it. */
	public static TownPlan village(History history, Site site) {
		List<Plot> plots = List.of(new Plot(Use.TENT, "", -5, -4, 5, 5, 1, -1), new Plot(Use.TENT, "", 5, -4, 5, 5, 1, -1), new Plot(Use.FIRE, "", 0, 0, 3, 3, 1, -1));
		return new TownPlan(site.id(), SiteFate.of(history, site), plots, false, 12);
	}

	/** True if people live there in houses, and could need more of them. */
	private static boolean canGrow(TownPlan plan) {
		return plan.fate().kind() != SiteFate.Kind.WILD && plan.plots().stream().anyMatch(p -> p.use() == Use.HOME);
	}

	/**
	 * Free places for houses on the surface, in the order they are built on.
	 *
	 * @param built the town as it was exported, or the {@link #village} it began as
	 */
	public static List<Plot> lots(TownPlan built, boolean village) {
		if (!village && !canGrow(built)) return List.of();
		Set<List<Integer>> taken = new HashSet<>();
		int rings = VILLAGE_RINGS;
		if (built.underground()) {
			// Only the gate is up there. The place in front of it stays open.
			taken.add(List.of(0, 1));
			rings = Math.min(MOST_RINGS, (built.radius() - TownPlan.MAX_WIDTH / 2) / CELL);
		} else if (!village) {
			built.plots().forEach(p -> taken.add(List.of(p.x() / CELL, p.z() / CELL)));
			rings = Math.min(MOST_RINGS, MORE_RINGS + built.plots().stream().mapToInt(Expansion::ringOf).max().orElse(1));
		}
		Random random = new Random(built.siteId() * 0x9E3779B97F4A7C15L ^ 0x5DEECE66DL);
		List<Plot> lots = new ArrayList<>();
		for (int ring = 1; ring <= rings; ring++) {
			List<int[]> cells = new ArrayList<>();
			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == ring && !taken.contains(List.of(x, z))) cells.add(new int[] {x, z});
				}
			}
			Collections.shuffle(cells, random);
			for (int[] cell : cells) {
				boolean tavern = village && lots.size() == TAVERN;
				lots.add(new Plot(tavern ? Use.TAVERN : Use.HOME, tavern ? "Tavern" : "", cell[0] * CELL, cell[1] * CELL,
					tavern ? 11 : 7 + 2 * random.nextInt(2), tavern ? 11 : 7 + 2 * random.nextInt(3), tavern ? 1 : 1 + random.nextInt(2), -1));
			}
		}
		return lots;
	}

	/** Which ring of plots around the middle this is in. */
	public static int ringOf(Plot plot) { return Math.max(Math.abs(plot.x()), Math.abs(plot.z())) / CELL; }

	/**
	 * How many homes this many people live in. At the export, that is all of them.
	 *
	 * @param homes how many stood at the export, or {@link #VILLAGE_HOMES}
	 */
	public static int homesFor(Site site, int homes, int people) {
		if (people <= 0) return 0;
		int usual = Math.max(1, Present.capacity(site) * 3 / 4);
		return Math.clamp(Math.round((float) homes * people / usual), 1, homes + MOST);
	}

	/**
	 * The houses that stand empty when there are too many, those at the edge first. Nobody with a name is without a home.
	 *
	 * @param standing  every building there is now, the oldest first
	 * @param residents those who live there now
	 * @return their places in that list
	 */
	public static List<Integer> empty(List<Plot> standing, Set<Integer> residents, int wanted) {
		List<Integer> homes = new ArrayList<>(IntStream.range(0, standing.size()).filter(i -> standing.get(i).use() == Use.HOME).boxed().toList());
		int spare = homes.size() - wanted;
		if (spare <= 0) return List.of();
		Collections.reverse(homes);
		List<Integer> left = new ArrayList<>(homes.stream().filter(i -> standing.get(i).ownerId() < 0).toList());
		homes.stream().filter(i -> standing.get(i).ownerId() >= 0 && !residents.contains(standing.get(i).ownerId())).forEach(left::add);
		return List.copyOf(left.subList(0, Math.min(spare, left.size())));
	}
}
