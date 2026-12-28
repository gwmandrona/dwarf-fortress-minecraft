package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.market.Cause;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.plot.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.*;

/**
 * People who want something that they cannot have openly. They win over others in the towns around, who commit crimes for
 * them, and one day they reach for what they are after. Players can stop them, and so can bad luck.
 */
final class Schemers {
	/** How far, in world tiles, a villain's arm reaches. A player should be able to walk it. */
	static final int REACH = 12;
	private static final int MOST_PLOTS = 3, TOWNS_PER_PLOT = 8;
	private static final int MOST_HANDS = 2, MOST_CAPTIVES = 2;
	/** Grown people in a town, so that there is somebody to suspect. */
	private static final int FEWEST_SUSPECTS = 3;
	/** After this many crimes a villain is ready to reach for what they want. */
	private static final int READY = 4;
	private static final double BEGINS = 0.12, STRIKES = 0.22, DARES = 0.25, SLIPS = 0.07;
	private static final int CANDIDATES = 60;

	private record Scheme(HistoricalFigure villain, Plan plan, int target, int reason, int weight) {
	}

	private final Chronicler writer;
	private final Present present;

	Schemers(Chronicler writer, Present present) {
		this.writer = writer;
		this.present = present;
	}

	/** One season of all plots. With no strength, the villains of this world bide their time. */
	void season(Strength strength) {
		tidy();
		if (strength == null) return;
		for (Plot plot : List.copyOf(present.plots())) {
			// A player is after them, or needs them for something else.
			if (!writer.shield().figures().contains(plot.villain())) act(plot, strength);
		}
		List<Site> towns = towns();
		int most = Math.clamp(towns.size() / TOWNS_PER_PLOT, 1, MOST_PLOTS);
		if (present.plots().size() < most && writer.chance(strength.odds(BEGINS))) begin(towns);
	}

