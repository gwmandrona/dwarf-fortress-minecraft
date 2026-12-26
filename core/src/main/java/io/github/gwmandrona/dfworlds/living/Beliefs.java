package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Who believes what now, as part of {@link Present}. The export gives the beginning, and only events change it. What makes them happen is
 * in {@link Preachers}.
 */
final class Beliefs {
	/** Percent of a town that never cared for any god, where the export says too little to tell. */
	private static final int CARELESS = 30;
	/** What a conqueror's faith gains in a town, and what it gains if the war was about nothing else. */
	private static final int CONQUEST = 12, CRUSADE = 40;
	/** Seasons that people hold against somebody what was done to their faith. */
	private static final int GRUDGE = 24;
	/** What a player must have added to a faith in a town, in percent, for its people to thank them for it. */
	private static final int APOSTLE = 15;
	/** Percent of a town's believers who are left after they were driven out. */
	private static final int HIDDEN_FAITHFUL = 25;

	/** Something done to a faith by a people. @param target a figure or a site */
	record Grievance(int creed, int culprit, Faiths.Reason reason, int target, int season) {
	}

	private final Present present;
	private final Gods gods;
	private final Map<Integer, Creed> creeds = new TreeMap<>();
	private final Map<Integer, Following> towns = new TreeMap<>();
	/** Towns where people do not believe what the export says any more. */
	private final Set<Integer> changed = new HashSet<>();
	private final Map<Integer, Faiths.Prophet> prophets = new TreeMap<>();
	/** By town. */
	private final Map<Integer, Faiths.Cult> cults = new TreeMap<>();
	/** The names of cults, which stand nowhere else as long as they are secret. */
	private final Map<Integer, String> cultNames = new HashMap<>();
	private final List<Grievance> grievances = new ArrayList<>();
	private final List<Faiths.HolyWar> wars = new ArrayList<>();
	private final Map<String, Integer> followers = new TreeMap<>();
	/** Towns where a player spoke up for a faith, and the season until which rulers listen. */
	private final Map<Integer, Integer> spared = new TreeMap<>();
	/** What players added to each faith in each town. */
	private final Map<String, Map<Integer, Integer>> added = new TreeMap<>();

	/** @param history of the export, before anything else happened */
	Beliefs(Present present, History history) {
		this.present = present;
		gods = history.gods();
		gods.orders().forEach((order, god) -> creeds.put(order, new Creed(order, god, tenetOf(god), -1, "", present.civilizationOf(order), -1, false)));
		for (Site site : present.sites()) {
			if (present.people(site.id()) == 0 || Outlaws.isCamp(site)) continue;
			towns.put(site.id(), census(site));
		}
	}

	private Tenet tenetOf(int god) {
		HistoricalFigure figure = present.figure(god);
		Tenet usual = figure == null ? Tenet.HEARTH : Tenet.of(Domain.of(figure));
		// Whoever prays in the open has nothing to hide.
		return usual == Tenet.VEIL ? Tenet.HEARTH : usual;
	}

	/** What the people of a town believe when the export is made. */
	private Following census(Site site) {
		Map<Integer, Integer> count = new TreeMap<>();
		int faithless = 0;
		for (HistoricalFigure figure : present.residents(site.id())) {
			int faith = gods.firstFaithOf(figure);
			if (faith == -1) faithless++;
			else count.merge(faith, 1, Integer::sum);
		}
		int all = count.values().stream().mapToInt(i -> i).sum();
		SortedMap<Integer, Integer> shares = new TreeMap<>();
		if (all == 0) {
			gods.patron(site).ifPresent(god -> shares.put(gods.faithIn(present.civilizationOf(site.ownerId()), god.id()), 100 - CARELESS));
		} else {
			double believers = 100 - Math.min(CARELESS, 100.0 * faithless / (all + faithless));
			count.forEach((faith, how) -> {
				int share = (int) (believers * how / all);
				if (share > 2) shares.put(faith, share);
			});
		}
		shares.keySet().forEach(this::know);
		Following open = new Following(shares, -1);
		// The god in the temple is the one that the town plan put there.
		int temple = gods.patron(site).map(god -> shares.keySet().stream().filter(c -> creeds.get(c).god() == god.id()).findFirst().orElse(open.largest())).orElse(open.largest());
		return open.templeOf(temple);
	}

	/** Old faiths need nobody to found them. */
	private void know(int creed) {
		if (creed <= -2) creeds.computeIfAbsent(creed, id -> new Creed(id, Creed.godOf(id), tenetOf(Creed.godOf(id)), -1, "", -1, -1, false));
	}

	// --- What events do ----------------------------------------------------------------------------------------------

