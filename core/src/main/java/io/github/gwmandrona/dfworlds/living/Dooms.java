package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import java.util.*;
import java.util.function.Predicate;

/**
 * The great threat of a world. It is someone whom history already knows, and it grows from a few bad signs to a war against everyone, unless
 * players and the peoples they bring together stop it. Worlds are not born with one: it only begins while somebody plays.
 *
 * <p>It has dice of its own, so everything else in history goes as it would without it.
 */
final class Dooms {
	/** Seasons of peace at the start of a game, and after a threat is over. */
	private static final int FIRST = 4, AGAIN = 48;
	private static final double BEGINS = 0.35;
	/** What it gains in a season by itself and for each foothold, and what each ally keeps it from. */
	private static final double GROWS = 1.7, HOLD_GIVES = 0.3, ALLY_TAKES = 0.25, TOWN_GIVES = 3;
	private static final double RAZE_TAKES = 4, PACT_TAKES = 2, READY_TAKES = 1, REPEL_TAKES = 1;
	private static final double RAISES = 0.5, STRIKES = 0.3, CREEPS = 0.4, FALLS = 0.12;
	/** Seasons at the last stage before it gets what it wants, and how many before the allies try again. */
	private static final int PATIENCE = 8;
	/** World tiles: how near its seat is to its old home, how far footholds are from a player or from the seat, and how far its host goes. */
	private static final int SEAT = 9, REACH = 9, APART = 3, RAID = 8, CREEP = 2;
	private static final int STEEP = 150;

	private record Candidate(Origin origin, HistoricalFigure figure, int home, int cause, int score) {}

	private final Chronicler writer;
	private final Present present;
	/** How fast it grows, or null if it stands still. */
	private Strength strength;

