package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Structure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Who worships whom. An export can leave out whom a temple belongs to, or have no temples at all, so each question falls
 * back on what its people believe. The one worshipped does not have to be a god: some people pray to a beast.
 */
public final class Gods {
	private static final int SPHERES = 3;

	private final History history;
	private final DfWorld world;
	private final WorldLookup lookup;
	/** Group id to god id to how strongly its members believe. */
	private final Map<Integer, Map<Integer, Integer>> beliefs = new HashMap<>();
	/** Civilization id to its religions, such as holy orders. */
	private final Map<Integer, List<Entity>> religions = new HashMap<>();

	public Gods(History history) {
		this.history = history;
		world = history.world();
		lookup = new WorldLookup(world);
		for (HistoricalFigure figure : world.figures()) {
			for (HistoricalFigure.EntityLink group : figure.entityLinks()) {
				count(figure, beliefs.computeIfAbsent(group.entityId(), k -> new HashMap<>()));
			}
		}
		for (Entity entity : world.entities()) {
			if (!entity.type().equals("religion")) {
				continue;
			}
			Entity civilization = lookup.civilizationOf(entity);
			if (civilization != null) {
				religions.computeIfAbsent(civilization.id(), k -> new ArrayList<>()).add(entity);
			}
		}
	}

	private void count(HistoricalFigure figure, Map<Integer, Integer> tally) {
		for (HistoricalFigure.FigureLink link : figure.figureLinks()) {
			if (link.type().equalsIgnoreCase("deity") && world.figure(link.figureId()) != null) {
				tally.merge(link.figureId(), Math.max(1, link.strength()), Integer::sum);
			}
		}
	}

	private static Optional<Integer> strongest(Map<Integer, Integer> tally) {
		return tally.entrySet().stream().min(Map.Entry.<Integer, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
			.map(Map.Entry::getKey);
	}

	/** The god of a temple. */
	public Optional<HistoricalFigure> of(Site site, Structure temple) {
		return history.figure(temple.deityId())
			.or(() -> worshippedBy(world.entity(temple.fields().getInt("religion"))))
			.or(() -> worshippedBy(world.entity(temple.entityId())))
			.or(() -> patron(site));
	}

	/** Whom this person prays to, if the export says so. */
	public Optional<HistoricalFigure> of(HistoricalFigure person) {
		Map<Integer, Integer> tally = new HashMap<>();
		count(person, tally);
		return strongest(tally).flatMap(history::figure);
	}

	/** Whom most people of a place pray to. Empty if they have no gods. */
	public Optional<HistoricalFigure> patron(Site site) {
		Map<Integer, Integer> tally = new HashMap<>();
		history.livingAt(site.id()).forEach(figure -> count(figure, tally));
		Entity owner = world.entity(site.ownerId());
		Entity held = lookup.civilizationOf(owner);
		Entity civilization = held != null ? held : world.entity(site.civId());
		return strongest(tally).flatMap(history::figure)
			.or(() -> worshippedBy(owner))
			.or(() -> worshippedBy(civilization))
			.or(() -> civilization == null ? Optional.empty() : religions.getOrDefault(civilization.id(), List.of()).stream()
				.flatMap(religion -> worshippedBy(religion).stream()).findFirst())
			.or(() -> civilization == null ? Optional.empty() : godOfRace(civilization.race(), site.id()));
	}

	private Optional<HistoricalFigure> worshippedBy(Entity group) {
		if (group == null) {
			return Optional.empty();
		}
		return group.worshipIds().stream().flatMap(id -> history.figure(id).stream()).findFirst()
			.or(() -> strongest(beliefs.getOrDefault(group.id(), Map.of())).flatMap(history::figure));
	}

	/** Gods look like those who worship them. Different places pick different ones. */
	private Optional<HistoricalFigure> godOfRace(String race, int site) {
		List<HistoricalFigure> gods = race.isEmpty() ? List.of() : world.figures().stream()
			.filter(f -> (f.deity() || f.force()) && f.race().equalsIgnoreCase(race))
			.sorted(Comparator.comparingInt(HistoricalFigure::id)).toList();
		return gods.isEmpty() ? Optional.empty() : Optional.of(gods.get(Math.floorMod(site, gods.size())));
	}

	/** Such as "goddess of mountains and metals". */
	public static String title(HistoricalFigure god) {
		String kind = god.force() ? "force" : !god.deity() ? Names.race(god.race()) : isFemale(god) ? "goddess" : "god";
		List<String> spheres = god.spheres().stream().limit(SPHERES).map(s -> s.toLowerCase(Locale.ROOT).replace('_', ' ')).toList();
		if (spheres.isEmpty()) {
			return kind;
		}
		String last = spheres.getLast();
		return kind + " of " + (spheres.size() == 1 ? last : String.join(", ", spheres.subList(0, spheres.size() - 1)) + " and " + last);
	}

	private static boolean isFemale(HistoricalFigure god) {
		return god.sex() == HistoricalFigure.FEMALE || god.caste().equalsIgnoreCase("female");
	}
}
