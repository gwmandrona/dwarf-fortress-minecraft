package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.market.Shortage;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import java.util.*;
import java.util.stream.Collectors;

/**
 * How faiths rise, spread and fight. Misfortune makes prophets, prophets win over towns, rulers take up the faith of their people or drive
 * it out, and whoever is driven out finds friends who go to war for it. In the dark, some feed a beast so that it leaves them alone.
 */
final class Preachers {
	/** World tiles that a prophet walks at once, that a faith spreads on its own, and that a beast is feared from. */
	private static final int WALK = 12, NEIGHBOURS = 8, FEAR = 12;
	private static final double RISES = 0.22, MOVES_ON = 0.25, CONVERTS = 0.12, PERSECUTES = 0.045, MARTYRS = 0.04, SHARES = 0.25;
	private static final double AVENGES = 0.12, ZEAL = 0.006, FOLLOWS = 0.35;
	private static final double CULTS = 0.09, SACRIFICES = 0.16, SLIPS = 0.03, REVENGE = 0.5;
	/** Percent of a town that a faith needs, and by how much it must lead, before it gets the temple. */
	private static final int TEMPLE = 45, LEAD = 5;
	/** Between these a faith is large enough to be feared, and small enough to be driven out. */
	private static final int FEARED = 12, SAFE = 60;
	/** Nobody can stop a cult that has so many percent of a town. */
	private static final int CULT_WINS = 50;
	private static final int FEWEST_FOR_CULT = 20;
	/** Seasons after which a prophet may settle, or give up. */
	private static final int LONG_ROAD = 12, PATIENCE = 8;
	/** Towns that must have taken up a faith before one of them is holy. */
	private static final int SEAT = 3;
	/** Seasons that a ruler keeps the promise to leave the faithful alone. */
	private static final int PROMISE = 12;

	private static final List<String> GROUPS = List.of("fellowship", "communion", "creed", "order", "faith", "doctrine", "sect");
	private static final List<String> HIDDEN_GROUPS = List.of("coven", "cult", "circle");
	private static final Map<Domain, List<String>> THINGS = Map.ofEntries(Map.entry(Domain.WAR, List.of("spears", "banners", "scars", "iron")),
		Map.entry(Domain.EARTH, List.of("stone", "anvils", "the deep vein", "salt")), Map.entry(Domain.NATURE, List.of("seeds", "roots", "the full barn", "green boughs")),
		Map.entry(Domain.SEA, List.of("tides", "rain", "the long river", "nets")), Map.entry(Domain.FIRE, List.of("embers", "dawn", "the last lamp", "ash")),
		Map.entry(Domain.DARKNESS, List.of("graves", "the hollow moon", "whispers", "dusk")), Map.entry(Domain.SKY, List.of("storms", "feathers", "the high wind", "roads")),
		Map.entry(Domain.MERCY, List.of("open hands", "oaths", "the shared table", "white cloth")), Map.entry(Domain.FORTUNE, List.of("masks", "songs", "the fair wager", "gold")));

	private final Chronicler writer;
	private final Present present;
	private final Beliefs beliefs;
	private boolean on = true;
	private Strength cults = Strength.USUAL;

	Preachers(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
		beliefs = present.beliefs();
	}

	/** @param cults how busy cults are, or null for never */
	void set(boolean on, Strength cults) {
		this.on = on;
		this.cults = cults;
	}

	/** @param stage settlements near players, where more happens than elsewhere */
	void season(Set<Integer> stage) {
		if (!on) return;
		List<Site> towns = towns();
		if (towns.isEmpty()) return;
		Set<Integer> still = still();
		for (Faiths.Prophet prophet : List.copyOf(beliefs.prophets())) preach(prophet, towns, still, stage);
		if (beliefs.prophets().size() < 2 + towns.size() / 40 && writer.chance(RISES)) rise(towns, still, stage);
		talk(towns, still);
		if (cults != null) feed(towns, still, stage);
		temples(still);
		rulers();
		persecute(still);
		holyWars();
		share(towns);
		forget();
	}

