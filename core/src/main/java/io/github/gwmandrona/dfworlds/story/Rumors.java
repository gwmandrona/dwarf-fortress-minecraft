package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.beast.Telling;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Lore;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.lore.Scribe;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Experiments;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import java.util.*;

/**
 * What townspeople tell a stranger about the land around them: one rumor for each place worth going to. Everything in
 * them is really there, because beasts and treasures come from open quests, which decide what is put into the world.
 */
public final class Rumors {
	public enum Kind { BEAST, BANDITS, TREASURE, RUIN, NECROMANCER, DUNGEON }

	/** World tiles that word travels. */
	private static final int REACH = 12;
	/** Places that the people of one town talk about. */
	private static final int PER_TOWN = 8;
	/** Danger counts as this many tiles more, so a newcomer hears of easier places first. */
	private static final int BEAST_DETOUR = 3;
	/** The same for each rumor of the same kind the player knows, so they hear of different things. */
	private static final int REPEAT_DETOUR = 3;

	private static final int CARAVAN_YEARS = 2;

	/** @param label a short name for the map, such as "Dragon: The Scorched Maw" */
	public record Rumor(int siteId, Kind kind, String label, String words) {}

	private final History history;
	private final Set<Integer> slain = new HashSet<>();
	private final Map<Integer, Rumor> bySite = new LinkedHashMap<>();

	/** @param deeds what players have done, so nobody talks about a beast that is dead */
	public Rumors(History history, QuestMaker quests, Collection<Deed> deeds) {
		this.history = history;
		Map<Integer, Quest> beasts = new HashMap<>(), treasures = new HashMap<>(), dungeons = new HashMap<>();
		// The most renowned come first, and only those count.
		for (Quest quest : quests.open(deeds)) {
			if (quest.kind() == Quest.Kind.SLAY_BEAST) beasts.putIfAbsent(quest.targetSiteId(), quest);
			if (quest.kind() == Quest.Kind.RECOVER_ARTIFACT) treasures.putIfAbsent(quest.targetSiteId(), quest);
			if (quest.kind() == Quest.Kind.CLEAR_DUNGEON) dungeons.putIfAbsent(quest.targetSiteId(), quest);
		}
		Set<Integer> reclaimed = new HashSet<>();
		deeds.stream().filter(d -> d.kind() == Deed.Kind.SLEW).forEach(d -> slain.add(d.subjectId()));
		deeds.stream().filter(d -> d.kind() == Deed.Kind.RECLAIMED).forEach(d -> reclaimed.add(d.subjectId()));
		for (Site site : history.world().sites()) {
			if (reclaimed.contains(site.id())) continue;
			Rumor rumor = rumor(site, beasts.get(site.id()), treasures.get(site.id()), dungeons.get(site.id()));
			if (rumor != null) bySite.put(site.id(), rumor);
		}
	}

	/** What is said about this place now, if anything. */
	public Optional<Rumor> about(int siteId) { return Optional.ofNullable(bySite.get(siteId)); }

	/**
	 * What someone in this town would tell next.
	 *
	 * @param heard sites the player has heard a rumor about
	 * @param known other sites the player needs no rumor about
	 */
	public Optional<Rumor> next(Site town, Collection<Integer> heard, Collection<Integer> known) {
		Map<Kind, Integer> told = new EnumMap<>(Kind.class);
		heard.forEach(id -> about(id).ifPresent(r -> told.merge(r.kind(), 1, Integer::sum)));
		return bySite.values().stream().filter(r -> r.siteId() != town.id() && distance(town, r) <= REACH)
				.sorted(Comparator.comparingInt((Rumor r) -> effort(town, r)).thenComparingInt(Rumor::siteId)).limit(PER_TOWN)
				.filter(r -> !heard.contains(r.siteId()) && !known.contains(r.siteId()))
				.min(Comparator.comparingInt((Rumor r) -> effort(town, r) + REPEAT_DETOUR * told.getOrDefault(r.kind(), 0))
						.thenComparingInt(Rumor::siteId));
	}

	private int effort(Site town, Rumor rumor) {
		return distance(town, rumor) + (rumor.kind() == Kind.BEAST || rumor.kind() == Kind.NECROMANCER || rumor.kind() == Kind.DUNGEON ? BEAST_DETOUR : 0);
	}

	private int distance(Site town, Rumor rumor) {
		Coord there = history.site(rumor.siteId()).orElseThrow().coord();
		return Math.max(Math.abs(there.x() - town.coord().x()), Math.abs(there.y() - town.coord().y()));
	}