	Dooms(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	void set(Strength strength) { this.strength = strength; }

	private Doom doom() { return present.doom(); }

	void season(Random dice, Set<Integer> stage) {
		if (strength == null) return;
		if (doom() == null || doom().isOver()) {
			if (present.seasons() >= (doom() == null ? FIRST : present.doomOver() + AGAIN) && dice.nextDouble() < strength.odds(BEGINS)) begin(null, dice);
			return;
		}
		HistoricalFigure foe = present.figure(doom().figure());
		if (doom().origin().isMortal() && !foe.isAlive()) {
			end(Doom.Fate.SLAIN, "");
			return;
		}
		if (doom().march() >= 0 && doom().march() < present.seasons() && battle(dice)) return;
		strike(dice);
		raise(dice, stage);
		creep(dice);
		if (doom().fate() == Doom.Fate.TRIUMPHANT) return;
		power(strength.rate() * Math.max(0.4, GROWS + HOLD_GIVES * doom().standing().size() - ALLY_TAKES * doom().allies().size()));
		if (doom().stage() == Doom.LAST_STAGE && present.seasons() - doom().since() >= PATIENCE && dice.nextDouble() < strength.odds(0.5)) triumph();
	}

	private void power(double more) {
		if (doom().fate() != Doom.Fate.GROWING) return;
		double power = Math.clamp(doom().power() + more, Doom.beginsAt(doom().stage()), 100);
		writer.happen(DOOM_POWER, "power", Math.round(power * 100) / 100.0);
		int stage = Doom.stageAt(power);
		if (stage > doom().stage()) stage(doom().stage() + 1);
	}

	private void stage(int stage) { writer.happen(DOOM_STAGE, and("stage", stage, "site_id", nearestTown(doom().seat()))); }

	/** Everything that an event about it needs to be told. */
	private Object[] and(Object... more) { return Chronicler.and(new Object[] {"title", doom().title(), "origin", doom().origin(), "hfid", doom().figure()}, more); }

	// --- How it begins -----------------------------------------------------------------------------------------------

	/** @param wanted only this kind, or null for any */
	void begin(Origin wanted, Random dice) {
		List<Candidate> all = candidates().stream().filter(c -> wanted == null || c.origin() == wanted).toList();
		if (all.isEmpty()) return;
		// First the kind, or the many gods of some worlds would leave no chance to anyone else.
		List<Origin> origins = all.stream().map(Candidate::origin).distinct().sorted().toList();
		Origin origin = origins.get(dice.nextInt(origins.size()));
		List<Candidate> best = all.stream().filter(c -> c.origin() == origin).sorted(Comparator.comparingInt((Candidate c) -> -c.score()).thenComparingInt(c -> c.figure().id())).limit(5).toList();
		Candidate chosen = best.get(dice.nextInt(best.size()));
		Site home = present.site(chosen.home());
		Coord seat = free(home == null ? null : home.coord(), SEAT, dice, List.of());
		if (seat == null) seat = free(null, 0, dice, List.of());
		if (seat == null) return;
		int memory = memory(chosen, home == null ? seat : home.coord());
		writer.happen(DOOM, Chronicler.and(new Object[] {"origin", origin, "hfid", chosen.figure().id(), "home", chosen.home(), "title", origin.title(dice.nextInt(1000)), CAUSE, chosen.cause(), "memory", memory}, at(seat, dice)));
		stage(1);
	}

	/** Somewhere in the middle of this tile. */
	private Object[] at(Coord tile, Random dice) {
		WorldScale scale = present.scale();
		int half = WorldScale.DEFAULT_BLOCKS_PER_TILE / 2;
		return new Object[] {"x", scale.blockX(tile.x()) + half - 40 + dice.nextInt(81), "z", scale.blockZ(tile.y()) + half - 40 + dice.nextInt(81)};
	}

	/** Where it happened, if somebody lives there, or else the nearest town. */
	private int memory(Candidate of, Coord near) {
		int site = writer.history().world().events().stream().filter(e -> e.id() == of.cause()).mapToInt(e -> History.id(e, History.SITE)).findFirst().orElse(-1);
		return towns().stream().filter(s -> s.id() == site).findFirst().or(() -> towns().stream().min(Comparator.comparingInt((Site s) -> Wilds.distance(s.coord(), near)).thenComparingInt(Site::id)))
			.map(Site::id).orElse(-1);
	}

	private List<Candidate> candidates() {
		History history = writer.history();
		List<Candidate> all = new ArrayList<>();
		Map<Integer, HistoricalEvent> deaths = new HashMap<>();
		history.world().events().stream().filter(e -> e.type().equals(DIED)).forEach(e -> deaths.put(History.id(e, "hfid", "victim_hf"), e));
		for (HistoricalFigure known : history.world().figures()) {
			HistoricalFigure f = present.figure(known.id());
			if (f == null || f.force() || present.wasDoom(f.id()) || f.fields().has(Legend.HERO) || writer.shield().figures().contains(f.id()) || present.isLord(f.id()) || present.plotOf(f.id()).isPresent()) continue;
			List<HistoricalEvent> kills = history.killsBy(f.id());
			int home = present.homeOf(f.id()), last = kills.isEmpty() ? -1 : kills.getLast().id();
			if (f.deity()) {
				all.add(new Candidate(Origin.GOD, f, -1, -1, 5));
			} else if (!f.isAlive()) {
				HistoricalEvent death = deaths.get(f.id());
				Site lost = ruledRuin(history, f);
				if (death != null && lost != null && !Beasts.isBeast(f)) all.add(new Candidate(Origin.KING, f, lost.id(), death.id(), 5 + kills.size() + (History.id(death, "slayer_hfid", "slayer_hf") >= 0 ? 10 : 0)));
			} else if (Demons.isDemon(f.race())) {
				all.add(new Candidate(Origin.DEMON, f, home, last, 5 + kills.size()));
			} else if (!f.fields().all("interaction_knowledge").isEmpty()) {
				all.add(new Candidate(Origin.SORCERER, f, home, last, 5 + kills.size()));
			} else if (Beasts.isBeast(f) && !f.fields().has(Beasts.WILD) && !Beasts.isGuardian(f) && !Nightfolk.isTroll(history.world(), f) && !f.race().toLowerCase(Locale.ROOT).startsWith("were")) {
				all.add(new Candidate(Origin.BEAST, f, home, last, 5 + 2 * kills.size()));
			}
		}
		return all;
	}

	/** A ruin of the people whom someone ruled, or null. */
	private Site ruledRuin(History history, HistoricalFigure dead) {
		for (HistoricalFigure.EntityLink link : dead.entityLinks()) {
			if (!history.hasRuled(dead.id(), link.entityId())) continue;
			int civ = present.civilizationOf(link.entityId());
			for (Site site : present.sites()) {
				if ((site.civId() == civ || site.civId() == link.entityId()) && present.people(site.id()) == 0 && SiteFate.of(history, site).kind().ruined()) return site;
			}
		}
		return null;
	}

	private List<Site> towns() { return present.sites().stream().filter(s -> present.holderOf(s) >= 0).toList(); }

	private Coord tileOf(Doom.Spot spot) { return present.scale().tileAt(spot.x(), spot.z()); }

	private int nearestTown(Doom.Spot spot) {
		return towns().stream().min(Comparator.comparingInt((Site s) -> Wilds.distance(s.coord(), tileOf(spot))).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
	}

	/**
	 * Dry land where nobody lives, or null.
	 *
	 * @param near  not farther from here than {@code reach}, or null for anywhere
	 * @param apart what it must not be close to
	 */
	private Coord free(Coord near, int reach, Random dice, List<Coord> apart) {
		// Some worlds are full of towns. Then it has to do with less room.
		for (int room = 2; room >= 0; room--) {
			Coord found = free(near, reach, dice, apart, room);
			if (found != null) return found;
		}
		return null;
	}

	private Coord free(Coord near, int reach, Random dice, List<Coord> apart, int most) {
		WorldScale scale = present.scale();
		Set<Coord> taken = new HashSet<>();
		for (Site site : present.sites()) {
			int room = present.people(site.id()) > 0 || present.isPlayersOwn(site.id()) ? most : Math.min(1, most);
			for (int dx = -room; dx <= room; dx++) for (int dz = -room; dz <= room; dz++) taken.add(new Coord(site.coord().x() + dx, site.coord().y() + dz));
		}
		List<Coord> good = new ArrayList<>();
		Predicate<Coord> free = writer.wilds().free();
		for (int x = 1; x < scale.widthTiles() - 1; x++) {
			for (int y = 1; y < scale.heightTiles() - 1; y++) {
				Coord c = new Coord(x, y);
				if (near != null && Wilds.distance(near, c) > reach || taken.contains(c) || apart.stream().anyMatch(a -> Wilds.distance(a, c) < APART) || !free.test(c) || present.tile(c).river() || present.tile(c).elevation() >= STEEP) continue;
				good.add(c);
			}
		}
		return good.isEmpty() ? null : good.get(dice.nextInt(good.size()));
	}

	// --- What it does ------------------------------------------------------------------------------------------------

	private List<Coord> places() {
		List<Coord> all = new ArrayList<>(doom().holds().stream().map(h -> tileOf(h.at())).toList());
		all.add(tileOf(doom().seat()));
		return all;
	}

	private void raise(Random dice, Set<Integer> stage) {
		if (doom().standing().size() >= doom().mostHolds() || dice.nextDouble() >= strength.odds(RAISES)) return;
		// Players should come across them, but it does not follow them around the world.
		List<Coord> near = stage.stream().sorted().map(present::site).filter(Objects::nonNull).map(Site::coord).filter(c -> Wilds.distance(c, tileOf(doom().seat())) <= 2 * REACH).toList();
		Coord around = near.isEmpty() || dice.nextDouble() < 0.4 ? tileOf(doom().seat()) : near.get(dice.nextInt(near.size()));
		raise(free(around, REACH, dice, places()), dice);
	}

	private void raise(Coord tile, Random dice) {
		if (tile == null) return;
		Object[] at = at(tile, dice);
		writer.happen(DOOM_HOLD, Chronicler.and(and("site_id", nearestTown(new Doom.Spot((int) at[1], (int) at[3]))), at));
		blight(tile, tile);
	}

	private void blight(Coord middle, Coord tile) {
		if (writer.wilds().isFrozen() || present.tile(tile).isEvil() || !writer.wilds().isFree(tile)) return;
		int site = present.sites().stream().min(Comparator.comparingInt((Site s) -> Wilds.distance(s.coord(), middle)).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
		if (site >= 0) writer.happen(LAND_BLIGHTED, "hfid", doom().figure(), "site_id", site, "first", false, TILE, Wilderness.write(tile), "doom", doom().title());
	}

	private void creep(Random dice) {
		List<Coord> sources = new ArrayList<>(doom().standing().stream().map(h -> tileOf(h.at())).toList());
		if (doom().stage() >= 2) sources.add(tileOf(doom().seat()));
		for (Coord source : sources) {
			if (dice.nextDouble() < strength.odds(CREEPS)) blight(source, new Coord(source.x() + dice.nextInt(2 * CREEP + 1) - CREEP, source.y() + dice.nextInt(2 * CREEP + 1) - CREEP));
		}
	}

	/** Its host falls upon a town where no player is. Where one is, the game sends a herald instead. */
	private void strike(Random dice) {
		if (doom().stage() < 3 || dice.nextDouble() >= strength.odds(STRIKES + 0.15 * (doom().stage() - 3))) return;
		List<Coord> from = new ArrayList<>(doom().standing().stream().map(h -> tileOf(h.at())).toList());
		from.add(tileOf(doom().seat()));
		List<Site> near = towns().stream().filter(s -> !writer.isSafe(s) && !present.isPlayersOwn(s.id()) && from.stream().anyMatch(c -> Wilds.distance(c, s.coord()) <= RAID)).toList();
		if (near.isEmpty()) return;
		Site town = near.get(dice.nextInt(near.size()));
		boolean ready = doom().ready().contains(town.id()), ally = doom().allies().contains(present.holderOf(town));
		int lost = (int) (present.people(town.id()) * 0.03 * doom().stage() * (ready ? 0.4 : 1));
		writer.happen(DOOM_RAID, and("site_id", town.id(), "lost", lost, "held", ready));
		if (!ready && doom().stage() >= 4 && dice.nextDouble() < strength.odds(FALLS) * (doom().stage() - 3) * (ally ? 0.5 : 1)) fall(town);
	}

	/** A town is lost, unless it is the last one of its people. */
	private boolean fall(Site town) {
		int holder = present.holderOf(town);
		List<Site> realm = writer.realms().getOrDefault(holder, List.of());
		if (!writer.hasHomesLeft(realm)) return false;
		writer.happen(BEAST_DESTROYED, "attacker_hfid", doom().figure(), "defender_civ_id", holder, "site_id", town.id(), "refuge_site_id", writer.refuge(realm, town));
		power(TOWN_GIVES);
		return true;
	}

	private void triumph() {
		Site greatest = towns().stream().filter(s -> !writer.isSafe(s) && !present.isPlayersOwn(s.id()) && writer.hasHomesLeft(writer.realms().getOrDefault(present.holderOf(s), List.of())))
			.max(Comparator.comparingInt((Site s) -> present.people(s.id())).thenComparingInt(Site::id)).orElse(null);
		if (greatest != null) fall(greatest);
		writer.happen(DOOM_WON, and("site_id", greatest == null ? nearestTown(doom().seat()) : greatest.id()));
	}

	/** The allies reach its seat. True if that was the end of it. */
	private boolean battle(Random dice) {
		if (dice.nextDouble() < doom().odds()) {
			end(Doom.Fate.BROKEN, doom().caller());
			return true;
		}
		int site = nearestTown(doom().seat());
		writer.happen(DOOM_BEATEN, and("site_id", site));
		for (int ally : doom().allies().stream().sorted().toList()) {
			towns().stream().filter(s -> present.holderOf(s) == ally && !writer.isSafe(s)).max(Comparator.comparingInt((Site s) -> present.people(s.id())).thenComparingInt(Site::id))
				.ifPresent(s -> writer.happen(DOOM_LOST, "site_id", s.id(), "lost", present.people(s.id()) / 10));
		}
		return false;
	}

	private void end(Doom.Fate how, String player) {
		Doom was = doom();
		HistoricalFigure foe = present.figure(was.figure());
		if (was.origin().isMortal() && foe.isAlive() && (how == Doom.Fate.SLAIN || how == Doom.Fate.BROKEN)) {
			Object[] fields = {"hfid", was.figure(), "slayer_hfid", -1, CAUSE, "struck", "site_id", nearestTown(was.seat())};
			writer.happen(DIED, player.isEmpty() || how == Doom.Fate.BROKEN ? fields : Chronicler.and(fields, PLAYER, player));
		}
		Object[] fields = and("how", how, "site_id", nearestTown(was.seat()));
		writer.happen(DOOM_OVER, player.isEmpty() ? fields : Chronicler.and(fields, PLAYER, player));
		// Whoever found peace goes home.
		if (how == Doom.Fate.APPEASED && was.origin().isMortal() && present.site(was.home()) != null) writer.happen(MOVED, "hfid", was.figure(), "state", "settled", "reason", "lair", "site_id", was.home());
	}

	// --- What players do ---------------------------------------------------------------------------------------------

	/** Nothing happens if it makes no sense any more. */
	void act(String hero, Defiance act) {
		if (doom() == null || doom().isOver()) return;
		int target = act.target();
		switch (act.kind()) {
			case RAZE -> doom().standing().stream().filter(h -> h.id() == target).findFirst().ifPresent(hold -> {
				Coord middle = tileOf(hold.at());
				writer.happen(DOOM_RAZED, and("hold", hold.id(), "site_id", nearestTown(hold.at()), PLAYER, hero));
				List<Coord> others = new ArrayList<>(doom().standing().stream().map(h -> tileOf(h.at())).toList());
				others.add(tileOf(doom().seat()));
				List<Object> healed = new ArrayList<>();
				present.blightOf(doom().figure()).stream().filter(c -> Wilds.distance(c, middle) <= CREEP && others.stream().noneMatch(o -> Wilds.distance(c, o) <= CREEP)).sorted(Comparator.comparingInt(Coord::x).thenComparingInt(Coord::y))
					.forEach(c -> healed.addAll(List.of(TILE, Wilderness.write(c))));
				if (!healed.isEmpty()) writer.happen(LAND_HEALED, Chronicler.and(new Object[] {"hfid", -1, "site_id", nearestTown(hold.at()), CAUSE, "player", PLAYER, hero}, healed.toArray()));
				power(-RAZE_TAKES);
			});
			case PACT -> {
				Site town = towns().stream().filter(s -> present.holderOf(s) == target).min(Comparator.comparingInt(Site::id)).orElse(null);
				if (town == null || doom().allies().contains(target)) return;
				writer.happen(DOOM_PACT, and("civ_id", target, "site_id", town.id(), PLAYER, hero));
				// Whoever stands together against it has no time for each other.
				for (EventCollection war : List.copyOf(present.wars())) {
					if (doom().allies().contains(war.aggressorId()) && doom().allies().contains(war.defenderId())) writer.happen(PEACE, "source", war.defenderId(), "destination", war.aggressorId(), "site_id", town.id());
				}
				power(-PACT_TAKES);
			}
			case READY -> {
				if (present.people(target) == 0 || doom().ready().contains(target)) return;
				writer.happen(DOOM_READY, and("site_id", target, PLAYER, hero));
				power(-READY_TAKES);
			}
			case REPEL -> {
				writer.happen(DOOM_REPELLED, and("site_id", target, PLAYER, hero));
				power(-REPEL_TAKES);
			}
			case MARCH -> {
				if (mayMarch()) writer.happen(DOOM_MARCH, and("site_id", nearestTown(doom().seat()), PLAYER, hero));
			}
			case SLAY -> end(Doom.Fate.SLAIN, hero);
			case BIND -> end(Doom.Fate.BOUND, hero);
			case APPEASE -> end(Doom.Fate.APPEASED, hero);
		}
	}

	private boolean mayMarch() { return doom().march() < 0 && doom().stage() >= 2 && doom().allies().size() >= Doom.alliesNeeded(writer.realms().size()); }

	/** For trying it out. @param stage where it should stand, at least */
	void hurry(int stage) {
		while (doom() != null && !doom().isOver() && doom().stage() < Math.min(stage, Doom.LAST_STAGE)) stage(doom().stage() + 1);
	}

	/** For trying it out. A foothold rises on free land near this tile. */
	void raiseAt(Coord tile, Random dice) {
		if (doom() != null && !doom().isOver()) raise(free(tile, 4, dice, List.of(tileOf(doom().seat()))), dice);
	}
}