	/** Where people live who listen to preachers. */
	private List<Site> towns() {
		return present.sites().stream().filter(s -> present.holderOf(s) >= 0 && !Outlaws.isCamp(s)).toList();
	}

	/** A trail to a villain can lead over the god that somebody prays to, so nobody around a plot changes their mind. */
	private Set<Integer> still() {
		Set<Integer> still = new HashSet<>();
		for (var plot : present.plots()) {
			still.add(present.homeOf(plot.villain()));
			plot.agents().forEach(a -> still.add(present.homeOf(a.figure())));
		}
		return still;
	}

	private boolean isTroubled(int site) {
		return present.shortages().containsKey(site) || present.troubleOf(site).filter(t -> present.seasons() - t.season() <= 4).isPresent();
	}

	private int lands(int creed) { return (int) present.sites().stream().filter(s -> beliefs.of(s.id()).temple() == creed).count(); }

	private int roll(int least, int more) { return least + writer.random().nextInt(more); }

	private void believe(int site, int creed, int by, int preacher) {
		if (by != 0) writer.happen(BELIEF, "site_id", site, CREED, creed, "by", by, "hfid", preacher);
	}

	// --- Prophets ----------------------------------------------------------------------------------------------------

	private void preach(Faiths.Prophet prophet, List<Site> towns, Set<Integer> still, Set<Integer> stage) {
		Creed creed = beliefs.creed(prophet.creed());
		Site town = present.site(prophet.site());
		HistoricalFigure who = present.figure(prophet.figure());
		boolean held = who == null || writer.isHeldBack(who);
		if (town != null && present.holderOf(town) >= 0) {
			Following here = beliefs.of(town.id());
			Creed before = beliefs.creed(here.temple());
			double gain = roll(5, 10) * creed.tenet().spread();
			if (before != null && before.id() != creed.id() && before.tenet() == Tenet.HEARTH) gain *= 0.5;
			if (present.holderOf(town) != creed.civ()) gain *= 0.6;
			if (isTroubled(town.id())) gain *= 1.5;
			if (here.of(creed.id()) >= SAFE) gain *= 0.4;
			if (!still.contains(town.id())) believe(town.id(), creed.id(), (int) Math.round(gain), prophet.figure());
			int civ = present.holderOf(town), state = beliefs.stateOf(civ);
			Creed law = beliefs.creed(state);
			if (!held && !writer.shield().figures().contains(who.id()) && law != null && state != creed.id() && here.of(creed.id()) < SAFE && !writer.isSafe(town) && !beliefs.isSpared(town.id())
				&& writer.chance(MARTYRS * law.tenet().intolerance())) {
				writer.happen(DIED, "hfid", prophet.figure(), "slayer_hfid", -1, "slayer_race", "", "cause", MARTYRED, "site_id", town.id(), "civ_id", civ, CREED, creed.id());
				return;
			}
		}
		int time = present.seasons() - prophet.begun(), lands = lands(creed.id());
		if (held) return;
		if (time >= LONG_ROAD && lands >= SEAT && writer.chance(0.25)) {
			// A holy town is one where nearly everybody believes.
			towns.stream().filter(s -> beliefs.of(s.id()).temple() == creed.id()).max(Comparator.comparingInt((Site s) -> beliefs.of(s.id()).of(creed.id()) + (s.id() == prophet.site() ? 10 : 0))
				.thenComparingInt(s -> -s.id())).ifPresent(seat -> {
					if (present.homeOf(prophet.figure()) != seat.id()) go(prophet, seat);
					writer.happen(SEATED, "hfid", prophet.figure(), CREED, creed.id(), "site_id", seat.id());
				});
		} else if (time >= PATIENCE && lands == 0 && writer.chance(0.2) || time >= 5 * LONG_ROAD && writer.chance(0.1)) {
			writer.happen(SILENT, "hfid", prophet.figure(), CREED, creed.id(), "site_id", prophet.site());
		} else if (town == null || present.holderOf(town) < 0
			|| present.seasons() - prophet.since() >= 2 && (beliefs.of(town.id()).of(creed.id()) >= SAFE || writer.chance(MOVES_ON))) {
			onward(prophet, towns, stage);
		}
	}