	private Rumor rumor(Site site, Quest beast, Quest treasure, Quest dungeon) {
		SiteFate fate = SiteFate.of(history, site);
		String place = history.siteName(site.id());
		if (beast != null) {
			HistoricalFigure figure = history.figure(beast.targetId()).orElseThrow();
			String race = Names.race(figure), name = Names.within(figure.name());
			int kills = history.killsBy(figure.id()).size();
			if (Nightfolk.isTroll(history.world(), figure)) return troll(site, figure);
			return new Rumor(site.id(), Kind.BEAST, label(race, site), Names.sentences(Names.withArticle(race) + (name.isEmpty() ? "" : " called " + name)
					+ " lives in " + place + ". It has killed " + (kills == 1 ? "one person" : kills + " people") + " that we know of, so do not go there unprepared."
					+ Telling.advice(history.world(), figure)
					+ (treasure == null ? "" : " They say it sits on " + treasure(treasure).replaceAll(",$", "") + ".")));
		}
		HistoricalFigure troll = fate.kind() == SiteFate.Kind.STANDING && site.ownerId() >= 0 ? null : history.livingAt(site.id()).stream()
			.filter(f -> Nightfolk.isTroll(history.world(), f) && !Nightfolk.isYoung(f, history.world().currentYear()) && !slain.contains(f.id())).findFirst().orElse(null);
		if (troll != null) return troll(site, troll);
		if (Outlaws.isCamp(site) && fate.kind() == SiteFate.Kind.STANDING) {
			String chief = Outlaws.chiefOf(history, site).map(f -> " They follow " + Names.within(f.name()) + ".").orElse("");
			return new Rumor(site.id(), Kind.BANDITS, label("bandits", site), Names.sentences("bandits camp at " + place + "." + chief + robbed(site)
					+ (treasure == null ? " What they have robbed is there for the taking." : " They say " + treasure(treasure) + " is among their loot.")));
		}
		HistoricalFigure necromancer = site.type().contains("tower") ? history.livingAt(site.id()).stream().filter(Scribe::isNecromancer).findFirst().orElse(null) : null;
		if (necromancer != null) {
			String name = Names.within(necromancer.name());
			return new Rumor(site.id(), Kind.NECROMANCER, label("necromancer", site), Names.sentences((name.isEmpty() ? "someone" : name) + " knows the secrets of life and death. The dead walk around "
					+ place + " and do as they are told. They say it can be learned there, but nobody decent would."
					+ (Experiments.kindsOf(history.world(), necromancer.id()).isEmpty() ? "" : " Things that went wrong in there crawl around outside at night.")));
		}
		if (dungeon != null) return dungeon(site, treasure);
		if (treasure != null) {
			return new Rumor(site.id(), Kind.TREASURE, label("treasure", site), Names.sentences(treasure(treasure) + " is said to lie in " + place + "."
					+ (fate.kind().ruined() ? " " + fate.describe(history) : "") + guarded(site) + " Nobody has brought it back."));
		}
		if (fate.kind().ruined()) {
			return new Rumor(site.id(), Kind.RUIN, label("ruin", site), Names.sentences("nobody lives in " + place + " any more. " + fate.describe(history)
					+ " There may be something left worth finding."));
		}
		return null;
	}

	/** Who lies there, and how dangerous it is. */
	private Rumor dungeon(Site site, Quest treasure) {
		Make make = Dungeon.makeOf(site);
		String place = history.siteName(site.id());
		List<Lore.Burial> dead = make == Make.TOMB ? Lore.burials(history, site.id()) : List.of();
		String who = make == Make.VAULT ? place + " is a vault that somebody sealed long ago." : dead.isEmpty() ? "the dead of " + place + " do not rest, whoever they were."
			: history.figureName(dead.getFirst().figure().id()) + (dead.size() > 1 ? " and others lie in " : " lies in ") + place + ", but not in peace.";
		String what = treasure != null ? " They say " + treasure(treasure).replaceAll(",$", "") + " is down there, too." : make == Make.VAULT ? " Nobody seals a vault for nothing." : " They were not buried with empty hands.";
		return new Rumor(site.id(), Kind.DUNGEON, label(make.word(), site), Names.sentences(who + what + " " + Dungeon.word(Dungeon.dangerOf(history, site)) + ", people say."));
	}

	/** People know who was taken, and that they can still be saved. */
	private Rumor troll(Site site, HistoricalFigure troll) {
		String name = Names.within(troll.name()), taken = Nightfolk.captivesOf(history.world(), troll.id()).stream().map(f -> history.figureName(f.id())).findFirst().orElse("");
		return new Rumor(site.id(), Kind.BEAST, label(Names.race(troll), site), Names.sentences(Names.withArticle(Names.race(troll)) + (name.isEmpty() ? "" : " called " + name) + " lives in " + history.siteName(site.id()) + ". "
			+ (taken.isEmpty() ? "It comes into towns at night, and takes people home with it." : "It took " + taken + " there, who may still be alive.")
			+ " Those it keeps for long become like it."));
	}

	private String guarded(Site site) {
		return history.livingAt(site.id()).stream().filter(Beasts::isGuardian).findFirst()
			.map(f -> " " + history.figureName(f.id()) + " guards the place, and does not age or tire.").orElse("");
	}

	/** The caravan that this gang robbed last, for as long as people talk about it. */
	private String robbed(Site camp) {
		String words = "";
		for (HistoricalEvent event : history.world().events()) {
			if (event.year() >= history.world().currentYear() - CARAVAN_YEARS && event.isType("caravan lost") && event.fields().getInt("camp_site_id") == camp.id()) {
				words = " Not long ago they robbed a caravan from " + history.siteName(event.fields().getInt("origin_site_id")) + ".";
			}
		}
		return words;
	}

	/** Such as "the Lost Sun, a crown". */
	private String treasure(Quest quest) {
		return history.artifact(quest.targetId()).map(a -> {
			String thing = !a.itemSubtype().isBlank() ? a.itemSubtype() : a.itemType();
			return Names.within(a.name()) + (thing.isBlank() ? "" : ", " + Names.withArticle(thing.toLowerCase(Locale.ROOT)) + ",");
		}).orElse("a lost treasure");
	}

	private static String label(String what, Site site) {
		String name = Names.title(site.name());
		return Names.sentences(what) + (name.isEmpty() ? "" : ": " + name);
	}
}