	/** Lets go of plots that have become pointless, and of those who were held for them. */
	void tidy() {
		for (Plot plot : List.copyOf(present.plots())) {
			if (isPointless(plot)) writer.happen(PLOT_OVER, "hfid", plot.villain());
		}
		new TreeMap<>(present.captives()).forEach((figure, captive) -> {
			// Night trolls have their own reasons, see Trolls.
			if (present.plotOf(captive.villain()).isPresent() || writer.trolls().isTroll(present.figure(captive.villain()))) return;
			int home = present.people(captive.home()) > 0 ? captive.home() : towns().stream()
				.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, present.site(captive.home()))).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
			writer.happen(FREED, "hfid", figure, "site_id", home);
		});
	}

	private boolean isPointless(Plot plot) {
		HistoricalFigure villain = present.figure(plot.villain());
		Site home = present.site(present.homeOf(plot.villain()));
		if (!villain.isAlive() || home == null || present.people(home.id()) == 0) return true;
		return switch (plot.plan()) {
			case USURP -> {
				Entity realm = present.entity(plot.target());
				yield realm == null || holderOfOffice(realm).filter(f -> f.id() != villain.id()).isEmpty();
			}
			case REVENGE -> present.figure(plot.target()) == null || !present.figure(plot.target()).isAlive();
			case TREASURE -> {
				Artifact artifact = present.artifact(plot.target());
				yield artifact == null || artifact.holderId() < 0 && artifact.siteId() < 0 || artifact.holderId() == villain.id()
					|| writer.shield().artifacts().contains(artifact.id());
			}
			case TREASON -> present.holderOf(home) == plot.target() || !isAtWar(present.holderOf(home), plot.target());
		};
	}

	private Optional<HistoricalFigure> holderOfOffice(Entity realm) {
		return realm.assignments().stream().limit(1).map(a -> present.figure(a.figureId())).filter(f -> f != null && f.isAlive()).findFirst();
	}

	private boolean isAtWar(int a, int b) {
		return present.wars().stream().anyMatch(w -> w.aggressorId() == a && w.defenderId() == b || w.aggressorId() == b && w.defenderId() == a);
	}

	/** Where people live who could be part of this: goblins settle such matters in the open, and bandits and players have their own law. */
	private List<Site> towns() {
		return present.sites().stream().filter(s -> present.holderOf(s) >= 0 && !Outlaws.isCamp(s) && !present.isPlayersOwn(s.id())
			&& !present.entity(present.holderOf(s)).race().equalsIgnoreCase("GOBLIN")).toList();
	}

	private List<HistoricalFigure> able(Site town) {
		return writer.grown(town.id()).stream().filter(f -> !f.race().equalsIgnoreCase("GOBLIN") && !Beasts.isBeast(f)
			&& !present.mad().containsKey(f.id()) && present.plots().stream().noneMatch(p -> p.involves(f.id()))).toList();
	}

	// --- How a plot begins -------------------------------------------------------------------------------------------

	/** Someone in one of these towns begins to scheme: first those of whom the export says so, then anyone with a reason. */
	private Optional<Plot> begin(List<Site> towns) {
		List<HistoricalFigure> people = new ArrayList<>(towns.stream().filter(s -> writer.grown(s.id()).size() >= FEWEST_SUSPECTS)
			.flatMap(s -> able(s).stream()).filter(f -> !present.hasSchemed(f.id())).toList());
		List<Scheme> schemes = new ArrayList<>();
		for (HistoricalFigure figure : people) recorded(figure).ifPresent(schemes::add);
		if (schemes.isEmpty()) {
			Collections.shuffle(people, writer.random());
			for (HistoricalFigure figure : people.subList(0, Math.min(CANDIDATES, people.size()))) schemes.addAll(wishes(figure));
		}
		int all = schemes.stream().mapToInt(Scheme::weight).sum();
		if (all == 0) return Optional.empty();
		int pick = writer.random().nextInt(all), next = 0;
		while (pick >= schemes.get(next).weight()) pick -= schemes.get(next++).weight();
		Scheme chosen = schemes.get(next);
		writer.happen(PLOT, "hfid", chosen.villain().id(), "plan", chosen.plan().name(), "target", chosen.target(), "reason", chosen.reason());
		return present.plotOf(chosen.villain().id());
	}

	/** The plot that Dwarf Fortress wrote down for them, if it can go on here. */
	private Optional<Scheme> recorded(HistoricalFigure figure) {
		for (String line : figure.fields().all(Intrigue.FIELD)) {
			Intrigue intrigue = Intrigue.parse(line);
			Plan plan = intrigue.onHold() ? null : intrigue.plan();
			if (plan == null) continue;
			Scheme scheme = switch (plan) {
				case TREASURE -> new Scheme(figure, plan, intrigue.artifact(), -1, 1);
				case REVENGE -> new Scheme(figure, plan, intrigue.victim(), lostTo(figure, intrigue.victim()), 1);
				default -> {
					Entity realm = present.entity(intrigue.entity());
					yield realm != null ? new Scheme(figure, Plan.USURP, realm.id(), claimTo(realm, figure), 1)
						: usurping(figure).orElse(null);
				}
			};
			if (scheme != null && isPossible(scheme)) return Optional.of(scheme);
		}
		return Optional.empty();
	}

	private boolean isPossible(Scheme s) { return !isPointless(new Plot(s.villain().id(), s.plan(), s.target(), s.reason(), List.of(), 0)); }

	/** The relative of theirs whom this figure killed, or -1. */
	private int lostTo(HistoricalFigure figure, int killer) {
		Ambition wish = writer.ambitions().of(figure);
		return wish.kind() == Ambition.Kind.AVENGE && wish.targetId() == killer ? wish.lost() : -1;
	}

	/** Everything this person might do. What has a reason in their past weighs most. */
	private List<Scheme> wishes(HistoricalFigure figure) {
		List<Scheme> wishes = new ArrayList<>();
		Ambition wish = writer.ambitions().of(figure);
		if (wish.kind() == Ambition.Kind.AVENGE && isWithinReach(figure, wish.targetId())) {
			wishes.add(new Scheme(figure, Plan.REVENGE, wish.targetId(), wish.lost(), 6));
		}
		figure.relationships().stream().filter(r -> r.type().contains("grudge") && isWithinReach(figure, r.figureId())).findFirst()
			.ifPresent(r -> wishes.add(new Scheme(figure, Plan.REVENGE, r.figureId(), -1, 2)));
		if (!writer.holdsOffice(figure)) usurping(figure).ifPresent(wishes::add);
		treasure(figure).ifPresent(wishes::add);
		Site home = present.site(present.homeOf(figure.id()));
		int holder = present.holderOf(home);
		for (EventCollection war : present.wars()) {
			int enemy = war.aggressorId() == holder ? war.defenderId() : war.defenderId() == holder ? war.aggressorId() : -1;
			if (enemy < 0 || present.entity(enemy) == null || present.entity(enemy).race().equalsIgnoreCase("GOBLIN")) continue;
			boolean theirs = home.civId() == enemy && figure.race().equalsIgnoreCase(present.entity(enemy).race());
			wishes.add(new Scheme(figure, Plan.TREASON, enemy, theirs ? figure.id() : -1, theirs ? 6 : 1));
		}
		wishes.removeIf(s -> !isPossible(s));
		return wishes;
	}

	/** Beasts and those far away are for avengers with swords, not for schemers. */
	private boolean isWithinReach(HistoricalFigure figure, int target) {
		HistoricalFigure other = present.figure(target);
		Site there = other == null || Beasts.isBeast(other) ? null : present.site(present.homeOf(target));
		return there != null && present.people(there.id()) > 0 && Ambitions.distance(there, present.site(present.homeOf(figure.id()))) <= 2 * REACH;
	}

	private Optional<Scheme> usurping(HistoricalFigure figure) {
		Site home = present.site(present.homeOf(figure.id()));
		Entity town = present.entity(home.ownerId());
		Entity realm = town != null && holderOfOffice(town).isPresent() ? town : present.entity(present.holderOf(home));
		if (realm == null || holderOfOffice(realm).isEmpty()) return Optional.empty();
		int claim = claimTo(realm, figure);
		return Optional.of(new Scheme(figure, Plan.USURP, realm.id(), claim, claim < 0 ? 1 : claim == figure.id() ? 3 : 6));
	}

	/** A parent who ruled before, or the figure itself for someone who fought without thanks, or -1. */
	private int claimTo(Entity realm, HistoricalFigure figure) {
		for (HistoricalFigure.FigureLink link : figure.figureLinks()) {
			if ((link.type().equals("mother") || link.type().equals("father")) && writer.history().hasRuled(link.figureId(), realm.id())) return link.figureId();
		}
		return writer.history().killsBy(figure.id()).isEmpty() ? -1 : figure.id();
	}

	/** Something that they or their parents made, or else the pride of a town nearby. */
	private Optional<Scheme> treasure(HistoricalFigure figure) {
		Site home = present.site(present.homeOf(figure.id()));
		List<Artifact> kept = present.artifacts().stream().filter(a -> !a.name().isBlank() && a.holderId() < 0 && a.siteId() >= 0
			&& present.people(a.siteId()) > 0 && !writer.shield().artifacts().contains(a.id())
			&& Ambitions.distance(present.site(a.siteId()), home) <= 2 * REACH).toList();
		for (Artifact artifact : kept) {
			int maker = writer.history().makerOf(artifact);
			boolean kin = maker == figure.id() || maker >= 0 && figure.figureLinks().stream().anyMatch(l -> l.figureId() == maker
				&& (l.type().equals("mother") || l.type().equals("father")));
			// A maker sees their work every day if it is kept at home.
			if (kin && (maker != figure.id() || artifact.siteId() != home.id())) return Optional.of(new Scheme(figure, Plan.TREASURE, artifact.id(), maker, 6));
		}
		return writer.any(kept).map(a -> new Scheme(figure, Plan.TREASURE, a.id(), -1, 1));
	}

	// --- What a plot does --------------------------------------------------------------------------------------------

	private void act(Plot plot, Strength strength) {
		if (isPointless(plot)) {
			writer.happen(PLOT_OVER, "hfid", plot.villain());
			return;
		}
		if (plot.lieutenant().isEmpty()) {
			recruit(plot, Agent.Rank.LIEUTENANT, null);
		} else if (plot.hands().isEmpty() || plot.hands().size() < MOST_HANDS && writer.chance(0.2)) {
			recruit(plot, Agent.Rank.HAND, null);
		} else if (plot.crimes() >= READY && writer.chance(strength.odds(DARES))) {
			dare(plot);
		} else if (writer.chance(strength.odds(STRIKES))) {
			writer.any(plot.hands()).filter(h -> !writer.shield().figures().contains(h.figure())).ifPresent(hand -> {
				// A villain can always make a mistake.
				if (commit(plot, hand) && writer.chance(SLIPS)) expose(plot, "", present.homeOf(plot.villain()), false);
			});
		}
	}

	/**
	 * Wins someone over, in a town of their own if possible, so there is a way to follow from one to the next.
	 *
	 * @param near only in this town and those around it, or null for anywhere within reach
	 */
	private Optional<Agent> recruit(Plot plot, Agent.Rank rank, Site near) {
		Site home = present.site(present.homeOf(plot.villain()));
		Set<Integer> taken = new HashSet<>(Set.of(home.id()));
		plot.agents().forEach(a -> taken.add(present.homeOf(a.figure())));
		HistoricalFigure villain = present.figure(plot.villain());
		List<Site> within = towns().stream().filter(s -> Ambitions.distance(s, home) <= REACH && writer.grown(s.id()).size() >= FEWEST_SUSPECTS)
			.filter(s -> near == null || s.id() == near.id() || Ambitions.distance(s, near) <= REACH / 2).toList();
		List<Site> fresh = within.stream().filter(s -> !taken.contains(s.id())).toList();
		// As often as not, it happens right where the player is.
		boolean here = near != null && fresh.contains(near) && !able(near).isEmpty() && writer.chance(0.5);
		List<HistoricalFigure> able = (here ? List.of(near) : fresh.isEmpty() ? within : fresh).stream().flatMap(s -> able(s).stream())
			.filter(f -> !writer.holdsOffice(f) && f.id() != plot.villain() && !(plot.plan() == Plan.REVENGE && f.id() == plot.target())).toList();
		return writer.any(able).map(f -> {
			boolean kin = villain.figureLinks().stream().anyMatch(l -> l.figureId() == f.id() && !l.type().equals("deity"));
			boolean bitter = f.relationships().stream().anyMatch(r -> r.type().contains("grudge") && present.figure(r.figureId()) != null
				&& present.figure(r.figureId()).isAlive());
			Agent.Hold hold = kin ? Agent.Hold.KIN : bitter ? Agent.Hold.GRUDGE : writer.chance(0.6) ? Agent.Hold.BRIBE : Agent.Hold.FEAR;
			writer.happen(AGENT, "hfid", f.id(), "villain_hfid", plot.villain(), "rank", rank.name(), "hold", hold.name());
			return new Agent(f.id(), rank, hold);
		});
	}

	/** False if there is nothing to be done where this hand lives. */
	private boolean commit(Plot plot, Agent hand) {
		Site town = present.site(present.homeOf(hand.figure()));
		if (town == null || present.people(town.id()) == 0) return false;
		// Nobody is taken from a town that a player is in or cares about. Coffers and barns are fair game.
		List<HistoricalFigure> victims = writer.isSafe(town) ? List.of() : able(town).stream().filter(f -> f.id() != hand.figure() && !writer.holdsOffice(f)).toList();
		List<Crime> ways = new ArrayList<>(List.of(Crime.ROBBERY, Crime.ARSON));
		long held = present.captives().values().stream().filter(c -> c.villain() == plot.villain()).count();
		if (victims.size() >= FEWEST_SUSPECTS) {
			if (held < MOST_CAPTIVES) ways.addAll(List.of(Crime.KIDNAPPING, Crime.KIDNAPPING, Crime.KIDNAPPING));
			ways.add(Crime.MURDER);
		}
		Crime crime = writer.any(ways).orElseThrow();
		int victim = crime == Crime.KIDNAPPING || crime == Crime.MURDER ? writer.any(victims).orElseThrow().id() : -1;
		switch (crime) {
			case KIDNAPPING -> writer.happen(crime.event(), "snatcher_hfid", -1, "target_hfid", victim, "site_id", town.id(), Crime.VILLAIN, plot.villain(), Crime.HAND, hand.figure());
			case MURDER -> writer.happen(crime.event(), "hfid", victim, "slayer_hfid", -1, "slayer_race", "", "cause", "murdered", "site_id", town.id(),
				Crime.VILLAIN, plot.villain(), Crime.HAND, hand.figure());
			case ROBBERY, ARSON -> {
				writer.happen(crime.event(), "site_id", town.id(), Crime.VILLAIN, plot.villain(), Crime.HAND, hand.figure());
				if (crime == Crime.ARSON) writer.markets().empty(town, Cause.FIRE, -1);
			}
		}
		return true;
	}

	/** The villain reaches for what it was all about. Waits if a player would lose something they care about. */
	private void dare(Plot plot) {
		int villain = plot.villain();
		Site home = present.site(present.homeOf(villain));
		switch (plot.plan()) {
			case USURP -> {
				Entity realm = present.entity(plot.target());
				HistoricalFigure ruler = holderOfOffice(realm).orElseThrow();
				Entity.Assignment office = realm.assignments().getFirst();
				if (isSpared(ruler)) return;
				murder(ruler, -1, villain);
				writer.happen(APPOINTED, "civ_id", realm.id(), "hfid", villain, "link", "position", "position_id", office.positionId(), "assignment_id", office.id(),
					"site_id", home.id());
			}
			case REVENGE -> {
				HistoricalFigure target = present.figure(plot.target());
				if (isSpared(target)) return;
				murder(target, villain, villain);
			}
			case TREASURE -> {
				Artifact artifact = present.artifact(plot.target());
				Site keep = present.site(artifact.siteId() >= 0 ? artifact.siteId() : present.homeOf(artifact.holderId()));
				if (writer.isSafe(keep) || artifact.holderId() >= 0 && writer.shield().figures().contains(artifact.holderId())) return;
				writer.happen(STOLEN, "artifact_id", artifact.id(), "hist_figure_id", villain, "site_id", keep == null ? -1 : keep.id());
			}
			case TREASON -> {
				int holder = present.holderOf(home);
				if (writer.isSafe(home) || !writer.hasHomesLeft(writer.realms().getOrDefault(holder, List.of()))) return;
				writer.happen(SEIZED, "attacker_civ_id", plot.target(), "defender_civ_id", holder, "new_site_civ_id", plot.target(), "site_id", home.id(), TRAITOR, villain);
				writer.happen(GOVERNOR, "attacker_civ_id", plot.target(), "new_site_civ_id", plot.target(), "new_leader_hfid", villain, "site_id", home.id());
			}
		}
		writer.happen(PLOT_OVER, "hfid", villain);
		tidy();
	}

	private boolean isSpared(HistoricalFigure figure) {
		return writer.shield().figures().contains(figure.id()) || writer.isSafe(present.site(present.homeOf(figure.id())));
	}

	private void murder(HistoricalFigure victim, int slayer, int villain) {
		writer.happen(DIED, "hfid", victim.id(), "slayer_hfid", slayer, "slayer_race", slayer < 0 ? "" : present.figure(slayer).race(), "cause", "murdered",
			"site_id", present.homeOf(victim.id()), Crime.VILLAIN, villain);
	}

	// --- How a plot ends ---------------------------------------------------------------------------------------------

	/** @param alive true if the villain fell into the hands of a player and still has to answer for it */
	private void expose(Plot plot, String player, int site, boolean alive) {
		Object[] fields = {"hfid", plot.villain(), "site_id", site, "plan", plot.plan().name(), "target", plot.target()};
		writer.happen(EXPOSED, player.isEmpty() ? fields : Chronicler.and(fields, PLAYER, player));
		if (player.isEmpty() || alive) {
			writer.happen(DIED, "hfid", plot.villain(), "slayer_hfid", -1, "slayer_race", "", "cause", "executed", "site_id", site);
		}
		tidy();
	}

	/** See {@link Chronicler#exposeVillain}. The deeds come between, because one of them may be the villain's death. */
	void expose(int villain, String player, int site, boolean alive, List<Deed> deeds) {
		Plot plot = present.plotOf(villain).orElse(null);
		if (plot != null) writer.happen(EXPOSED, "hfid", villain, "site_id", site, "plan", plot.plan().name(), "target", plot.target(), PLAYER, player);
		deeds.forEach(writer::record);
		if (alive && present.figure(villain).isAlive()) {
			writer.happen(DIED, "hfid", villain, "slayer_hfid", -1, "slayer_race", "", "cause", "executed", "site_id", site);
		}
		tidy();
	}

	/** Someone no longer works for a villain. */
	void lose(int villain, int agent, boolean punished, String player) {
		if (present.plotOf(villain).filter(p -> p.involves(agent)).isEmpty()) return;
		writer.happen(AGENT_LOST, "hfid", agent, "villain_hfid", villain);
		if (punished) writer.happen(CONVICTED, "convicted_hfid", agent, "crime", "plotting against their neighbors", "site_id", present.homeOf(agent), PLAYER, player);
	}

	/** A crime in this town or not far from it, for a player to look into. Nothing happens if nobody could be behind it. */
	void strikeNear(int town) {
		tidy();
		Site near = present.site(town);
		if (near == null) return;
		for (Plot plot : List.copyOf(present.plots())) {
			Site home = present.site(present.homeOf(plot.villain()));
			if (writer.shield().figures().contains(plot.villain()) || home == null || Ambitions.distance(home, near) > REACH) continue;
			if (complete(plot, near)) return;
		}
		List<Site> around = towns().stream().filter(s -> s.id() != town && Ambitions.distance(s, near) <= REACH).toList();
		begin(around).or(() -> begin(towns().stream().filter(s -> s.id() == town).toList())).ifPresent(plot -> complete(plot, near));
	}

	/** Finds whoever is missing for a whole trail, and has them strike. */
	private boolean complete(Plot plot, Site near) {
		if (plot.lieutenant().isEmpty()) recruit(plot, Agent.Rank.LIEUTENANT, null);
		Plot now = present.plotOf(plot.villain()).orElseThrow();
		if (now.lieutenant().isEmpty()) return false;
		Optional<Agent> hand = now.hands().stream().filter(h -> !writer.shield().figures().contains(h.figure()) && present.homeOf(h.figure()) >= 0
			&& Ambitions.distance(present.site(present.homeOf(h.figure())), near) <= REACH / 2).findFirst().or(() -> recruit(now, Agent.Rank.HAND, near));
		return hand.isPresent() && commit(present.plotOf(plot.villain()).orElseThrow(), hand.get());
	}
}