	private void onward(Faiths.Prophet prophet, List<Site> towns, Set<Integer> stage) {
		Site from = present.site(prophet.site());
		if (from == null) return;
		List<Site> next = towns.stream().filter(s -> s.id() != from.id() && !present.isPlayersOwn(s.id()) && Ambitions.distance(s, from) <= WALK && beliefs.of(s.id()).of(prophet.creed()) < SAFE)
			.sorted(Comparator.comparingInt((Site s) -> Ambitions.distance(s, from)).thenComparingInt(Site::id)).limit(8).toList();
		List<Site> seen = next.stream().filter(s -> stage.contains(s.id())).toList();
		writer.any(!seen.isEmpty() && writer.chance(0.5) ? seen : next).ifPresent(to -> go(prophet, to));
	}

	private void go(Faiths.Prophet prophet, Site to) {
		writer.happen(MOVED, "hfid", prophet.figure(), "state", "settled", "reason", "preaching", "site_id", to.id());
	}

	/** Somebody hears a god. It happens where people have a reason to listen, or where a faith has grown too large to agree. */
	private boolean rise(List<Site> among, Set<Integer> still, Set<Integer> stage) {
		List<Site> open = among.stream().filter(s -> !still.contains(s.id()) && !present.isPlayersOwn(s.id()) && !candidates(s).isEmpty()
			&& beliefs.prophets().stream().noneMatch(p -> p.site() == s.id())).toList();
		List<Site> near = open.stream().filter(s -> stage.contains(s.id())).toList();
		List<Site> from = !near.isEmpty() && writer.chance(0.35) ? near : open;
		List<Site> troubled = from.stream().filter(s -> isTroubled(s.id())).toList();
		Site town = writer.any(!troubled.isEmpty() && writer.chance(0.75) ? troubled : from).orElse(null);
		if (town == null) return false;
		HistoricalFigure who = writer.any(candidates(town)).orElseThrow();
		Trouble trouble = present.troubleOf(town.id()).filter(t -> present.seasons() - t.season() <= 4).orElse(null);
		Creed before = beliefs.creed(beliefs.of(town.id()).temple());
		boolean schism = before != null && !before.secret() && lands(before.id()) >= Math.max(6, among.size() / 8);
		String cause = present.shortages().containsKey(town.id()) && present.shortages().get(town.id()).ware() == Ware.FOOD ? "hunger"
			: trouble != null ? trouble.cause().equals(BEAST_ATTACKED) ? "beast" : "war"
			: schism && writer.chance(0.5) ? "schism" : "dream";
		Set<Domain> fitting = switch (cause) {
			case "hunger" -> EnumSet.of(Domain.NATURE, Domain.MERCY, Domain.SEA);
			case "beast" -> EnumSet.of(Domain.WAR, Domain.FIRE, Domain.DARKNESS);
			case "war" -> EnumSet.of(Domain.WAR, Domain.MERCY, Domain.FIRE);
			default -> EnumSet.allOf(Domain.class);
		};
		int god = -1;
		if (cause.equals("schism")) {
			god = before.god();
		} else {
			List<HistoricalFigure> gods = beliefs.godsOf(who.race());
			if (gods.isEmpty() && before != null && present.figure(before.god()) != null) gods = List.of(present.figure(before.god()));
			List<HistoricalFigure> fit = gods.stream().filter(g -> fitting.contains(Domain.of(g))).toList();
			god = writer.any(fit.isEmpty() ? gods : fit).map(HistoricalFigure::id).orElse(-1);
		}
		if (god == -1) return false;
		Domain domain = Domain.of(present.figure(god));
		Tenet tenet = Tenet.heard(domain, writer.random());
		// Whoever breaks away wants something else.
		for (int i = 0; cause.equals("schism") && tenet == before.tenet() && i < 20; i++) tenet = Tenet.heard(domain, writer.random());
		writer.happen(PROPHET, "hfid", who.id(), "god_hfid", god, CREED, present.nextEntity(), "name", name(domain, false), "race", who.race(), "tenet", tenet.name(),
			"civ_id", present.holderOf(town), "site_id", town.id(), "by", roll(8, 8), CAUSE, cause);
		return true;
	}