	void apply(HistoricalEvent event) {
		Fields f = event.fields();
		int site = f.getInt("site_id"), creed = f.getInt(CREED);
		switch (event.type()) {
			case BELIEF -> {
				if (f.has(PLAYER)) added.computeIfAbsent(f.get(PLAYER) + "@" + creed, k -> new TreeMap<>()).merge(site, f.getInt("by"), Integer::sum);
				shift(site, creed, f.getInt("by"));
			}
			case PROPHET, FAITH_FOUNDED, CULT -> {
				boolean cult = event.type().equals(CULT);
				String hero = f.has(PLAYER) ? f.get(PLAYER) : "";
				creeds.put(creed, new Creed(creed, f.getInt("god_hfid"), Tenet.valueOf(f.get("tenet")), f.getInt("hfid"), hero, f.getInt("civ_id"), -1, cult));
				shift(site, creed, f.getInt("by"));
				if (cult) {
					cultNames.put(creed, f.get("name"));
					cults.put(site, new Faiths.Cult(site, creed, f.getInt("hfid"), f.getInt("god_hfid"), present.seasons()));
				} else {
					present.addFaith(creeds.get(creed), f.get("name"), f.get("race"));
					if (hero.isEmpty()) prophets.put(f.getInt("hfid"), new Faiths.Prophet(f.getInt("hfid"), creed, site, present.seasons(), present.seasons()));
					else followers.put(hero, creed);
				}
			}
			case MOVED -> prophets.computeIfPresent(f.getInt("hfid"), (id, p) -> new Faiths.Prophet(id, p.creed(), site, present.seasons(), p.begun()));
			case SEATED -> {
				creeds.computeIfPresent(creed, (id, c) -> c.seatedIn(site));
				prophets.remove(f.getInt("hfid"));
			}
			case SILENT -> prophets.remove(f.getInt("hfid"));
			case TURNED -> towns.computeIfPresent(site, (id, t) -> t.templeOf(creed));
			case FAITH_DIED -> {
				creeds.remove(creed);
				present.renounce(creed);
				towns.replaceAll((id, t) -> {
					if (t.temple() != creed) return t;
					changed.add(id);
					return t.templeOf(t.without(secrets()).largest());
				});
			}
			case PERSECUTED -> {
				int left = of(site).of(creed) * HIDDEN_FAITHFUL / 100;
				shift(site, creed, left - of(site).of(creed));
				blame(creed, f.getInt("civ_id"), Faiths.Reason.DRIVEN_OUT, site);
			}
			case CULT_FOUND -> {
				Faiths.Cult cult = cults.remove(site);
				if (cult == null) return;
				Creed open = creeds.get(cult.creed()).revealed();
				creeds.put(open.id(), open);
				present.addFaith(open, f.get("name"), f.get("race"));
				if (f.get("won").equals("true")) return;
				shift(site, open.id(), -100);
				creeds.remove(open.id());
				present.renounce(open.id());
				followers.values().removeIf(c -> c == open.id());
			}
			case DIED -> {
				Faiths.Prophet prophet = prophets.remove(f.getInt("hfid"));
				int creedOf = prophet == null ? -1 : prophet.creed();
				if (creedOf != -1 && MARTYRED.equals(f.get("cause"))) blame(creedOf, f.getInt("civ_id"), Faiths.Reason.MARTYR, f.getInt("hfid"));
				// The others find somebody else to lead them, if there are enough of them.
				cults.replaceAll((town, cult) -> cult.leader() != f.getInt("hfid") ? cult : new Faiths.Cult(town, cult.creed(), present.residents(town).stream()
					.filter(r -> Ages.isGrown(r, present.year())).findFirst().map(HistoricalFigure::id).orElse(-1), cult.patron(), cult.since()));
				List.copyOf(cults.values()).stream().filter(c -> c.leader() < 0).forEach(this::disband);
			}
			case WAR -> {
				if (FAITH.equals(f.get("reason"))) {
					wars.add(new Faiths.HolyWar(f.getInt("aggressor_ent_id"), f.getInt("defender_ent_id"), creed));
					grievances.removeIf(g -> g.creed() == creed && g.culprit() == f.getInt("defender_ent_id"));
				}
			}
			case PEACE -> wars.removeIf(w -> w.isBetween(f.getInt("source"), f.getInt("destination")));
			case SEIZED -> {
				int attacker = f.getInt("attacker_civ_id"), defender = f.getInt("defender_civ_id"), theirs = stateOf(attacker);
				Following town = of(site);
				creeds.values().stream().filter(c -> c.seat() == site && c.id() != theirs).forEach(c -> blame(c.id(), attacker, Faiths.Reason.HOLY_TOWN, site));
				if (theirs == -1 || town == Following.NONE) return;
				boolean holy = wars.stream().anyMatch(w -> w.aggressor() == attacker && w.defender() == defender);
				shift(site, theirs, holy ? CRUSADE : CONQUEST);
			}
			case DESTROYED, BEAST_DESTROYED, ABANDONED -> {
				if (cults.containsKey(site)) disband(cults.get(site));
				towns.remove(site);
				creeds.replaceAll((id, c) -> c.seat() == site ? c.seatedIn(-1) : c);
			}
			case FOUNDED, RECLAIMED -> {
				Site from = present.site(f.getInt(ORIGIN));
				int civ = f.getInt("civ_id"), faith = stateOf(civ);
				Following home = from == null ? Following.NONE : of(from.id()).without(secrets());
				if (home.shares().isEmpty() && faith != -1) home = new Following(new TreeMap<>(Map.of(faith, 100 - CARELESS)), faith);
				if (home.shares().isEmpty()) return;
				towns.put(site, home.templeOf(home.largest()));
				changed.add(site);
			}
			case FAITH_TAKEN -> followers.put(f.get(PLAYER), creed);
			case FAITH_LEFT -> followers.remove(f.get(PLAYER));
			case SPARED -> spared.put(site, present.seasons() + f.getInt("seasons"));
			case SEASON -> {
				grievances.removeIf(g -> present.seasons() - g.season() > GRUDGE);
				spared.values().removeIf(until -> until <= present.seasons());
			}
			default -> { }
		}
	}

