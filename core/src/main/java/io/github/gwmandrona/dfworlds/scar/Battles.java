package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads the battles of a history: who fought, who died, and what was done to the dead. */
public final class Battles {
	private static final String[] VICTIM = {"hfid", "victim_hf"}, SLAYER = {"slayer_hfid", "slayer_hf"};
	/** What came of an attack is told in the few events after it. */
	private static final int AFTERMATH = 8;

	private Battles() {}

	/** Those of the export, oldest first. */
	public static List<Battle> exported(DfWorld world) {
		List<EventCollection> conquests = world.eventCollections().stream().filter(c -> c.type().equals("site conquered")).toList();
		Map<Integer, List<EventCollection>> duels = new HashMap<>();
		world.eventCollections().stream().filter(c -> c.type().equals("duel")).forEach(c -> duels.computeIfAbsent(c.parentId(), k -> new ArrayList<>()).add(c));
		List<EventCollection> all = world.eventCollections().stream().filter(c -> c.type().equals("battle")).toList();
		List<Battle> battles = new ArrayList<>();
		for (EventCollection battle : all) {
			Coord tile = tileOf(world, battle);
			if (tile == null) continue;
			// The dead are abused once the town is taken, which belongs to the last battle before that.
			List<HistoricalEvent> after = conquests.stream().filter(c -> isFollowedBy(battle, c) && all.stream().noneMatch(b -> b.id() > battle.id() && isFollowedBy(b, c)))
				.flatMap(c -> c.eventIds().stream()).map(world::event).filter(e -> e != null && e.isType("body abused")).toList();
			battles.add(read(world, battle, tile, after, duels.getOrDefault(battle.id(), List.of())));
		}
		battles.sort(Comparator.comparingInt(Battle::year).thenComparingInt(Battle::id));
		return List.copyOf(battles);
	}

	private static boolean isFollowedBy(EventCollection battle, EventCollection conquest) {
		return conquest.id() > battle.id() && conquest.siteId() == battle.siteId() && conquest.siteId() >= 0 && conquest.parentId() == battle.parentId() && conquest.startYear() == battle.startYear();
	}

	private static Coord tileOf(DfWorld world, EventCollection battle) {
		Site site = world.site(battle.siteId());
		if (site != null) return site.coord();
		String[] at = String.valueOf(battle.fields().get("coords")).split(",");
		if (at.length != 2) return null;
		int x = Fields.parseInt(at[0].trim()), y = Fields.parseInt(at[1].trim());
		return x < 0 || y < 0 || x >= world.width() || y >= world.height() ? null : new Coord(x, y);
	}

	private static Battle read(DfWorld world, EventCollection battle, Coord tile, List<HistoricalEvent> abuse, List<EventCollection> duels) {
		Fields fields = battle.fields();
		List<HistoricalEvent> events = new ArrayList<>(battle.eventIds().stream().map(world::event).filter(e -> e != null).toList());
		duels.forEach(d -> d.eventIds().stream().map(world::event).filter(e -> e != null && !events.contains(e)).forEach(events::add));
		HistoricalEvent fight = events.stream().filter(e -> e.isType("attacked site") || e.isType("field battle")).findFirst().orElse(null);
		EventCollection war = world.eventCollections().stream().filter(c -> c.id() == battle.parentId()).findFirst().orElse(null);
		int attacker = fight != null ? History.id(fight, "attacker_civ_id") : war == null ? -1 : war.aggressorId();
		int defender = fight != null ? History.id(fight, "defender_civ_id", "site_civ_id") : war == null ? -1 : war.defenderId();
		Set<Integer> attackers = ids(fields, "attacking_hfid"), defenders = ids(fields, "defending_hfid");
		List<Battle.Fallen> fallen = new ArrayList<>();
		for (HistoricalEvent e : events) {
			int victim = e.isType("hf died") ? History.id(e, VICTIM) : -1, slayer = History.id(e, SLAYER);
			if (world.figure(victim) == null || fallen.stream().anyMatch(f -> f.figure() == victim)) continue;
			// Not every export lists who fought. Then whoever was killed by an attacker was a defender, which most of them are.
			boolean side = attackers.contains(victim) || !defenders.contains(victim) && defenders.contains(slayer);
			fallen.add(new Battle.Fallen(victim, e.id(), side, slayer));
		}
		int ours = (int) fallen.stream().filter(Battle.Fallen::attacker).count();
		List<Battle.Outrage> outrages = new ArrayList<>();
		for (HistoricalEvent e : abuse) {
			List<Integer> bodies = e.fields().all("bodies").stream().map(Fields::parseInt).filter(id -> world.figure(id) != null).distinct().toList();
			Battle.Outrage.Kind kind = switch (History.text(e, "abuse_type")) {
				case "impaled" -> Battle.Outrage.Kind.IMPALED;
				case "hung" -> Battle.Outrage.Kind.HUNG;
				case "piled" -> Battle.Outrage.Kind.PILED;
				default -> Battle.Outrage.Kind.MUTILATED;
			};
			if (!bodies.isEmpty()) outrages.add(new Battle.Outrage(kind, bodies));
		}
		return new Battle(fight != null ? fight.id() : events.isEmpty() ? -1 : events.getFirst().id(), battle.name(), battle.startYear(), battle.siteId(), tile,
			originOf(world, fields), attacker, defender, String.valueOf(fields.get("outcome")).contains("attacker"),
			sum(fields, "attacking_squad_deaths") + ours, sum(fields, "defending_squad_deaths") + fallen.size() - ours, attackers, defenders, List.copyOf(fallen), List.copyOf(outrages),
			duels.stream().map(d -> new Battle.Duel(d.fields().getInt("attacking_hfid"), d.fields().getInt("defending_hfid")))
				.filter(d -> world.figure(d.one()) != null && world.figure(d.other()) != null).toList(), Battle.NOWHERE, Battle.NOWHERE);
	}

