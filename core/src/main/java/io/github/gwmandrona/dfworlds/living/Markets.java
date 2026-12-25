package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.season.Climate;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.*;

/**
 * What towns have too little or too much of. Worked out once a season from what happened to them: a harvest, bandits on the
 * road, a mine that fell in, burned or plundered stores. Growth, wars and people who leave follow from it.
 */
final class Markets {
	/** Farms this many world tiles apart share their weather. */
	private static final int WEATHER = Climate.WEATHER;
	private static final double BAD_YEAR = 0.1, GOOD_YEAR = 0.15, FAILS = 0.5, THRIVES = 0.5;
	private static final double DEEP_MINE_FALLS = 0.015, TOWN_MINE_FALLS = 0.006, RICH_VEIN = 0.015;
	/** Chance that camps cut a road, and how far from the camp, in world tiles. */
	private static final double CUTS_ROAD = 0.02;
	private static final int ROAD = 6;
	/** How far metal is carried, and to how many towns that depend on it. */
	private static final int SUPPLIES = 12, CUSTOMERS = 2;
	/** After this many seasons, traders from afar begin to help out. */
	private static final int PATIENCE = 2;
	private static final double TRADERS_COME = 0.3;
	private static final int PLENTY_LASTS = 4;

	private final Chronicler writer;
	private final Present present;
	/** Chance that a hard winter eats up what a town has put by. */
	private static final double RUNS_OUT = 0.25;
	private boolean on = true, winters = true;

