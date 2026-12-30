package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.model.Site;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The harbors of a world. Each is looked for when it is first asked for, and is the same each time. Safe to share between threads. */
public final class Harbors {
	/** A place that may have one, with the middle of it in blocks and how far its houses go. */
	public record Town(Site site, int x, int z, int radius) {
		int distance(int atX, int atZ) { return Math.max(Math.abs(atX - x), Math.abs(atZ - z)); }
	}

	private static final Set<String> LARGE = Set.of("town", "city", "dark fortress", "fortress", "castle");
	private static final Set<String> SMALL = Set.of("hamlet", "hillocks", "dark pits", "mountain halls");
	/** From the edge of a town to the far end of its harbor, at most. */
	private static final int FAR = 450;
	private static final int BETWEEN = 6;

	private final List<Town> towns;
	private final HarborFinder.Land land;
	private final HarborFinder.Taken taken;
	private final Map<Integer, Optional<Harbor>> found = new ConcurrentHashMap<>();

	/** @param taken true where something lies already that is no town */
	public Harbors(List<Town> towns, HarborFinder.Land land, HarborFinder.Taken taken) {
		this.towns = List.copyOf(towns);
		this.land = land;
		this.taken = taken;
	}

	private static String type(Site site) { return site.type().toLowerCase(Locale.ROOT); }

	public static boolean mayHave(Site site) { return LARGE.contains(type(site)) || SMALL.contains(type(site)); }

	public Optional<Harbor> of(int site) {
		Optional<Harbor> known = found.get(site);
		if (known != null) return known;
		Town town = towns.stream().filter(t -> t.site().id() == site).findFirst().orElse(null);
		if (town == null || !mayHave(town.site())) return Optional.empty();
		return found.computeIfAbsent(site, id -> new HarborFinder(land).find(id, town.x(), town.z(), town.radius(), LARGE.contains(type(town.site())), (x, z) -> isTaken(x, z)));
	}

	private boolean isTaken(int x, int z) {
		for (Town town : towns) if (town.distance(x, z) <= town.radius() + BETWEEN) return true;
		return taken.at(x, z);
	}

	/** Those that reach into these bounds. */
	public List<Harbor> near(int minX, int minZ, int maxX, int maxZ) {
		List<Harbor> near = new ArrayList<>();
		for (Town town : towns) {
			int reach = town.radius() + FAR;
			if (!mayHave(town.site()) || maxX < town.x() - reach || minX > town.x() + reach || maxZ < town.z() - reach || minZ > town.z() + reach) continue;
			of(town.site().id()).filter(harbor -> harbor.touches(minX, minZ, maxX, maxZ)).ifPresent(near::add);
		}
		return near;
	}

	/** Those that somebody asked for before. */
	public List<Harbor> known() { return found.values().stream().flatMap(Optional::stream).toList(); }

	public List<Harbor> all() { return towns.stream().map(town -> of(town.site().id())).flatMap(Optional::stream).toList(); }
}
