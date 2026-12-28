package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.living.Reign.Holding;
import io.github.gwmandrona.dfworlds.living.Reign.Rate;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.*;

/**
 * Players who serve a ruler, hold land and take thrones: what they order, and what their people make of it. Everybody else rules through
 * {@link Chronicler}, and both follow the same laws of war.
 */
final class Lords {
	/** What it does to loyalty, from 0 to 100. */
	static final int FEAST_JOY = 15, GIFT_JOY = 10, WAR_GRIEF = 6, MARCH_GRIEF = 4, PEACE_JOY = 8;
	private static final int HUNGER_GRIEF = 5, ATTACK_GRIEF = 3;
	/** What the troubles of all towns of a realm come to at most. In a large one, there is always trouble somewhere. */
	private static final int MOST_GRIEF = 8;
	/** So many people pay one silver coin each season. */
	private static final double PER_SILVER = 20;
	/** What a realm of a hundred people pays. One with four times as many pays twice as much. */
	private static final double CROWN = 8;
	/** Seasons in which the neighbours get used to a new ruler, and the chance in each that one of them does not. */
	private static final int NEW = 8;
	private static final double REFUSES = 0.015;
	/** Chance that some leave a restless town in one season. */
	private static final double LEAVE = 0.35;
	private static final int MOST_BACKERS = 5;
	private static final int TARGETS = 3;

	private final Chronicler writer;
	private final Present present;
	private boolean unrest = true;

