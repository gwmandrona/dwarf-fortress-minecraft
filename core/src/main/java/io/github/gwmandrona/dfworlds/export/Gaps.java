package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.UndergroundRegion;
import io.github.gwmandrona.dfworlds.story.Caverns;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Fills in what the game knows but does not write down, so the rest of the mod need not guess: who holds the camps and
 * monasteries, where the people live who never moved, and which cavern a beast roams.
 */
final class Gaps {
	/** The state of someone who fled a destroyed town. */
	private static final String REFUGEE = "refugee";
	/** Groups whose members live where the group does. A civilization is spread over many places. */
	private static final Set<String> LOCAL = Set.of("sitegovernment", "nomadicgroup", "outcast");
	/** Made-up events count down from here, so they never clash with the export's or with those a saved game has added. */
	private static final int FIRST_EVENT = -2;

	private Gaps() {
	}

	/** Changes a world that is about to be built. */
	static void fill(DfWorld.Builder world) {
		Map<Integer, HistoricalEvent> lastMoves = lastMoves(world.events);
		world.figures = sunk(world, lastMoves);
		boolean ownersKnown = world.sites.stream().anyMatch(site -> site.ownerId() >= 0);
		if (!ownersKnown) {
			return;
		}
		Map<Integer, Entity> groups = new HashMap<>();
		world.entities.forEach(group -> groups.put(group.id(), group));
		world.sites = owned(world, groups, lastMoves);
		world.events = settled(world, groups, lastMoves);
	}

	/** The last time each figure changed where or how they live, leaving out visits. */
	private static Map<Integer, HistoricalEvent> lastMoves(List<HistoricalEvent> events) {
		Map<Integer, HistoricalEvent> last = new HashMap<>();
		for (HistoricalEvent event : events) {
			// Those without a state tell of a strange mood.
			String state = History.text(event, "state");
			if (event.isType("change hf state") && !state.isEmpty() && !state.equals("visiting")) {
				last.merge(event.fields().getInt("hfid"), event, (a, b) -> History.ORDER.compare(a, b) > 0 ? a : b);
			}
		}
		return last;
	}

	/** Marks those who roam the caverns with where they do. Only an event of theirs says so. */
	private static List<HistoricalFigure> sunk(DfWorld.Builder world, Map<Integer, HistoricalEvent> lastMoves) {
		Map<Integer, UndergroundRegion> caverns = new HashMap<>();
		world.undergroundRegions.stream().filter(region -> region.type().equals("cavern")).forEach(region -> caverns.put(region.id(), region));
		List<HistoricalFigure> figures = new ArrayList<>();
		for (HistoricalFigure figure : world.figures) {
			HistoricalEvent move = lastMoves.get(figure.id());
			UndergroundRegion region = move == null || move.fields().getInt("site_id") >= 0 ? null : caverns.get(move.fields().getInt("feature_layer_id"));
			figures.add(region == null || !figure.isAlive() || !figure.siteLinks().isEmpty() ? figure : figure.with(figure.fields()
				.with(Caverns.REGION, String.valueOf(region.id())).with(Caverns.LAYER, String.valueOf(region.depth() - 1))));
		}
		return figures;
	}

	/** Camps are held by the group that made them, for as long as any of it is left. Monasteries belong to the town that let them be built. */
	private static List<Site> owned(DfWorld.Builder world, Map<Integer, Entity> groups, Map<Integer, HistoricalEvent> lastMoves) {
		Map<Integer, Integer> members = new HashMap<>(), refugees = new HashMap<>();
		for (HistoricalFigure figure : world.figures) {
			if (!figure.isAlive()) {
				continue;
			}
			HistoricalEvent move = lastMoves.get(figure.id());
			boolean fled = move != null && History.text(move, "state").equals(REFUGEE);
			for (HistoricalFigure.EntityLink link : figure.entityLinks()) {
				if (link.type().equals("member")) {
					members.merge(link.entityId(), 1, Integer::sum);
					if (fled) {
						refugees.merge(link.entityId(), 1, Integer::sum);
					}
				}
			}
		}
		List<Site> sites = new ArrayList<>();
		for (Site site : world.sites) {
			String type = site.type().toLowerCase(Locale.ROOT);
			int founder = site.civId(), people = members.getOrDefault(founder, 0);
			boolean camp = Outlaws.isCamp(site);
			if (site.ownerId() < 0 && groups.containsKey(founder) && (camp && people > 0 || type.equals("monastery"))) {
				boolean refuge = camp && refugees.getOrDefault(founder, 0) * 2 > people;
				site = new Site(site.id(), refuge ? Outlaws.REFUGE : site.type(), site.name(), site.coord(), site.bounds(), founder, founder,
					site.structures(), site.fields());
			}
			sites.add(site);
		}
		return sites;
	}

	/**
	 * Only moves are recorded. Whoever still lives where they were born has none, and is just a member of the group that
	 * holds the place. They get an event that says so, because that is what the rest of history reads.
	 */
	private static List<HistoricalEvent> settled(DfWorld.Builder world, Map<Integer, Entity> groups, Map<Integer, HistoricalEvent> lastMoves) {
		Map<Integer, Integer> seats = new HashMap<>();
		for (Site site : world.sites) {
			Entity owner = groups.get(site.ownerId());
			// A town holds its monastery too, but its people do not live there.
			if (owner != null && LOCAL.contains(owner.type()) && !site.type().equalsIgnoreCase("monastery")) {
				seats.putIfAbsent(owner.id(), site.id());
			}
		}
		List<HistoricalEvent> events = new ArrayList<>();
		for (HistoricalFigure figure : world.figures) {
			if (!figure.isAlive() || figure.deity() || figure.force() || !figure.siteLinks().isEmpty()) {
				continue;
			}
			HistoricalEvent move = lastMoves.get(figure.id());
			if (move != null && !(History.text(move, "state").equals(REFUGEE) && move.fields().getInt("site_id") < 0)) {
				continue;
			}
			Integer home = null;
			for (HistoricalFigure.EntityLink link : figure.entityLinks()) {
				if (link.type().equals("member") && seats.containsKey(link.entityId())) {
					// The group they joined last.
					home = seats.get(link.entityId());
				}
			}
			if (home != null) {
				int year = move == null ? figure.birthYear() : move.year(), seconds = move == null ? 0 : move.seconds72() + 1;
				events.add(new HistoricalEvent(FIRST_EVENT - events.size(), "change hf state", "", year, seconds,
					new Fields(List.of("hfid", "state", "site_id"), List.of(String.valueOf(figure.id()), "settled", String.valueOf(home)))));
			}
		}
		events.addAll(world.events);
		return events;
	}
}
