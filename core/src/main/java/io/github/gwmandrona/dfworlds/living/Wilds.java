package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.story.Beasts;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The land between the towns. Once a season, beasts take land around their lair to hunt on, evil creeps on around whoever
 * feeds it, and land heals where nobody does any more.
 *
 * <p>It has dice of its own, so everything else in history goes as it would without it.
 */
final class Wilds {
	/** How many tiles a beast of legend can hold, and an animal with a name, and how far from the lair. */
	private static final int REALM = 9, RANGE = 3, ROAM = 2;
	/** Chance in a season that a beast without land takes some, and that it takes more. An animal is half as likely to. */
	private static final double CLAIMS = 0.3, WIDENS = 0.2;
	/** How many tiles evil creeps from its source, and the chance in a season that it does. */
	private static final int CREEP = 4;
	private static final double CREEPS = 0.35;
	/** How many times as likely all this is near a player. */
	private static final double IN_SIGHT = 2;
	private static final int NEAR = 5;
	/** What part of the land heals in each season after its source is gone. */
	private static final double HEALS = 0.34;
	/** Elves drive back evil this close to their homes, if nothing feeds it. */
	private static final int TENDED = 3;
	private static final double TENDS = 0.12;

	/** Someone who makes land evil by being there. */
	record Source(int figure, Site at) {}

	private final Chronicler writer;
	private final Present present;
	/** Land around these tiles stays as it is, because a player sleeps there. */
	private Set<Coord> spared = Set.of();
	private boolean frozen;