	private static Set<Integer> ids(Fields fields, String key) { return Set.copyOf(new HashSet<>(fields.all(key).stream().map(Fields::parseInt).toList())); }

	private static int sum(Fields fields, String key) { return fields.all(key).stream().mapToInt(v -> Math.max(0, Fields.parseInt(v))).sum(); }

	/** The home of the largest part of the army. */
	private static int originOf(DfWorld world, Fields fields) {
		List<String> homes = fields.all("attacking_squad_site"), sizes = fields.all("attacking_squad_number");
		Map<Integer, Integer> from = new HashMap<>();
		for (int i = 0; i < Math.min(homes.size(), sizes.size()); i++) {
			int home = Fields.parseInt(homes.get(i));
			if (world.site(home) != null) from.merge(home, Fields.parseInt(sizes.get(i)), Integer::sum);
		}
		return from.entrySet().stream().max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey())).map(Map.Entry::getKey).orElse(-1);
	}

	/** Those that the mod's own history brought about. They are told by single events, which say less. */
	public static List<Battle> since(DfWorld world, List<HistoricalEvent> since) {
		List<Battle> battles = new ArrayList<>();
		for (int i = 0; i < since.size(); i++) {
			HistoricalEvent e = since.get(i);
			boolean open = e.isType(Events.BATTLE), storm = e.isType(Events.ATTACKED) && e.fields().has("lost");
			Site town = world.site(History.id(e, "site_id"));
			if (!open && !storm || town == null) continue;
			int attacker = History.id(e, "attacker_civ_id"), defender = History.id(e, "defender_civ_id"), general = e.fields().getInt("attacker_general_hfid");
			boolean won = open && History.text(e, "won").equals("true");
			List<Battle.Fallen> fallen = new ArrayList<>();
			for (HistoricalEvent next : since.subList(i + 1, Math.min(since.size(), i + 1 + AFTERMATH))) {
				if (next.isType(Events.BATTLE) || next.isType(Events.ATTACKED) || next.isType(Events.MARCHED) || next.year() != e.year()) break;
				if (!open && History.id(next, "site_id") == town.id() && Arrays.asList(Events.PLUNDERED, Events.SEIZED, "destroyed site").contains(next.type())) won = true;
				int victim = next.isType(Events.DIED) ? History.id(next, VICTIM) : -1, slayer = History.id(next, SLAYER);
				if (world.figure(victim) == null || slayer < 0 || History.id(next, "site_id") != (open ? -1 : town.id())) continue;
				// The defenders of a town are told of first, and attackers only die if the town holds.
				fallen.add(new Battle.Fallen(victim, next.id(), victim == general || !open && !fallen.isEmpty(), slayer));
			}
			int lost = open ? e.fields().getInt("defenders_lost") : e.fields().getInt("lost"), theirs = open ? e.fields().getInt("attackers_lost") : lost / 2;
			boolean seen = e.fields().has("x") && e.fields().has("z");
			battles.add(new Battle(e.id(), (open ? "battle for " : "attack on ") + town.name().toLowerCase(Locale.ROOT), e.year(), open ? -1 : town.id(), town.coord(), e.fields().getInt(Events.ORIGIN), attacker, defender, won,
				Math.max(0, theirs), Math.max(0, lost), Set.of(), Set.of(), List.copyOf(fallen), List.of(), List.of(),
				seen ? Fields.parseInt(e.fields().get("x")) : Battle.NOWHERE, seen ? Fields.parseInt(e.fields().get("z")) : Battle.NOWHERE));
		}
		return battles;
	}
}
