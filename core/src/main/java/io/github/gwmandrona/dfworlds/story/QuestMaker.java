package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.beast.Telling;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Lore;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.stream.Stream;

/**
 * Finds what history left unfinished and who would ask a stranger to finish it.
 * The same export and deeds always give the same quests.
 */
public final class QuestMaker {
	private final History history;
	private final Residents residents;

	private final IntPredicate dungeons;

	public QuestMaker(History history, Residents residents) { this(history, residents, site -> false); }

	/** @param dungeons true for the places that have something below them */
	public QuestMaker(History history, Residents residents, IntPredicate dungeons) {
		this.history = history;
		this.residents = residents;
		this.dungeons = dungeons;
	}

	public List<Quest> open(Collection<Deed> deeds) {
		Set<Integer> slain = new HashSet<>();
		Set<Integer> returned = new HashSet<>(), cleared = new HashSet<>();
		for (Deed deed : deeds) {
			if (deed.endsLife()) slain.add(deed.subjectId());
			if (deed.kind() == Deed.Kind.RETURNED) returned.add(deed.subjectId());
			if (deed.kind() == Deed.Kind.CLEARED) cleared.add(deed.subjectId());
		}
		List<Quest> quests = new ArrayList<>();
		for (HistoricalFigure figure : history.world().figures()) {
			if (!figure.isAlive() || figure.deity() || figure.force() || slain.contains(figure.id()) || !Beasts.isBeast(figure) && figure.birthYear() >= 0 && !Ages.isGrown(figure, history.world().currentYear())) continue;
			if (history.killsBy(figure.id()).isEmpty()) continue;
			(Beasts.isBeast(figure) ? hunt(figure) : feud(figure, slain)).ifPresent(quests::add);
		}
		for (Artifact artifact : history.world().artifacts()) {
			if (!returned.contains(artifact.id())) recovery(artifact, slain).ifPresent(quests::add);
		}
		for (Site site : history.world().sites()) if (!cleared.contains(site.id())) rest(site).ifPresent(quests::add);
		quests.sort(Comparator.comparingInt(Quest::renown).reversed().thenComparing(Quest::key));
		return quests;
	}

	private Optional<Quest> hunt(HistoricalFigure beast) {
		if (siteId(beast) < 0 && !Caverns.isBelow(beast)) return Optional.empty();
		List<HistoricalEvent> kills = history.killsBy(beast.id());
		// Whoever lost family asks first, then anyone from a town it struck, then the nearest town.
		Optional<Giver> giver = kills.stream().flatMap(e -> mourners(History.id(e, History.VICTIM), beast.id())).findFirst()
				.or(() -> kills.stream().map(e -> leaderOf(History.id(e, History.SITE))).flatMap(Optional::stream).findFirst())
				.or(() -> history.homeOf(beast).flatMap(this::nearestTown));
		return giver.map(g -> {
			String name = history.figureName(beast.id());
			String race = Names.race(beast);
			String loss = g.victimId() >= 0
					? name + " killed " + g.relation() + ", " + history.figureName(g.victimId()) + "."
					: name + " has killed " + count(kills.size()) + " that we know of.";
			String where = siteId(beast) < 0 ? "It was last seen in " + Caverns.describe(history, beast, g.siteId()) + "." : where(siteId(beast));
			return new Quest(Quest.Kind.SLAY_BEAST, beast.id(), siteId(beast), g.figure().id(), g.siteId(),
					50 + 5 * Math.min(kills.size(), 20), "Slay the " + race + " " + name,
					Names.sentences(loss + " " + where + Telling.advice(history.world(), beast) + " Will you end this?"));
		});
	}

	private Optional<Quest> feud(HistoricalFigure killer, Set<Integer> slain) {
		// Nobody can be sent after someone who may be anywhere.
		if (siteId(killer) < 0) return Optional.empty();
		for (HistoricalEvent kill : history.killsBy(killer.id())) {
			// Deaths in battle are war, not murder.
			if (!History.text(kill, "cause").startsWith("murder") && !History.text(kill, "death_cause").startsWith("murder")) continue;
			int victim = History.id(kill, History.VICTIM);
			Optional<Giver> giver = mourners(victim, killer.id()).filter(g -> !slain.contains(g.figure().id())).findFirst();
			if (giver.isEmpty()) continue;
			String name = history.figureName(killer.id());
			return Optional.of(new Quest(Quest.Kind.SETTLE_GRUDGE, killer.id(), siteId(killer),
					giver.get().figure().id(), giver.get().siteId(), 25, "Avenge " + history.figureName(victim),
					Names.sentences(name + " murdered " + giver.get().relation() + ", " + history.figureName(victim)
							+ ", in the year " + kill.year() + " and still walks free. " + where(siteId(killer)))));
		}
		return Optional.empty();
	}