	Wilds(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	void spare(Set<Coord> tiles, boolean frozen) {
		spared = Set.copyOf(tiles);
		this.frozen = frozen;
	}

	void season(Random dice, Set<Integer> stage) {
		if (frozen) return;
		Set<Coord> settled = settled();
		List<Site> near = stage.stream().map(present::site).filter(Objects::nonNull).toList();
		for (HistoricalFigure beast : writer.loneBeasts()) {
			if (!mayClaim(beast)) continue;
			Site lair = present.site(present.homeOf(beast.id()));
			boolean first = present.landOf(beast.id()).isEmpty();
			double odds = (first ? CLAIMS : WIDENS) * (beast.fields().has(Beasts.WILD) ? 0.5 : 1) * nearness(lair, near);
			if (dice.nextDouble() < odds) claim(beast, lair, settled, dice);
		}
		List<Source> sources = sources();
		for (Source source : sources) {
			if (dice.nextDouble() < CREEPS * nearness(source.at(), near)) blight(source, settled, dice);
		}
		heal(sources, dice);
		tend(sources, dice);
	}

	private static double nearness(Site place, List<Site> stage) {
		return stage.stream().anyMatch(s -> Ambitions.distance(s, place) <= NEAR) ? IN_SIGHT : 1;
	}

	/** Demons have a world of their own. */
	private boolean mayClaim(HistoricalFigure beast) {
		String race = beast.race().toUpperCase(Locale.ROOT);
		return !present.isLord(beast.id()) && !race.startsWith("DEMON");
	}

	/** Tiles where people live or a player sleeps. They keep the wild at bay. */
	private Set<Coord> settled() {
		Set<Coord> settled = new HashSet<>(spared);
		present.sites().stream().filter(s -> present.people(s.id()) > 0).forEach(s -> {
			Site.Bounds b = s.bounds();
			settled.add(s.coord());
			// Their edge often reaches a little into the next tile, which does not count.
			if (b != null) settled.add(new Coord(Math.floorDiv(b.minX() + b.maxX(), 32), Math.floorDiv(b.minY() + b.maxY(), 32)));
		});
		return settled;
	}

	/** True if nobody wants this land to stay as it is, and it is no water. */
	boolean isFree(Coord at) { return free().test(at); }
	/** The same for many tiles. */
	Predicate<Coord> free() {
		Set<Coord> settled = settled();
		return at -> isLand(at) && !settled.contains(at);
	}
	boolean isFrozen() { return frozen; }

	private boolean isLand(Coord at) {
		if (at.x() < 0 || at.y() < 0 || at.x() >= present.scale().widthTiles() || at.y() >= present.scale().heightTiles()) return false;
		WorldTile tile = present.tile(at);
		return !tile.biome().isOcean() && !tile.lake() && !tile.biome().isLake();
	}

	static int distance(Coord a, Coord b) { return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y())); }

	private static Stream<Coord> beside(Coord c) {
		return Stream.of(new Coord(c.x() + 1, c.y()), new Coord(c.x() - 1, c.y()), new Coord(c.x(), c.y() + 1), new Coord(c.x(), c.y() - 1));
	}

	/** The place itself if it is free, or else something beside what there is already. Always in the same order. */
	private static List<Coord> edge(Collection<Coord> has, Coord start) {
		return (has.isEmpty() ? Stream.concat(Stream.of(start), beside(start)) : has.stream().flatMap(Wilds::beside)).distinct()
			.sorted(Comparator.comparingInt((Coord c) -> distance(c, start)).thenComparingInt(Coord::x).thenComparingInt(Coord::y)).toList();
	}

	// --- Beasts -----------------------------------------------------------------------------------------------------

	private void claim(HistoricalFigure beast, Site lair, Set<Coord> settled, Random dice) {
		Set<Coord> has = present.landOf(beast.id());
		if (has.size() >= (beast.fields().has(Beasts.WILD) ? RANGE : REALM)) return;
		List<Coord> free = edge(has, lair.coord()).stream()
			.filter(c -> !has.contains(c) && isLand(c) && !settled.contains(c) && present.claimOf(c) == null && distance(c, lair.coord()) <= ROAM).toList();
		if (free.isEmpty()) return;
		// The lair comes first.
		claim(beast.id(), lair.id(), has.isEmpty() ? free.getFirst() : free.get(dice.nextInt(free.size())));
	}

	void claim(int beast, int lair, Coord tile) {
		writer.happen(LAND_CLAIMED, "hfid", beast, "site_id", lair, "first", present.landOf(beast).isEmpty(), TILE, Wilderness.write(tile));
	}

	// --- Good and evil ----------------------------------------------------------------------------------------------

	/** Necromancers in their towers, and what climbs out of the underworld. */
	List<Source> sources() {
		List<Source> sources = new ArrayList<>();
		for (int id : present.inhabited().stream().sorted().toList()) {
			Site site = present.site(id);
			if (site == null || !site.type().toLowerCase(Locale.ROOT).contains("tower")) continue;
			// One is enough. The others would only do the same.
			present.livingAt(id).stream().sorted().map(present::figure).filter(f -> f != null && !f.fields().all("interaction_knowledge").isEmpty())
				.findFirst().ifPresent(f -> sources.add(new Source(f.id(), site)));
		}
		present.breaches().stream().sorted(Comparator.comparingInt(Breach::lordId)).forEach(b -> {
			Site mouth = present.site(b.siteId());
			if (mouth != null) sources.add(new Source(b.lordId(), mouth));
		});
		return sources;
	}

	private void blight(Source source, Set<Coord> settled, Random dice) {
		Coord start = source.at().coord();
		Set<Coord> evil = new HashSet<>();
		for (int x = start.x() - CREEP; x <= start.x() + CREEP; x++) {
			for (int y = start.y() - CREEP; y <= start.y() + CREEP; y++) {
				Coord c = new Coord(x, y);
				if (isLand(c) && present.tile(c).isEvil()) evil.add(c);
			}
		}
		// It begins at the source, also if there is other evil land around.
		Collection<Coord> from = evil.contains(start) || settled.contains(start) || !isLand(start) ? evil : Set.of();
		List<Coord> free = edge(from, start).stream()
			.filter(c -> isLand(c) && !settled.contains(c) && !present.tile(c).isEvil() && distance(c, start) <= CREEP).toList();
		if (free.isEmpty()) return;
		// What is nearest goes first, more or less.
		blight(source.figure(), source.at().id(), from.isEmpty() ? free.getFirst() : free.get(dice.nextInt(Math.min(4, free.size()))));
	}

	void blight(int figure, int site, Coord tile) {
		writer.happen(LAND_BLIGHTED, "hfid", figure, "site_id", site, "first", present.blightOf(figure).isEmpty(), TILE, Wilderness.write(tile));
	}

	/** Where whoever fed the evil is gone, it dies away from the outside in. */
	private void heal(List<Source> sources, Random dice) {
		for (int figure : present.blighters()) {
			if (sources.stream().anyMatch(s -> s.figure() == figure) || present.isDoom(figure)) continue;
			List<Coord> land = new ArrayList<>(present.blightOf(figure));
			int site = present.blightedFrom(figure);
			Coord start = present.site(site).coord();
			land.sort(Comparator.comparingInt((Coord c) -> -distance(c, start)).thenComparingInt(Coord::x).thenComparingInt(Coord::y));
			int count = Math.max(1, (int) Math.round(land.size() * HEALS));
			List<Object> fields = new ArrayList<>(List.of("hfid", figure, "site_id", site, "cause", "source"));
			land.subList(0, count).forEach(c -> fields.addAll(List.of(TILE, Wilderness.write(c))));
			writer.happen(LAND_HEALED, fields.toArray());
		}
	}

	private void tend(List<Source> sources, Random dice) {
		for (Site retreat : List.copyOf(present.sites())) {
			if (!retreat.type().equalsIgnoreCase("forest retreat") || present.people(retreat.id()) < Present.capacity(retreat) / 3 || dice.nextDouble() >= TENDS) continue;
			Coord home = retreat.coord();
			List<Coord> sick = new ArrayList<>();
			for (int x = home.x() - TENDED; x <= home.x() + TENDED; x++) {
				for (int y = home.y() - TENDED; y <= home.y() + TENDED; y++) {
					Coord c = new Coord(x, y);
					if (isLand(c) && present.tile(c).isEvil() && !spared.contains(c) && sources.stream().noneMatch(s -> distance(s.at().coord(), c) <= CREEP)) sick.add(c);
				}
			}
			sick.stream().min(Comparator.comparingInt((Coord c) -> distance(c, home)).thenComparingInt(Coord::x).thenComparingInt(Coord::y))
				.ifPresent(c -> writer.happen(LAND_HEALED, "hfid", -1, "site_id", retreat.id(), "civ_id", present.holderOf(retreat), "cause", "elves", TILE, Wilderness.write(c)));
		}
	}

	/** A player rid a tile of its evil. It names the nearest place. */
	void cleanse(Coord tile, String player) {
		int site = present.sites().stream().min(Comparator.comparingInt((Site s) -> distance(s.coord(), tile)).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
		writer.happen(LAND_HEALED, "hfid", -1, "site_id", site, "cause", "player", TILE, Wilderness.write(tile), PLAYER, player);
	}
}