	private List<HistoricalFigure> candidates(Site town) {
		return present.residents(town.id()).stream().filter(f -> Ages.isGrown(f, present.year()) && !Beasts.isBeast(f) && !writer.holdsOffice(f) && !writer.isHeldBack(f) && !present.mad().containsKey(f.id())
			&& present.plots().stream().noneMatch(p -> p.involves(f.id())) && beliefs.cults().stream().noneMatch(c -> c.leader() == f.id())).toList();
	}

	private String name(Domain domain, boolean hidden) {
		Set<String> taken = present.entities().stream().filter(e -> e.type().equals("religion")).map(Entity::name).collect(Collectors.toSet());
		String name = "";
		for (int i = 0; i < 20 && (name.isEmpty() || taken.contains(name)); i++) {
			name = "the " + writer.any(hidden ? HIDDEN_GROUPS : GROUPS).orElseThrow() + " of " + writer.any(THINGS.get(domain)).orElseThrow();
		}
		return name;
	}

	/** Neighbours talk. A few towns each season, picked at random. */
	private void talk(List<Site> towns, Set<Integer> still) {
		for (int i = 0; i < 2 + towns.size() / 30; i++) {
			Site from = writer.any(towns).orElseThrow();
			Following here = beliefs.of(from.id());
			Creed creed = beliefs.creed(here.temple());
			if (creed == null || creed.secret() || here.of(creed.id()) < TEMPLE) continue;
			// Old faiths have nobody who carries them elsewhere.
			List<Site> near = creed.isOld() ? List.of() : towns.stream().filter(s -> s.id() != from.id() && !still.contains(s.id()) && beliefs.of(s.id()).of(creed.id()) < TEMPLE
				&& Ambitions.distance(s, from) <= NEIGHBOURS).toList();
			if (!near.isEmpty() && writer.chance(0.6)) believe(writer.any(near).orElseThrow().id(), creed.id(), (int) Math.ceil(roll(2, 5) * creed.tenet().spread()), -1);
			else if (here.of(creed.id()) < 85 && !still.contains(from.id())) believe(from.id(), creed.id(), roll(1, 4), -1);
		}
	}

	// --- Temples and rulers ------------------------------------------------------------------------------------------

	private void temples(Set<Integer> still) {
		for (Site town : towns()) {
			Following here = beliefs.of(town.id());
			int now = here.largest();
			if (now == -1 || now == here.temple() || still.contains(town.id()) || beliefs.creed(now) == null || beliefs.creed(now).secret()) continue;
			// An empty temple goes to whoever would use it.
			if (here.of(now) < (here.of(here.temple()) == 0 ? TEMPLE / 2 : TEMPLE) || here.of(now) < here.of(here.temple()) + LEAD) continue;
			String apostle = beliefs.apostleOf(town.id(), now);
			Object[] fields = {"site_id", town.id(), CREED, now, "before", here.temple(), "civ_id", present.holderOf(town)};
			writer.happen(TURNED, apostle.isEmpty() ? fields : Chronicler.and(fields, PLAYER, apostle));
		}
	}

	private HistoricalFigure rulerOf(int civ) {
		if (present.crowns().over(civ) != null) return null;
		return present.entity(civ).assignments().stream().limit(1).map(a -> present.figure(a.figureId())).filter(f -> f != null && f.isAlive()).findFirst().orElse(null);
	}

