package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * How the wild lands differ from the export, by world tile.
 *
 * @param claims the beast that hunts on a tile, and its lair
 * @param evil   tiles that are evil now and were not, or the other way round
 */
public record Wilderness(Map<Coord, Claim> claims, Map<Coord, Boolean> evil) {
	public static final Wilderness UNCHANGED = new Wilderness(Map.of(), Map.of());

	public record Claim(int beast, int lair) {
	}

	public Wilderness {
		claims = Map.copyOf(claims);
		evil = Map.copyOf(evil);
	}

	public Optional<Claim> claimOf(Coord tile) { return Optional.ofNullable(claims.get(tile)); }

	public boolean isUnchanged() { return claims.isEmpty() && evil.isEmpty(); }

	/** The same without the land of beasts that are dead already, although history has yet to hear of it. */
	public Wilderness without(Set<Integer> beasts) {
		if (claims.values().stream().noneMatch(c -> beasts.contains(c.beast()))) return this;
		return new Wilderness(claims.entrySet().stream().filter(e -> !beasts.contains(e.getValue().beast()))
			.collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)), evil);
	}

	/** The tiles an event is about. */
	public static List<Coord> tilesOf(HistoricalEvent event) {
		return event.fields().all(Events.TILE).stream().map(Wilderness::read).toList();
	}

	static String write(Coord tile) { return tile.x() + ":" + tile.y(); }

	private static Coord read(String tile) {
		int colon = tile.indexOf(':');
		return new Coord(Integer.parseInt(tile.substring(0, colon)), Integer.parseInt(tile.substring(colon + 1)));
	}

	/** The last thing that happened to each tile, out of everything since the export. */
	public static Map<Coord, HistoricalEvent> causes(List<HistoricalEvent> since) {
		Map<Coord, HistoricalEvent> last = new HashMap<>();
		since.stream().filter(e -> e.isType(Events.LAND_CLAIMED) || e.isType(Events.LAND_BLIGHTED) || e.isType(Events.LAND_HEALED))
			.forEach(e -> tilesOf(e).forEach(tile -> last.put(tile, e)));
		return last;
	}

	/** Whoever keeps a blighted tile evil, or -1. */
	public static int culpritOf(HistoricalEvent event) { return event.isType(Events.LAND_BLIGHTED) ? History.id(event, "hfid") : -1; }
}