	private Optional<Quest> recovery(Artifact artifact, Set<Integer> slain) {
		String name = Names.within(artifact.name());
		if (name.isEmpty()) return Optional.empty();
		Optional<HistoricalFigure> thief = history.figure(artifact.holderId()).filter(HistoricalFigure::isAlive).filter(f -> Beasts.isBeast(f) || Outlaws.isBandit(history, f))
				.filter(f -> !slain.contains(f.id()));
		Optional<Site> ruin = history.site(artifact.siteId()).filter(s -> SiteFate.of(history, s).kind() != SiteFate.Kind.STANDING);
		if (thief.isEmpty() && ruin.isEmpty()) return Optional.empty();
		Optional<Giver> giver = history.eventsAbout(artifact).stream()
				.map(e -> leaderOf(History.id(e, History.SITE))).flatMap(Optional::stream).findFirst()
				.or(() -> ruin.or(() -> thief.flatMap(history::homeOf)).flatMap(this::nearestTown));
		int place = thief.map(this::siteId).orElseGet(() -> ruin.map(Site::id).orElse(-1));
		String fate = thief.map(f -> history.figureName(f.id()) + (Beasts.isGuardian(f) ? " has guarded it since before history began." : " took it."))
				.orElseGet(() -> SiteFate.of(history, ruin.orElseThrow()).kind().ruined()
					? "It was left behind when " + history.siteName(place) + " fell."
					: SiteFate.isMysterious(ruin.get()) ? "It has lain there since before history began." : "It was carried off long ago.");
		String thing = !artifact.itemSubtype().isBlank() ? artifact.itemSubtype()
			: !artifact.itemType().isBlank() ? artifact.itemType() : "treasure";
		return giver.map(g -> new Quest(Quest.Kind.RECOVER_ARTIFACT, artifact.id(), place, g.figure().id(), g.siteId(),
				thief.isPresent() ? 60 : 35, "Recover " + name,
				Names.sentences(name + " is " + Names.withArticle(thing.toLowerCase(Locale.ROOT)) + " our people still sing about. " + fate + " " + where(place))));
	}

	/** The dead of a tomb who do not rest, and the thing in a vault. Lairs and the like have a beast that can be hunted. */
	private Optional<Quest> rest(Site site) {
		Make make = Dungeon.makeOf(site);
		if (make != Make.TOMB && make != Make.VAULT || !dungeons.test(site.id())) return Optional.empty();
		List<Lore.Burial> dead = make == Make.TOMB ? Lore.burials(history, site.id()) : List.of();
		// Their own family first.
		Optional<Giver> kin = dead.stream().flatMap(b -> mourners(b.figure().id(), -1)).findFirst();
		int danger = Dungeon.dangerOf(history, site);
		String name = history.siteName(site.id());
		String why;
		if (make == Make.VAULT) why = name + " was sealed before my time, and something in it stirs. I want it gone before it finds the way out.";
		else if (kin.isPresent()) why = kin.get().relation() + ", " + history.figureName(kin.get().victimId()) + ", was laid to rest in " + name + ". But the dead walk down there.";
		else if (dead.isEmpty()) why = "nobody knows any more who lies in " + name + ". But the dead walk down there.";
		else why = history.figureName(dead.getFirst().figure().id()) + " was laid to rest in " + name + (dead.size() > 1 ? ", and others after." : ".") + " But the dead walk down there.";
		String words = Names.sentences(why + " " + Dungeon.word(danger) + ", they say. Will you put an end to it?");
		return kin.or(() -> nearestTown(site)).map(g -> new Quest(Quest.Kind.CLEAR_DUNGEON, site.id(), site.id(), g.figure().id(), g.siteId(), 40 + 10 * danger,
			(make == Make.TOMB ? "Lay the dead to rest in " : "Open ") + name, words));
	}

	private record Giver(HistoricalFigure figure, int siteId, String relation, int victimId) {}

	/** Living relatives of a victim who can be met in a town. */
	private Stream<Giver> mourners(int victimId, int killerId) {
		return history.figure(victimId).stream().flatMap(v -> v.figureLinks().stream()).flatMap(link -> {
			String relation = switch (link.type()) {
				// The link names what the other person is to the victim, so turn it around.
				case "mother", "father" -> "my child";
				case "child" -> "my parent";
				case "spouse" -> "my spouse";
				default -> "";
			};
			if (relation.isEmpty() || link.figureId() == killerId) return Stream.empty();
			return history.figure(link.figureId()).flatMap(f -> history.homeOf(f)
					.filter(s -> residents.of(s.id()).contains(f))
					.map(s -> new Giver(f, s.id(), relation, victimId))).stream();
		});
	}

	private Optional<Giver> leaderOf(int siteId) {
		// Bandits have troubles too, but nobody should solve them.
		if (history.site(siteId).filter(Outlaws::isCamp).isPresent()) return Optional.empty();
		return residents.of(siteId).stream().findFirst().map(f -> new Giver(f, siteId, "", -1));
	}

	private Optional<Giver> nearestTown(Site from) {
		return history.world().sites().stream().filter(s -> leaderOf(s.id()).isPresent())
				.min(Comparator.comparingInt((Site s) -> Math.max(Math.abs(s.coord().x() - from.coord().x()), Math.abs(s.coord().y() - from.coord().y())))
						.thenComparingInt(Site::id))
				.flatMap(s -> leaderOf(s.id()));
	}

	private int siteId(HistoricalFigure figure) { return history.homeOf(figure).map(Site::id).orElse(-1); }

	private String where(int siteId) {
		return siteId < 0 ? "No one knows where to look." : "Look in " + history.siteName(siteId) + ".";
	}

	private static String count(int kills) { return kills == 1 ? "one person" : kills + " people"; }
}