	Markets(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	void turn(boolean on) { this.on = on; }

	/** @param on false if every winter is a mild one */
	void winters(boolean on) { winters = on; }

	/** One season. */
	void season() {
		if (!on) {
			if (!present.shortages().isEmpty() || !present.plenties().isEmpty()) writer.happen(MARKETS_OFF);
			return;
		}
		for (Shortage shortage : List.copyOf(present.shortages().values())) end(shortage);
		List<Site> towns = present.sites().stream().filter(this::trades).toList();
		if (Season.of(present.season()) == Season.AUTUMN) {
			harvest(towns);
			if (winters) freeze(towns);
		}
		for (Site town : towns) mine(town, towns);
		for (Site camp : present.sites()) {
			if (Outlaws.isCamp(camp) && writer.chance(CUTS_ROAD)) cut(camp, towns);
		}
	}

	/** Players look after their own places. Goblins and kobolds live on what they steal. */
	boolean trades(Site site) {
		if (Present.capacity(site) <= 40 || present.isPlayersOwn(site.id()) || Outlaws.isCamp(site)) return false;
		int holder = present.holderOf(site);
		return holder >= 0 && !List.of("GOBLIN", "KOBOLD").contains(raceOf(holder));
	}

	private String raceOf(int civ) { return present.entity(civ).race().toUpperCase(Locale.ROOT); }

	private boolean isElven(Site town) { return raceOf(present.holderOf(town)).equals("ELF"); }

	private boolean isShort(Site town) { return present.shortages().containsKey(town.id()); }

	/** Whoever lives inside a mountain grows mushrooms, whatever the weather. */
	private void harvest(List<Site> towns) {
		Map<Coord, Double> skies = new HashMap<>();
		for (Site town : towns) {
			if (TownPlan.isUnderground(town)) continue;
			double sky = skies.computeIfAbsent(new Coord(town.coord().x() / WEATHER, town.coord().y() / WEATHER), k -> writer.random().nextDouble());
			Shortage now = present.shortages().get(town.id());
			if (sky < BAD_YEAR) {
				if (now == null && writer.chance(FAILS)) begin(town, Ware.FOOD, Cause.HARVEST, -1, -1);
				continue;
			}
			if (now != null) {
				// Food grows again, whatever became of the old stores.
				if (now.ware() == Ware.FOOD && now.cause() != Cause.ROAD && !isPromised(now)) relieve(now, "harvest", "");
			} else if (sky > 1 - GOOD_YEAR && writer.chance(THRIVES)) {
				writer.happen(PLENTY, "site_id", town.id(), "ware", Ware.FOOD, "seasons", PLENTY_LASTS);
			}
		}
	}

	/** At the end of autumn, so that towns are in need all through a hard winter. Whoever had a good harvest gets through one. */
	private void freeze(List<Site> towns) {
		// Its own dice, so that the rest of history stays the same without hard winters.
		Random dice = new Random(writer.seed() * 41 + present.seasons());
		for (Site town : towns) {
			boolean unlucky = dice.nextDouble() < RUNS_OUT;
			if (!unlucky || isShort(town) || TownPlan.isUnderground(town) || present.plenties().containsKey(town.id())) continue;
			Coord at = town.coord();
			if (!Climate.isWarm(present.tile(at).biome()) && Climate.isHard(writer.seed(), present.year(), at.x(), at.y())) begin(town, Ware.FOOD, Cause.WINTER, -1, -1);
		}
	}

	private void mine(Site town, List<Site> towns) {
		boolean deep = TownPlan.isUnderground(town) || town.type().equalsIgnoreCase("hillocks");
		if (!deep && (Present.capacity(town) < 400 || isElven(town)) || isShort(town)) return;
		if (writer.chance(deep ? DEEP_MINE_FALLS : TOWN_MINE_FALLS)) {
			collapse(town, towns);
		} else if (!present.plenties().containsKey(town.id()) && writer.chance(RICH_VEIN)) {
			writer.happen(PLENTY, "site_id", town.id(), "ware", Ware.METAL, "seasons", PLENTY_LASTS);
		}
	}

	private void collapse(Site mine, List<Site> towns) {
		begin(mine, Ware.METAL, Cause.MINE, mine.id(), -1);
		int holder = present.holderOf(mine);
		towns.stream().filter(t -> t.id() != mine.id() && present.holderOf(t) == holder && !isShort(t) && !isElven(t) && Ambitions.distance(t, mine) <= SUPPLIES)
			.sorted(nearest(mine)).limit(CUSTOMERS).toList().forEach(t -> {
				if (writer.chance(0.5)) begin(t, Ware.METAL, Cause.MINE, mine.id(), -1);
			});
	}

	private static Comparator<Site> nearest(Site to) {
		return Comparator.comparingInt((Site s) -> Ambitions.distance(s, to)).thenComparingInt(Site::id);
	}

	/** The gang of this camp lets no trader through to the nearest town. */
	private void cut(Site camp, List<Site> towns) {
		HistoricalFigure chief = Outlaws.chiefOf(writer.history(), camp).orElse(null);
		if (chief == null || !leads(chief.id(), camp.id()) || present.shortages().values().stream().anyMatch(s -> s.chief() == chief.id())) return;
		towns.stream().filter(t -> !isElven(t) && Ambitions.distance(t, camp) <= ROAD).min(nearest(camp)).filter(t -> !isShort(t)).ifPresent(t -> block(t, camp.id(), chief.id()));
	}

	private boolean leads(int chief, int camp) {
		HistoricalFigure figure = present.figure(chief);
		return figure != null && figure.isAlive() && present.homeOf(chief) == camp;
	}

	/** A mountain lives on what others grow, and farmers have no metal of their own. */
	private void block(Site town, int camp, int chief) {
		begin(town, TownPlan.isUnderground(town) ? Ware.FOOD : Ware.METAL, Cause.ROAD, camp, chief);
	}

	/** Someone promised to help this town, so chance does not do it for them. */
	private boolean isPromised(Shortage shortage) { return writer.shield().sites().contains(shortage.siteId()); }

	private void end(Shortage shortage) {
		if (!present.shortages().containsKey(shortage.siteId())) return;
		Site town = present.site(shortage.siteId());
		if (!trades(town)) return;
		if (shortage.cause() == Cause.WINTER && Season.of(present.season()) == Season.WINTER && !isPromised(shortage)) relieve(shortage, "thaw", "");
		else if (shortage.hasCamp() && !leads(shortage.chief(), shortage.culprit())) relieve(shortage, "road", "");
		else if (!isPromised(shortage) && present.seasons() - shortage.since() >= PATIENCE && writer.chance(TRADERS_COME)) {
			relieve(shortage, shortage.isOwnMine() ? "mine" : "traders", "");
		}
	}

	// --- What else happens to a town -------------------------------------------------------------------------------------

	private void begin(Site town, Ware ware, Cause cause, int culprit, int chief) {
		int people = present.people(town.id());
		int need = ware == Ware.FOOD ? Math.clamp(people, 80, 320) : 2 * Math.clamp(people / 6, 12, 48);
		writer.happen(SHORTAGE, "site_id", town.id(), "ware", ware, CAUSE, cause, "culprit", culprit, "chief_hfid", chief, "need", need);
	}

	/** Its stores are gone. */
	void empty(Site town, Cause cause, int culprit) {
		if (on && trades(town) && !isShort(town)) begin(town, Ware.FOOD, cause, culprit, -1);
	}

	/** An army carries home what it took, if someone there needs it. */
	void bringHome(int civ, Site from) {
		present.shortages().values().stream().filter(s -> s.ware() == Ware.FOOD && present.holderOf(present.site(s.siteId())) == civ && !isPromised(s))
			.min(Comparator.comparing((Shortage s) -> present.site(s.siteId()), nearest(from))).ifPresent(s -> relieve(s, "spoils", ""));
	}

	/** A caravan did not come through. A town can do without one, but not without two in a year. */
	void miss(Site town, int camp) {
		if (!on || !trades(town) || isShort(town)) return;
		boolean again = present.told().stream().filter(e -> e.isType(CARAVAN_LOST) && e.year() >= present.year() - 1 && e.fields().getInt("site_id") == town.id()).count() > 1;
		if (!again && !writer.chance(0.35)) return;
		Site den = present.site(camp);
		int chief = den == null ? -1 : Outlaws.chiefOf(writer.history(), den).map(HistoricalFigure::id).filter(c -> leads(c, camp)).orElse(-1);
		block(town, chief < 0 ? -1 : camp, chief);
	}

	/** @param how what ended it, as {@link Events#RELIEVED} describes it */
	void relieve(Shortage shortage, String how, String player) {
		Object[] fields = {"site_id", shortage.siteId(), "ware", shortage.ware(), CAUSE, shortage.cause(), "how", how};
		writer.happen(RELIEVED, player.isEmpty() ? fields : Chronicler.and(fields, PLAYER, player));
		if (!shortage.isOwnMine()) return;
		// If the mine is open again, so are the ways that lead from it. If only the town got metal, the others still wait.
		if (how.equals("mine")) {
			present.shortages().values().stream().filter(s -> s.cause() == Cause.MINE && s.culprit() == shortage.siteId()).toList()
				.forEach(s -> relieve(s, "mine", player));
		}
	}

	/** Some of what a town lacks arrives there. */
	void supply(Shortage shortage, int amount, String how, String player) {
		if (amount <= 0) return;
		writer.happen(SUPPLIED, "site_id", shortage.siteId(), "amount", amount);
		if (present.shortages().get(shortage.siteId()).left() == 0) relieve(shortage, how, player);
	}

	/** For trying it out. Bandits cut the road if there are any, or the harvest fails or a mine falls in. */
	void test(Site town, Ware ware) {
		if (!trades(town) || isShort(town)) return;
		Site camp = present.sites().stream().filter(Outlaws::isCamp).filter(c -> Ambitions.distance(c, town) <= ROAD
			&& Outlaws.chiefOf(writer.history(), c).filter(f -> leads(f.id(), c.id())).isPresent()).min(nearest(town)).orElse(null);
		if (ware == Ware.FOOD && !TownPlan.isUnderground(town)) begin(town, ware, Cause.HARVEST, -1, -1);
		else if (camp != null) begin(town, ware, Cause.ROAD, camp.id(), Outlaws.chiefOf(writer.history(), camp).orElseThrow().id());
		else if (ware == Ware.METAL) begin(town, ware, Cause.MINE, town.id(), -1);
		else begin(town, ware, Cause.FIRE, -1, -1);
	}
}