	Lords(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	/** Whether people leave and rise against players who rule them badly. */
	void unrest(boolean on) { unrest = on; }

	private boolean isTown(Site site, int civ) {
		return present.holderOf(site) == civ && !present.isPlayersOwn(site.id()) && !Outlaws.isCamp(site) && Present.capacity(site) > 40;
	}

	private List<Site> towns(int civ) { return present.sites().stream().filter(s -> isTown(s, civ)).toList(); }

	// --- Once a season -----------------------------------------------------------------------------------------------

	void season() {
		for (Reign reign : List.copyOf(present.reigns())) {
			int land = landTax(reign), crown = crownTax(reign);
			if (land + crown > 0) writer.happen(TAXED, PLAYER, reign.hero(), "civ_id", reign.civ(), "land", land, "crown", crown);
			for (int site : List.copyOf(reign.fiefs().keySet())) judge(reign.hero(), site);
			if (!reign.crowned()) continue;
			judge(reign.hero(), -1);
			if (present.crowns().over(reign.civ()) != null && present.seasons() - reign.since() < NEW) refuse(reign);
		}
	}

	private int landTax(Reign reign) {
		return reign.fiefs().entrySet().stream().mapToInt(f -> (int) Math.round(present.people(f.getKey()) / PER_SILVER * f.getValue().rate().share())).sum();
	}

	private int crownTax(Reign reign) {
		if (!reign.crowned()) return 0;
		int people = towns(reign.civ()).stream().filter(s -> !reign.fiefs().containsKey(s.id())).mapToInt(s -> present.people(s.id())).sum();
		return (int) Math.round(CROWN * Math.sqrt(people / 100.0) * reign.realm().rate().share());
	}

	/** People make up their minds about whoever is above them. @param site one of their towns, or -1 for the realm */
	private void judge(String hero, int site) {
		Reign reign = present.crowns().of(hero);
		Holding holding = site < 0 ? reign.realm() : reign.fiefs().get(site);
		List<Integer> homes = site >= 0 ? List.of(site) : towns(reign.civ()).stream().map(Site::id).toList();
		int by = holding.rate().loyalty();
		// In time, people get used to anyone who asks no more than others do.
		if (by >= 0 && holding.loyalty() < 50) by += 2;
		if (by <= 0 && holding.loyalty() > 60) by -= 1;
		int hungry = (int) homes.stream().filter(present.shortages()::containsKey).count();
		int attacked = (int) homes.stream().filter(s -> present.troubleOf(s).filter(t -> t.season() == present.seasons()).isPresent()).count();
		by -= site >= 0 ? hungry * HUNGER_GRIEF + attacked * ATTACK_GRIEF : (int) Math.min(MOST_GRIEF, Math.round((hungry * HUNGER_GRIEF + attacked * 2 * ATTACK_GRIEF) / (double) Math.max(1, homes.size())));
		int loyalty = Math.clamp(holding.loyalty() + by, 0, 100);
		boolean restless = loyalty < Holding.UNREST;
		if (loyalty != holding.loyalty() || restless != holding.restless()) {
			writer.happen(LOYALTY, PLAYER, hero, "site_id", site, "loyalty", loyalty, "restless", restless);
		}
		if (!restless || !unrest) return;
		if (!holding.restless()) {
			// Nobody rises without a warning.
			writer.happen(UNREST, "lord", hero, "civ_id", reign.civ(), "site_id", site);
		} else if (loyalty < Holding.REVOLT && writer.chance((Holding.REVOLT - loyalty) / 40.0)) {
			if (site < 0) dethrone(reign, "revolt");
			else writer.happen(LAND_LOST, PLAYER, hero, "civ_id", reign.civ(), "site_id", site, CAUSE, "revolt");
		} else if (writer.chance(LEAVE)) {
			writer.any(towns(reign.civ()).stream().filter(s -> site < 0 ? !reign.fiefs().containsKey(s.id()) : s.id() == site).toList()).ifPresent(town -> writer.settlers().flee(town,
				towns(reign.civ()).stream().filter(s -> !reign.fiefs().containsKey(s.id())).toList()));
		}
	}

	/** Some neighbours do not bow to a stranger on a throne. */
	private void refuse(Reign reign) {
		Map<Integer, List<Site>> realms = writer.realms();
		for (int civ : List.copyOf(realms.keySet())) {
			if (civ == reign.civ() || present.crowns().over(civ) != null || !writer.canFight(realms, civ, reign.civ())) continue;
			if (!writer.chance(REFUSES * Ambitions.aggression(present.entity(civ)))) continue;
			writer.war(civ, reign.civ(), "USURPER", -1, "monarch", reign.hero());
			return;
		}
	}

	// --- What others do about a player on a throne -------------------------------------------------------------------

	boolean rules(int civ) { return present.crowns().over(civ) != null; }

	/** An enemy is tired of a war with a player's realm, and asks. False if no player rules on either side. */
	boolean offerPeace(EventCollection war) {
		Reign attacker = present.crowns().over(war.aggressorId()), defender = present.crowns().over(war.defenderId());
		if (attacker == null && defender == null) return false;
		if (attacker != null && defender != null) return true;
		Reign reign = attacker != null ? attacker : defender;
		int enemy = attacker != null ? war.defenderId() : war.aggressorId();
		if (!reign.offers().contains(enemy)) {
			writer.happen(PEACE_OFFERED, "source", enemy, "destination", reign.civ(), "site_id", capital(reign.civ()), PLAYER, reign.hero());
		}
		return true;
	}

	/** A throne that has just become free goes to a player if its last holder wanted that. */
	void inherit() {
		for (Present.Vacancy vacancy : List.copyOf(present.vacancies())) {
			Entity people = present.entity(vacancy.entityId());
			if (!people.type().equals("civilization") || people.assignments().getFirst().id() != vacancy.assignmentId()) continue;
			present.reigns().stream().filter(r -> r.heir() && r.civ() == people.id()).findFirst().ifPresent(r -> crown(r.hero(), people.id(), r.feminine(), "heir"));
		}
	}

	/** A player's life is over, or their life as an adventurer. {@code figure} is who they are in history now. */
	void farewell(String hero, int figure, boolean died) {
		Reign reign = present.crowns().of(hero);
		if (reign == null) return;
		String cause = died ? "died" : "retired";
		if (!reign.crowned()) {
			writer.happen(SERVICE_OVER, PLAYER, hero, "civ_id", reign.civ(), CAUSE, cause);
			return;
		}
		writer.happen(DETHRONED, PLAYER, hero, "civ_id", reign.civ(), "site_id", capital(reign.civ()), CAUSE, cause);
		Entity people = present.entity(reign.civ());
		if (!died) writer.appoint(people, people.assignments().getFirst().id(), present.figure(figure), -1, -1);
		else if (present.figure(reign.before()) == null) succeed(people);
	}

	private void dethrone(Reign reign, String cause) {
		writer.happen(DETHRONED, PLAYER, reign.hero(), "civ_id", reign.civ(), "site_id", capital(reign.civ()), CAUSE, cause);
		Entity people = present.entity(reign.civ());
		HistoricalFigure before = present.figure(reign.before());
		// Whoever had to step down comes back, if they still can. Otherwise it goes to their kin.
		if (before == null) succeed(people);
		else if (before.isAlive() && writer.subjects(people).contains(before) && !writer.holdsOffice(before)) {
			writer.appoint(people, people.assignments().getFirst().id(), before, -1, -1);
		}
	}

	/** For a people that had no ruler before the player. */
	private void succeed(Entity people) {
		writer.any(writer.subjects(people).stream().filter(f -> Ages.isGrown(f, present.year()) && !writer.holdsOffice(f) && !writer.isHeldBack(f)).toList())
			.ifPresent(heir -> writer.appoint(people, people.assignments().getFirst().id(), heir, -1, -1));
	}

	/** Where the ruler lives, or else the largest town. */
	private int capital(int civ) {
		Entity people = present.entity(civ);
		Reign reign = present.crowns().over(civ);
		int ruler = people.assignments().isEmpty() ? -1 : reign != null ? reign.before() : people.assignments().getFirst().figureId();
		Site home = present.site(present.homeOf(ruler));
		return home != null && isTown(home, civ) ? home.id() : towns(civ).stream().max(Comparator.comparingInt((Site s) -> present.people(s.id()))
			.thenComparing(Comparator.comparingInt(Site::id).reversed())).map(Site::id).orElse(-1);
	}

	// --- What players order ------------------------------------------------------------------------------------------

	/** Does what a player orders, if it still makes sense. */
	void carryOut(String hero, Order order) {
		Reign reign = present.crowns().of(hero);
		int target = order.target();
		boolean feminine = order.word().equals(Order.FEMININE);
		if (order.kind() == Order.Kind.SWEAR) {
			if (reign == null && isPeople(target)) writer.happen(SWORN, PLAYER, hero, "civ_id", target, "site_id", capital(target));
			return;
		}
		if (order.kind() == Order.Kind.CROWN) {
			if (hero.equals(present.claims().get(target)) && (reign == null || reign.civ() == target)) crown(hero, target, feminine, "slain");
			else if (reign != null && !reign.crowned() && reign.civ() == target && !rules(target) && !reign.fiefs().isEmpty() && backing(reign) >= needed(target)) crown(hero, target, feminine, "support");
			return;
		}
		if (reign == null) return;
		int civ = reign.civ();
		Site site = present.site(target);
		switch (order.kind()) {
			case RENOUNCE -> { if (!reign.crowned()) writer.happen(SERVICE_OVER, PLAYER, hero, "civ_id", civ, "site_id", capital(civ), CAUSE, "renounced"); }
			case ABDICATE -> { if (reign.crowned()) dethrone(reign, "abdicated"); }
			case GRANT -> {
				if (free(civ).contains(target) && reign.fiefs().size() < Reign.MOST_FIEFS) {
					writer.happen(LAND_GRANTED, PLAYER, hero, "civ_id", civ, "site_id", target, "hfid", rulerOf(civ),
						"form", order.word(), "title", Reign.title(present.entity(civ), false, reign.fiefs().size() + 1, feminine));
				}
			}
			case YIELD -> { if (reign.fiefs().containsKey(target)) writer.happen(LAND_LOST, PLAYER, hero, "civ_id", civ, "site_id", target, CAUSE, "yielded"); }
			case HEIR -> { if (!reign.crowned() && !reign.heir() && rulerOf(civ) >= 0) writer.happen(HEIR_NAMED, PLAYER, hero, "civ_id", civ, "site_id", capital(civ), "hfid", rulerOf(civ)); }
			case BACK -> { if (!reign.crowned() && site != null && isTown(site, civ)) writer.happen(BACKED, PLAYER, hero, "civ_id", civ, "site_id", target); }
			case TAX -> { if (target < 0 ? reign.crowned() : reign.fiefs().containsKey(target)) writer.happen(TAXES_SET, PLAYER, hero, "civ_id", civ, "site_id", target, "rate", Rate.valueOf(order.word())); }
			case FEAST, WALL, RELIEF, HOUSES -> { if (site != null && commands(reign, site) && problem(reign, order.kind(), site).isEmpty()) give(reign, order.kind(), site); }
			case WAR -> { if (reign.crowned() && others(reign).contains(target)) writer.war(civ, target, "WISH", -1, PLAYER, hero); }
			case MARCH -> {
				if (reign.crowned() && site != null && foes(reign).stream().anyMatch(f -> f.targets().contains(target))) writer.muster(civ, site, PLAYER, hero);
			}
			case PEACE -> { if (reign.crowned()) parley(reign, target); }
			default -> { }
		}
	}

	private boolean isPeople(int civ) {
		Entity people = present.entity(civ);
		return people != null && people.type().equals("civilization") && !towns(civ).isEmpty();
	}

	private int rulerOf(int civ) {
		Entity people = present.entity(civ);
		HistoricalFigure ruler = people.assignments().isEmpty() ? null : present.figure(people.assignments().getFirst().figureId());
		return ruler == null || !ruler.isAlive() ? -1 : ruler.id();
	}

	private void crown(String hero, int civ, boolean feminine, String how) {
		Entity people = present.entity(civ);
		if (people == null || people.assignments().isEmpty() || towns(civ).isEmpty()) return;
		writer.happen(CROWNED, PLAYER, hero, "civ_id", civ, "site_id", capital(civ), "before_hfid", rulerOf(civ), "how", how, "form", feminine ? Order.FEMININE : Order.MASCULINE,
			"title", Reign.title(people, true, 0, feminine));
	}

	private void give(Reign reign, Order.Kind kind, Site site) {
		switch (kind) {
			case FEAST -> writer.happen(FEAST, PLAYER, reign.hero(), "civ_id", reign.civ(), "site_id", site.id());
			case WALL -> writer.happen(WALLED, PLAYER, reign.hero(), "civ_id", reign.civ(), "site_id", site.id(), "attacked", false);
			case RELIEF -> writer.markets().relieve(present.shortages().get(site.id()), "lord", reign.hero());
			case HOUSES -> writer.happen(GREW, PLAYER, reign.hero(), "site_id", site.id(), "room", Settlers.step(site), "came", Settlers.step(site) * 3 / 4);
			default -> { }
		}
	}

	private boolean commands(Reign reign, Site site) { return reign.fiefs().containsKey(site.id()) || reign.crowned() && isTown(site, reign.civ()); }

	/** Why this makes no sense in this town now, or an empty string. */
	private String problem(Reign reign, Order.Kind kind, Site site) {
		int people = present.people(site.id());
		return switch (kind) {
			case FEAST -> {
				Holding holding = reign.fiefs().getOrDefault(site.id(), reign.realm());
				yield holding.feasted() == present.seasons() ? "One feast a season is enough." : "";
			}
			case WALL -> present.isWalled(site.id()) ? "It has a wall." : TownPlan.isUnderground(site) ? "The mountain is wall enough."
				: site.type().equalsIgnoreCase("forest retreat") ? "Elves want no wall." : "";
			case RELIEF -> present.shortages().containsKey(site.id()) ? "" : "It lacks nothing.";
			case HOUSES -> present.roomIn(site.id()) + Settlers.step(site) > Present.capacity(site) * 3 / 2 ? "There is no room for more."
				: people < present.roomIn(site.id()) * 0.6 ? "Many houses stand empty." : "";
			default -> "";
		};
	}

	/** An enemy who asked for peace gets it. Others think about it once a season. */
	private void parley(Reign reign, int enemy) {
		Estate.Foe foe = foes(reign).stream().filter(f -> f.civ() == enemy).findFirst().orElse(null);
		if (foe == null || foe.asked() && !foe.offers()) return;
		if (foe.offers() || writer.chance(willingness(reign, enemy))) {
			writer.happen(PEACE, "source", enemy, "destination", reign.civ(), "site_id", capital(enemy), PLAYER, reign.hero());
		} else {
			writer.happen(PEACE_REFUSED, "source", enemy, "destination", reign.civ(), "site_id", capital(enemy), PLAYER, reign.hero());
		}
	}

	/** Chance that an enemy agrees to peace. The weak and the weary do so sooner. */
	private double willingness(Reign reign, int enemy) {
		double ours = people(reign.civ()), theirs = people(enemy);
		int years = present.wars().stream().filter(w -> w.aggressorId() == enemy && w.defenderId() == reign.civ() || w.defenderId() == enemy && w.aggressorId() == reign.civ())
			.mapToInt(w -> present.year() - w.startYear()).max().orElse(0);
		return Math.clamp(0.1 + 0.5 * ours / Math.max(1, ours + theirs) + Math.min(0.3, years * 0.05) - 0.08 * (Ambitions.aggression(present.entity(enemy)) - 1), 0.05, 0.9);
	}

	private int people(int civ) { return towns(civ).stream().mapToInt(s -> present.people(s.id())).sum(); }

	// --- What players see --------------------------------------------------------------------------------------------

	List<Estate> survey() { return present.reigns().stream().map(this::survey).toList(); }

	private Estate survey(Reign reign) {
		List<Estate.Town> towns = present.sites().stream().filter(s -> commands(reign, s)).map(s -> {
			Map<Order.Kind, String> problems = new EnumMap<>(Order.Kind.class);
			for (Order.Kind kind : List.of(Order.Kind.FEAST, Order.Kind.WALL, Order.Kind.RELIEF, Order.Kind.HOUSES)) {
				String problem = problem(reign, kind, s);
				if (!problem.isEmpty()) problems.put(kind, problem);
			}
			return new Estate.Town(s.id(), present.people(s.id()), reign.fiefs().containsKey(s.id()), Collections.unmodifiableMap(problems));
		}).sorted(Comparator.comparing((Estate.Town t) -> !t.own()).thenComparing(t -> -t.people()).thenComparing(Estate.Town::site)).toList();
		return new Estate(reign, towns, reign.crowned() ? List.of() : free(reign.civ()), backing(reign), needed(reign.civ()), foes(reign), others(reign), landTax(reign), crownTax(reign));
	}

	/** Towns that a ruler could give away. They keep the one they live in. */
	private List<Integer> free(int civ) {
		int capital = capital(civ);
		Site middle = present.site(capital);
		return towns(civ).stream().filter(s -> s.id() != capital && present.crowns().lordOf(s.id()).isEmpty())
			.sorted(Comparator.comparingInt((Site s) -> Ambitions.distance(s, middle)).thenComparingInt(Site::id)).map(Site::id).toList();
	}

	private int backing(Reign reign) {
		Set<Integer> behind = new TreeSet<>(reign.backers());
		behind.addAll(reign.fiefs().keySet());
		return (int) behind.stream().filter(s -> isTown(present.site(s), reign.civ())).count();
	}

	private int needed(int civ) { return Math.clamp((towns(civ).size() + 1) / 2, 1, MOST_BACKERS); }

	private List<Estate.Foe> foes(Reign reign) {
		if (!reign.crowned()) return List.of();
		List<Estate.Foe> foes = new ArrayList<>();
		Map<Integer, List<Site>> realms = writer.realms();
		for (EventCollection war : present.wars()) {
			int enemy = war.aggressorId() == reign.civ() ? war.defenderId() : war.defenderId() == reign.civ() ? war.aggressorId() : -1;
			if (!realms.containsKey(enemy) || foes.stream().anyMatch(f -> f.civ() == enemy)) continue;
			boolean marching = present.campaigns().stream().anyMatch(c -> c.isBetween(reign.civ(), enemy));
			foes.add(new Estate.Foe(enemy, reign.offers().contains(enemy), reign.parleys().getOrDefault(enemy, -1) == present.seasons(), marching,
				marching ? List.of() : writer.targets(realms, reign.civ(), enemy).stream().limit(TARGETS).map(Site::id).toList()));
		}
		return foes;
	}

	private List<Integer> others(Reign reign) {
		if (!reign.crowned()) return List.of();
		Map<Integer, List<Site>> realms = writer.realms();
		return realms.keySet().stream().filter(civ -> civ != reign.civ() && writer.canFight(realms, reign.civ(), civ)).toList();
	}
}