	/** A ruler cannot pray alone forever. */
	private void rulers() {
		writer.realms().forEach((civ, homes) -> {
			HistoricalFigure ruler = rulerOf(civ);
			if (ruler == null || writer.shield().figures().contains(ruler.id()) || present.plotOf(ruler.id()).isPresent()) return;
			Map<Integer, Integer> held = new TreeMap<>();
			homes.forEach(s -> { if (beliefs.of(s.id()).temple() != -1) held.merge(beliefs.of(s.id()).temple(), 1 + present.people(s.id()), Integer::sum); });
			int all = homes.stream().mapToInt(s -> 1 + present.people(s.id())).sum(), state = beliefs.stateOf(civ);
			held.entrySet().stream().max(Map.Entry.comparingByValue()).filter(e -> e.getKey() != state && e.getValue() * 100 >= all * 40 && writer.chance(CONVERTS))
				.ifPresent(e -> writer.happen(RULER_TURNED, "hfid", ruler.id(), "civ_id", civ, CREED, e.getKey(), "site_id", present.homeOf(ruler.id())));
		});
	}

	/** Rulers fear those who listen to somebody else. */
	private void persecute(Set<Integer> still) {
		writer.realms().forEach((civ, homes) -> {
			HistoricalFigure ruler = rulerOf(civ);
			Creed law = beliefs.creed(beliefs.stateOf(civ));
			if (ruler == null || law == null || !writer.chance(PERSECUTES * law.tenet().intolerance())) return;
			record Minority(Site town, int creed, int share) {
			}
			homes.stream().filter(s -> !writer.isSafe(s) && !beliefs.isSpared(s.id()) && !still.contains(s.id()))
				.flatMap(s -> beliefs.of(s.id()).shares().entrySet().stream().map(e -> new Minority(s, e.getKey(), e.getValue())))
				.filter(m -> m.creed() != law.id() && m.share() >= FEARED && m.share() < SAFE && !beliefs.creed(m.creed()).secret())
				// New words frighten them more than old ones.
				.max(Comparator.comparing((Minority m) -> m.creed() >= 0).thenComparingInt(Minority::share).thenComparingInt(m -> -m.town().id())).ifPresent(m -> {
					Optional<HistoricalFigure> exile = writer.any(candidates(m.town()).stream().filter(f -> !writer.shield().figures().contains(f.id()) && beliefs.faithOf(f) == m.creed()).toList());
					writer.happen(PERSECUTED, "hfid", ruler.id(), "civ_id", civ, "site_id", m.town().id(), CREED, m.creed());
					// Those who leave tell others about it, and go where people think as they do.
					towns().stream().filter(s -> present.holderOf(s) != civ && !present.isPlayersOwn(s.id()) && !still.contains(s.id()) && Ambitions.distance(s, m.town()) <= WALK)
						.max(Comparator.comparingInt((Site s) -> beliefs.of(s.id()).of(m.creed())).thenComparingInt(s -> -Ambitions.distance(s, m.town())).thenComparingInt(s -> -s.id()))
						.ifPresent(refuge -> {
							believe(refuge.id(), m.creed(), roll(4, 5), -1);
							exile.ifPresent(f -> writer.happen(MOVED, "hfid", f.id(), "state", "refugee", "reason", "persecution", "site_id", refuge.id()));
						});
				});
		});
	}

	// --- Holy wars ---------------------------------------------------------------------------------------------------

	private void holyWars() {
		Map<Integer, List<Site>> realms = writer.realms();
		Map<Integer, Integer> states = new TreeMap<>();
		realms.keySet().forEach(civ -> states.put(civ, beliefs.stateOf(civ)));
		int most = 1 + realms.size() / 8;
		for (Beliefs.Grievance wrong : List.copyOf(beliefs.grievances())) {
			Creed creed = beliefs.creed(wrong.creed());
			if (creed == null) continue;
			for (int civ : states.keySet()) {
				if (states.get(civ) != creed.id() || !writer.chance(AVENGES * creed.tenet().war())) continue;
				if (call(realms, states, civ, wrong.culprit(), creed.id(), wrong.reason(), wrong.target(), most)) break;
			}
		}
		for (int civ : states.keySet()) {
			Creed creed = beliefs.creed(states.get(civ));
			if (creed == null) continue;
			for (int other : states.keySet()) {
				Creed theirs = beliefs.creed(states.get(other));
				if (other == civ || theirs == null || theirs.god() == creed.god()) continue;
				HistoricalFigure whom = present.figure(theirs.god());
				// Nobody likes a neighbour who feeds a monster.
				boolean monstrous = whom != null && !whom.deity() && !whom.force();
				if ((monstrous || creed.tenet() == Tenet.SWORD) && writer.chance(ZEAL * (monstrous ? 4 : 1))) {
					call(realms, states, civ, other, creed.id(), Faiths.Reason.ZEAL, theirs.id(), most);
				}
			}
		}
	}

