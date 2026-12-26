package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.*;

/**
 * Where people choose to live. A town in peace makes room for more, one that was attacked loses people to safer places,
 * and from a crowded town some set out to found a village of their own.
 */
final class Settlers {
	/** Seasons after which a town feels safe again, and until which people still leave it. */
	private static final int CALM = 6, AFRAID = 6;
	private static final double GROWS = 0.08, LEAVE = 0.12, STARVE = 0.15, FOUNDS = 0.05, WALLS = 0.06;
	/** Seasons that people wait for food before they go. */
	private static final int HOLD_OUT = 2;
	/** A town can make room for half as many people again, in this many steps. */
	private static final int STEPS = 4;
	/** Seasons between two villages of one people. */
	private static final int BETWEEN = 8;
	/** Settlements for each new village that the world has room for. */
	private static final int PER_VILLAGE = 6;
	/** Blocks from the old town to the new village, and between any two places. */
	private static final int NEAREST = 320, FARTHEST = 960, APART = 112;
	private static final int TRIES = 16;
	private static final int FOUNDERS = 3;

	private final Chronicler writer;
	private final Present present;

	Settlers(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	/** One season. @param realms settlements by the civilization that holds them */
	void season(Map<Integer, List<Site>> realms, Land land) {
		realms.forEach((civ, realm) -> {
			List<Site> towns = realm.stream().filter(this::isTown).toList();
			for (Site town : towns) {
				// Somebody may have left for here, or from here, a moment ago.
				if (present.people(town.id()) == 0) continue;
				if (isAfraid(town)) leave(town, towns);
				else if (present.shortages().containsKey(town.id())) starve(town, towns);
				else grow(town);
				wall(town, civ);
			}
			if (land != Land.NONE) found(civ, towns, land);
		});
	}

	/** Players decide about their own places, and bandits build nothing. */
	private boolean isTown(Site site) {
		return !present.isPlayersOwn(site.id()) && !Outlaws.isCamp(site) && Present.capacity(site) > 40;
	}

	private int seasonsSinceTrouble(Site town) {
		return present.troubleOf(town.id()).map(t -> present.seasons() - t.season()).orElse(Integer.MAX_VALUE);
	}

	private boolean isAfraid(Site town) { return seasonsSinceTrouble(town) < AFRAID; }

	private boolean isCrowded(Site town, double share) { return present.people(town.id()) >= present.roomIn(town.id()) * share; }

	/** For how many more people a town builds houses at once. */
	static int step(Site town) { return Present.capacity(town) / (2 * STEPS); }

	/** Some leave for one of these places because of what they have to pay. */
	void flee(Site town, List<Site> to) {
		if (!writer.isSafe(town) && present.people(town.id()) >= Present.capacity(town) / 4) goTo(town, to, "taxes", -1);
	}

	/** Growing harms nobody, so it may also happen while a player is there to watch. */
	private void grow(Site town) {
		int step = step(town);
		if (seasonsSinceTrouble(town) < CALM || !isCrowded(town, 0.7) || present.roomIn(town.id()) + step > Present.capacity(town) * 3 / 2
			|| !writer.chance(hasFood(town) ? 2 * GROWS : GROWS)) return;
		happen(GREW, "site_id", town.id(), "room", step, "came", step * 3 / 4);
	}

	private boolean hasFood(Site town) {
		Plenty plenty = present.plenties().get(town.id());
		return plenty != null && plenty.ware() == Ware.FOOD;
	}

	/** Nobody moves away for want of iron, but they do for want of bread. */
	private void starve(Site town, List<Site> towns) {
		Shortage shortage = present.shortages().get(town.id());
		if (shortage.ware() != Ware.FOOD || present.seasons() - shortage.since() < HOLD_OUT || writer.isSafe(town)
			|| present.people(town.id()) < Present.capacity(town) / 4 || !writer.chance(STARVE)) return;
		goTo(town, towns, SHORTAGE, -1);
	}

	private void leave(Site town, List<Site> towns) {
		int people = present.people(town.id());
		if (writer.isSafe(town) || people < Present.capacity(town) / 4 || !writer.chance(LEAVE)) return;
		Trouble trouble = present.troubleOf(town.id()).orElseThrow();
		// Those who flee from new rulers go to their own people.
		List<Site> safe = !trouble.cause().equals(SEIZED) ? towns
			: present.sites().stream().filter(s -> isTown(s) && present.holderOf(s) == town.civId() && town.civId() >= 0).toList();
		goTo(town, safe, trouble.cause(), trouble.culpritId());
	}

	/** Some of its people go to the nearest of these places where life is better. */
	private void goTo(Site town, List<Site> safe, String cause, int culprit) {
		Site refuge = safe.stream().filter(s -> s.id() != town.id() && present.people(s.id()) > 0 && !isAfraid(s) && !present.shortages().containsKey(s.id()))
			.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, town)).thenComparingInt(Site::id)).orElse(null);
		if (refuge == null) return;
		int gone = Math.max(4, (int) (present.people(town.id()) * (0.1 + 0.15 * writer.random().nextDouble())));
		happen(SHRANK, "site_id", town.id(), "refuge_site_id", refuge.id(), "gone", gone, "cause", cause, "culprit", culprit);
		move(town, refuge.id(), 1);
	}

	/** Those who were attacked and still stand want to be ready next time. So do those who have much to lose. */
	private void wall(Site town, int civ) {
		// Elves live among their trees, and a mountain needs no wall.
		if (present.isWalled(town.id()) || TownPlan.isUnderground(town) || town.type().equalsIgnoreCase("forest retreat")) return;
		boolean attacked = isAfraid(town) && isCrowded(town, 0.5), rich = present.roomIn(town.id()) >= Present.capacity(town) * 5 / 4;
		if ((attacked || rich) && writer.chance(WALLS)) happen(WALLED, "site_id", town.id(), "civ_id", civ, "attacked", attacked);
	}

	private void found(int civ, List<Site> towns, Land land) {
		long settlements = present.sites().stream().filter(this::isTown).count();
		if (present.villages().size() >= Math.max(3, settlements / PER_VILLAGE)
			|| present.villages().values().stream().anyMatch(v -> v.civ() == civ && present.seasons() - v.season() < BETWEEN) || !writer.chance(FOUNDS)) return;
		Site home = writer.any(towns.stream().filter(t -> isCrowded(t, 0.8) && !isAfraid(t)).toList()).orElse(null);
		int[] spot = home == null ? null : spotNear(home, land);
		if (spot == null) return;
		String name = nameFor();
		int id = present.nextSite();
		happen(FOUNDED, "civ_id", civ, "site_civ_id", civ, "site_id", id, "name", name, "kind", kindFor(present.entity(civ).race()),
			"x", spot[0], "z", spot[1], ORIGIN, home.id());
		move(home, id, FOUNDERS);
	}

	/** What Dwarf Fortress calls a small place of this people. */
	private static String kindFor(String race) {
		return switch (race.toUpperCase(Locale.ROOT)) {
			case "DWARF" -> "hillocks";
			case "GOBLIN" -> "dark pits";
			default -> "hamlet";
		};
	}

	private String nameFor() {
		Set<String> taken = new HashSet<>();
		present.sites().forEach(s -> taken.add(s.name().toLowerCase(Locale.ROOT)));
		String name = NameMaker.place(writer.random());
		for (int i = 0; i < 40 && taken.contains(name); i++) name = NameMaker.place(writer.random());
		return name;
	}

	/** Somewhere a player can walk to from the old town, clear of every other place. Null if there is nothing. */
	private int[] spotNear(Site home, Land land) {
		WorldScale scale = present.scale();
		WorldScale.Area from = scale.areaOf(home);
		int half = (from.maxX() - from.minX()) / 2;
		List<WorldScale.Area> others = present.sites().stream().map(scale::areaOf).toList();
		for (int i = 0; i < TRIES; i++) {
			double angle = writer.random().nextDouble() * Math.PI * 2, away = half + NEAREST + writer.random().nextDouble() * (FARTHEST - NEAREST);
			// The middle of a chunk.
			int x = Math.floorDiv((from.minX() + from.maxX()) / 2 + (int) (Math.cos(angle) * away), 16) * 16 + 8;
			int z = Math.floorDiv((from.minZ() + from.maxZ()) / 2 + (int) (Math.sin(angle) * away), 16) * 16 + 8;
			boolean free = others.stream().noneMatch(a -> x > a.minX() - APART && x < a.maxX() + APART && z > a.minZ() - APART && z < a.maxZ() + APART);
			if (free && land.isGood(x, z) && isPeaceful(scale.tileAt(x, z))) return new int[] {x, z};
		}
		return null;
	}

	/** Nobody builds a home where a beast hunts, or where the land has turned evil. */
	private boolean isPeaceful(Coord tile) {
		return tile.x() < 0 || tile.y() < 0 || tile.x() >= present.scale().widthTiles() || tile.y() >= present.scale().heightTiles()
			|| present.claimOf(tile) == null && !present.isBlighted(tile);
	}

	/** Some of those with a name go along. A town keeps at least half of them. */
	private void move(Site from, int to, int most) {
		if (writer.isSafe(from)) return;
		List<HistoricalFigure> able = new ArrayList<>(writer.grown(from.id()).stream()
			.filter(f -> !writer.holdsOffice(f) && !present.mad().containsKey(f.id())).toList());
		Collections.shuffle(able, writer.random());
		int left = Math.min(most, able.size() / 2);
		for (HistoricalFigure figure : able) {
			if (left == 0) return;
			if (present.homeOf(figure.id()) != from.id()) continue;
			List<HistoricalFigure> family = writer.familyOf(figure);
			if (family.isEmpty()) continue;
			family.forEach(f -> writer.happen(MOVED, "hfid", f.id(), "state", "settled", "reason", "none", "site_id", to));
			left--;
		}
	}

	private void happen(String type, Object... fields) { writer.happen(type, fields); }
}