	/** A cult that nobody ever heard of comes to nothing. */
	private void disband(Faiths.Cult cult) {
		cults.remove(cult.site());
		shift(cult.site(), cult.creed(), -100);
		creeds.remove(cult.creed());
		cultNames.remove(cult.creed());
		followers.values().removeIf(c -> c == cult.creed());
	}

	private void blame(int creed, int culprit, Faiths.Reason reason, int target) {
		if (culprit < 0) return;
		grievances.removeIf(g -> g.creed() == creed && g.culprit() == culprit);
		grievances.add(new Grievance(creed, culprit, reason, target, present.seasons()));
	}

	private void shift(int site, int creed, int by) {
		know(creed);
		if (!creeds.containsKey(creed) || present.site(site) == null) return;
		towns.put(site, of(site).with(creed, by));
		if (by != 0) changed.add(site);
	}

	// --- What is so now ----------------------------------------------------------------------------------------------

	Following of(int site) { return towns.getOrDefault(site, Following.NONE); }
	Creed creed(int id) { return creeds.get(id); }
	Collection<Creed> creeds() { return creeds.values(); }
	Collection<Faiths.Prophet> prophets() { return prophets.values(); }
	Collection<Faiths.Cult> cults() { return cults.values(); }
	Faiths.Cult cultIn(int site) { return cults.get(site); }
	List<Grievance> grievances() { return grievances; }
	List<Faiths.HolyWar> wars() { return wars; }
	Integer followedBy(String hero) { return followers.get(hero); }
	boolean isSpared(int site) { return spared.containsKey(site); }
	boolean isFollowed(int creed) { return followers.containsValue(creed); }
	String nameOf(int cult) { return cultNames.getOrDefault(cult, ""); }
	private Set<Integer> secrets() { return creeds.values().stream().filter(Creed::secret).map(Creed::id).collect(Collectors.toSet()); }

	/** The gods that people of this race pray to. */
	List<HistoricalFigure> godsOf(String race) { return gods.ofRace(race); }

	/** A player who did so much for a faith in a town that its people say it was their doing, or an empty string. */
	String apostleOf(int site, int creed) {
		return added.entrySet().stream().filter(e -> e.getKey().endsWith("@" + creed) && e.getValue().getOrDefault(site, 0) >= APOSTLE)
			.max(Comparator.comparingInt(e -> e.getValue().get(site))).map(e -> e.getKey().substring(0, e.getKey().lastIndexOf('@'))).orElse("");
	}

	/** What somebody believes, or -1. Nobody says what they hide. */
	int faithOf(HistoricalFigure figure) {
		if (figure.fields().has(Creed.TAKEN)) return figure.fields().getInt(Creed.TAKEN);
		int home = present.homeOf(figure.id()), first = gods.firstFaithOf(figure);
		if (changed.contains(home)) return of(home).without(secrets()).faithOf(figure.id(), first);
		return first;
	}

	/** What the ruler of a people believes, or -1. That is the faith its laws follow. */
	int stateOf(int civ) {
		Reign reign = present.crowns().over(civ);
		if (reign != null) return followers.getOrDefault(reign.hero(), -1);
		Entity people = present.entity(civ);
		if (people == null) return -1;
		HistoricalFigure ruler = people.assignments().stream().map(a -> present.figure(a.figureId())).filter(f -> f != null && f.isAlive()).findFirst().orElse(null);
		if (ruler == null) return -1;
		int own = faithOf(ruler);
		return own != -1 ? own : of(present.homeOf(ruler.id())).temple();
	}

	/** For {@link Gods}, which reads it from the site. Null for towns that are as exported. */
	String written(int site) { return changed.contains(site) && towns.containsKey(site) ? of(site).without(secrets()).write() : null; }

	/** All of it, ready to share. */
	Faiths share() {
		Map<Integer, Integer> states = new TreeMap<>();
		present.entities().stream().filter(e -> e.type().equals("civilization")).forEach(e -> {
			int state = stateOf(e.id());
			if (state != -1) states.put(e.id(), state);
		});
		return new Faiths(Map.copyOf(creeds), Map.copyOf(towns), List.copyOf(prophets.values()), List.copyOf(cults.values()), Map.copyOf(states), List.copyOf(wars),
			Map.copyOf(followers), Set.copyOf(spared.keySet()), Map.copyOf(cultNames));
	}
}