	private boolean call(Map<Integer, List<Site>> realms, Map<Integer, Integer> states, int civ, int enemy, int creed, Faiths.Reason reason, int target, int most) {
		// Players begin their own wars.
		if (beliefs.wars().size() >= most || civ == enemy || rulerOf(civ) == null || !realms.containsKey(enemy) || !writer.canFight(realms, civ, enemy)) return false;
		if (people(realms.get(civ)) * 3 < people(realms.get(enemy))) return false;
		writer.war(civ, enemy, FAITH, target, CREED, creed, CAUSE, reason.name());
		for (int friend : states.keySet()) {
			if (friend == civ || friend == enemy || states.get(friend) != creed || rulerOf(friend) == null || !writer.canFight(realms, friend, enemy) || !writer.chance(FOLLOWS)) continue;
			writer.war(friend, enemy, FAITH, civ, CREED, creed, CAUSE, Faiths.Reason.ALLY.name());
			break;
		}
		return true;
	}

	private int people(List<Site> sites) { return sites.stream().mapToInt(s -> present.people(s.id())).sum(); }

	/** Those who share their bread do it even with strangers. */
	private void share(List<Site> towns) {
		for (Shortage shortage : List.copyOf(present.shortages().values())) {
			if (shortage.ware() != Ware.FOOD || !present.shortages().containsKey(shortage.siteId())) continue;
			Site hungry = present.site(shortage.siteId());
			towns.stream().filter(s -> s.id() != hungry.id() && !present.shortages().containsKey(s.id()) && Ambitions.distance(s, hungry) <= NEIGHBOURS)
				.filter(s -> beliefs.creed(beliefs.of(s.id()).temple()) != null && beliefs.creed(beliefs.of(s.id()).temple()).tenet() == Tenet.BREAD)
				.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, hungry)).thenComparingInt(Site::id)).filter(s -> writer.chance(SHARES)).ifPresent(giver -> {
					writer.markets().relieve(shortage, "faithful", "");
					believe(hungry.id(), beliefs.of(giver.id()).temple(), roll(5, 5), -1);
				});
		}
	}

	/** A faith that nobody follows is over. Those of the export stay, because nobody can say how many follow them elsewhere. */
	private void forget() {
		for (Creed creed : List.copyOf(beliefs.creeds())) {
			if (creed.founder() < 0 && creed.hero().isEmpty() || creed.secret() || beliefs.prophets().stream().anyMatch(p -> p.creed() == creed.id())
				|| beliefs.isFollowed(creed.id()) || present.sites().stream().anyMatch(s -> beliefs.of(s.id()).of(creed.id()) > 0)) continue;
			writer.happen(FAITH_DIED, CREED, creed.id());
		}
	}

	// --- Cults -------------------------------------------------------------------------------------------------------

	private void feed(List<Site> towns, Set<Integer> still, Set<Integer> stage) {
		for (Faiths.Cult cult : List.copyOf(beliefs.cults())) {
			Site town = present.site(cult.site());
			if (still.contains(town.id()) || present.people(town.id()) == 0) continue;
			int share = beliefs.of(town.id()).of(cult.creed());
			HistoricalFigure patron = present.figure(cult.patron());
			// Whoever walks past the door may see something. A dead beast protects nobody, and people begin to talk.
			boolean seen = writer.chance(patron == null || !patron.isAlive() ? 0.4 : SLIPS + share / 1000.0);
			// Where a player is, only they find it out.
			if (share >= CULT_WINS || seen && !writer.isSafe(town)) {
				expose(cult, "");
				continue;
			}
			believe(town.id(), cult.creed(), (int) Math.round(roll(1, 4) * Math.sqrt(cults.rate())), -1);
			if (writer.isSafe(town) || share < 8 || !writer.chance(cults.odds(SACRIFICES))) continue;
			List<HistoricalFigure> victims = candidates(town).stream().filter(f -> !writer.shield().figures().contains(f.id())).toList();
			if (victims.size() < 3) continue;
			writer.happen(DIED, "hfid", writer.any(victims).orElseThrow().id(), "slayer_hfid", -1, "slayer_race", "", "cause", SACRIFICED, "site_id", town.id(), "god_hfid", cult.patron());
		}
		if (beliefs.cults().size() < 1 + towns.size() / 60 && writer.chance(cults.odds(CULTS))) begin(towns, still, stage);
	}

	/** Some people in a town would rather feed a monster than wait for it. */
	private boolean begin(List<Site> among, Set<Integer> still, Set<Integer> stage) {
		List<HistoricalFigure> beasts = writer.loneBeasts();
		record Fear(Site town, HistoricalFigure beast) {
		}
		List<Fear> fears = new ArrayList<>();
		for (Site town : among) {
			if (still.contains(town.id()) || present.isPlayersOwn(town.id()) || beliefs.cultIn(town.id()) != null || present.people(town.id()) < FEWEST_FOR_CULT || candidates(town).size() < 3) continue;
			beasts.stream().filter(b -> !b.fields().has(Beasts.WILD) && Ambitions.distance(present.site(present.homeOf(b.id())), town) <= FEAR)
				.min(Comparator.comparingInt((HistoricalFigure b) -> Ambitions.distance(present.site(present.homeOf(b.id())), town)).thenComparingInt(HistoricalFigure::id))
				.ifPresent(b -> fears.add(new Fear(town, b)));
		}
		List<Fear> near = fears.stream().filter(f -> stage.contains(f.town().id())).toList();
		Fear fear = writer.any(!near.isEmpty() && writer.chance(0.4) ? near : fears).orElse(null);
		if (fear == null) return false;
		HistoricalFigure leader = writer.any(candidates(fear.town())).orElseThrow();
		writer.happen(CULT, "hfid", leader.id(), "god_hfid", fear.beast().id(), CREED, present.nextEntity(), "tenet", Tenet.VEIL.name(), "name", name(Domain.DARKNESS, true),
			"race", leader.race(), "civ_id", present.holderOf(fear.town()), "site_id", fear.town().id(), "by", roll(6, 6));
		return true;
	}

	/** Everybody hears of it. If they are too many already, nothing comes of that. Else their leader pays, and the beast goes hungry. */
	private void expose(Faiths.Cult cult, String player) {
		Creed creed = beliefs.creed(cult.creed());
		Site town = present.site(cult.site());
		boolean won = beliefs.of(town.id()).of(creed.id()) >= CULT_WINS;
		Object[] fields = {"hfid", cult.leader(), "god_hfid", cult.patron(), CREED, creed.id(), "name", beliefs.nameOf(creed.id()), "race", present.figure(cult.leader()).race(),
			"site_id", town.id(), "won", won};
		writer.happen(CULT_FOUND, player.isEmpty() ? fields : Chronicler.and(fields, PLAYER, player));
		if (won) return;
		// Whoever a player accuses to their face does not get away.
		if ((!player.isEmpty() || !writer.shield().figures().contains(cult.leader())) && present.figure(cult.leader()).isAlive()) {
			writer.happen(DIED, "hfid", cult.leader(), "slayer_hfid", -1, "slayer_race", "", "cause", "executed", "site_id", town.id());
		}
		HistoricalFigure patron = present.figure(cult.patron());
		if (patron != null && patron.isAlive() && !writer.isSafe(town) && !writer.shield().figures().contains(patron.id()) && writer.chance(REVENGE)) writer.prowl(patron, town);
	}

	/** True if a beast leaves this town alone, because somebody there feeds it. */
	boolean feeds(Site town, int beast) {
		return beliefs.of(town.id()).shares().keySet().stream().map(beliefs::creed).anyMatch(c -> c != null && c.god() == beast && beliefs.of(town.id()).of(c.id()) >= 8);
	}

	// --- Players -----------------------------------------------------------------------------------------------------

	/** Does what a player asks for, if it makes sense. */
	void act(String hero, Calling calling) {
		Site town = present.site(calling.site());
		Creed creed = calling.kind() == Calling.Kind.FOUND ? null : beliefs.creed(calling.creed());
		switch (calling.kind()) {
			case TAKE -> {
				Integer now = beliefs.followedBy(hero);
				if (creed != null && (now == null || now != creed.id())) writer.happen(FAITH_TAKEN, PLAYER, hero, CREED, creed.id(), "site_id", calling.site(), "secret", creed.secret());
			}
			case LEAVE -> {
				Integer now = beliefs.followedBy(hero);
				if (now != null) writer.happen(FAITH_LEFT, PLAYER, hero, CREED, now, "secret", beliefs.creed(now) == null || beliefs.creed(now).secret());
			}
			case PREACH -> {
				if (creed == null || town == null || present.people(town.id()) == 0 || calling.by() == 0) return;
				writer.happen(BELIEF, "site_id", town.id(), CREED, creed.id(), "by", calling.by(), "hfid", -1, PLAYER, hero);
				temples(still());
			}
			case FOUND -> {
				HistoricalFigure god = present.figure(calling.creed());
				if (god == null || town == null || calling.tenet() == null || beliefs.creeds().stream().anyMatch(c -> c.hero().equals(hero))) return;
				int civ = present.holderOf(town);
				writer.happen(FAITH_FOUNDED, PLAYER, hero, "hfid", -1, "god_hfid", god.id(), CREED, present.nextEntity(), "name", name(Domain.of(god), false),
					"race", present.entity(civ) == null ? god.race() : present.entity(civ).race(), "tenet", calling.tenet().name(), "civ_id", civ, "site_id", town.id(), "by", 10);
			}
			case SPARE -> { if (town != null) writer.happen(SPARED, PLAYER, hero, "site_id", town.id(), "civ_id", present.holderOf(town), "seasons", PROMISE); }
			case EXPOSE -> { if (beliefs.cultIn(calling.site()) != null) expose(beliefs.cultIn(calling.site()), hero); }
		}
	}

	/** Has something happen in this town now, or as near as can be. For trying it out. */
	void test(int site, boolean cult) {
		List<Site> near = towns().stream().filter(s -> s.id() == site).toList();
		if (cult ? !begin(near, Set.of(), Set.of()) : !rise(near, Set.of(), Set.of())) {
			Site here = present.site(site);
			if (here == null) return;
			for (Site next : towns().stream().filter(s -> s.id() != site).sorted(Comparator.comparingInt((Site s) -> Ambitions.distance(s, here)).thenComparingInt(Site::id)).limit(20).toList()) {
				if (cult ? begin(List.of(next), Set.of(), Set.of()) : rise(List.of(next), Set.of(), Set.of())) return;
			}
		}
	}

	/** Two peoples go to war over a faith now. For trying it out. */
	void testWar() {
		Map<Integer, List<Site>> realms = writer.realms();
		Map<Integer, Integer> states = new TreeMap<>();
		realms.keySet().forEach(civ -> states.put(civ, beliefs.stateOf(civ)));
		for (int civ : states.keySet()) {
			for (int other : states.keySet()) {
				if (states.get(civ) == -1 || states.get(civ).equals(states.get(other))) continue;
				if (call(realms, states, civ, other, states.get(civ), Faiths.Reason.ZEAL, states.get(other), Integer.MAX_VALUE)) return;
			}
		}
	}
}
