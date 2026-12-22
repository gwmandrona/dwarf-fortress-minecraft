package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/** Puts exported events into sentences a player would want to read. */
public final class Teller {
	private static final Map<String, String> CAUSES = Map.ofEntries(
			Map.entry("old age", "died of old age"), Map.entry("struck", "was struck down"),
			Map.entry("struck down", "was struck down"), Map.entry("shot", "was shot"),
			Map.entry("dragonfire", "burned in dragonfire"), Map.entry("burned", "burned to death"),
			Map.entry("drown", "drowned"), Map.entry("drowned", "drowned"), Map.entry("thirst", "died of thirst"),
			Map.entry("hunger", "starved"), Map.entry("bled", "bled to death"), Map.entry("murdered", "was murdered"),
			Map.entry("suffocated", "suffocated"), Map.entry("infection", "died of an infection"));

	private final History history;

	public Teller(History history) { this.history = history; }

	/** Empty for events that are too dull or too poorly recorded to tell. */
	public Optional<String> tell(HistoricalEvent e) {
		String site = history.siteName(History.id(e, History.SITE));
		String sentence = switch (e.type()) {
			case "hf died" -> death(e);
			case "created site" -> entity(e, "civ_id", "site_civ_id") + " founded " + site;
			case "reclaim site" -> entity(e, "civ_id", "site_civ_id") + " reclaimed the ruins of " + site;
			case "destroyed site" -> entity(e, "attacker_civ_id") + " destroyed " + site;
			case "hf destroyed site" -> figure(e, "attacker_hfid") + " laid waste to " + site;
			case "hf attacked site" -> figure(e, "attacker_hfid") + " attacked " + site;
			case "site died", "site abandoned" -> site + " was abandoned";
			case "attacked site" -> entity(e, "attacker_civ_id") + " attacked " + site;
			case "plundered site" -> entity(e, "attacker_civ_id") + " plundered " + site;
			case "site taken over" -> entity(e, "attacker_civ_id") + " seized " + site;
			case "hf abducted" -> figure(e, "snatcher_hfid") + " carried off " + figure(e, "target_hfid") + " from " + site;
			case "artifact created" -> figure(e, "hist_figure_id", "hist_fig_id", "creator_hfid")
					+ " made " + artifact(e) + " in " + site;
			case "artifact lost" -> artifact(e) + " was lost in " + site;
			case "changed creature type" -> figure(e, "changer_hfid", "changer") + " turned "
					+ figure(e, "changee_hfid", "changee") + " into "
					+ Names.withArticle(Names.race(History.text(e, "new_race")));
			case "created structure" -> structure(e, site);
			default -> "";
		};
		if (sentence.isEmpty()) return Optional.empty();
		return Optional.of("In the year " + e.year() + ", " + sentence + ".");
	}

	private String death(HistoricalEvent e) {
		String victim = figure(e, History.VICTIM);
		int slayer = History.id(e, History.SLAYER);
		String cause = CAUSES.getOrDefault(History.text(e, "cause").toLowerCase(Locale.ROOT), "died");
		String place = History.id(e, History.SITE) >= 0 ? " in " + history.siteName(History.id(e, History.SITE)) : "";
		if (slayer < 0) return victim + " " + cause + place;
		String race = history.figure(slayer).map(f -> " the " + Names.race(f.race())).orElse("");
		return history.figureName(slayer) + race + " killed " + victim + place;
	}

	private String structure(HistoricalEvent e, String site) {
		int id = History.id(e, "structure_id", "structure");
		return history.site(History.id(e, History.SITE)).stream().flatMap(s -> s.structures().stream())
				.filter(s -> s.id() == id && s.name() != null && !s.name().isBlank()).findFirst()
				.map(s -> entity(e, "civ_id", "site_civ_id") + " raised " + Names.within(s.name()) + " in " + site)
				.orElse("");
	}

	private String entity(HistoricalEvent e, String... keys) { return history.entityName(History.id(e, keys)); }
	private String figure(HistoricalEvent e, String... keys) { return history.figureName(History.id(e, keys)); }

	private String artifact(HistoricalEvent e) {
		int id = History.id(e, History.ARTIFACT);
		return history.artifact(id)
				.map(a -> Names.within(a.name())).filter(n -> !n.isEmpty()).orElse("a nameless treasure");
	}

	/** The best-remembered moments of a place, in order of time. */
	public List<String> storyOf(Site site, int limit) {
		return memories(site, limit).stream().map(e -> tell(e).orElseThrow()).toList();
	}

	/** The events behind {@link #storyOf}. Every one of them can be told. */
	public List<HistoricalEvent> memories(Site site, int limit) {
		return history.eventsAt(site.id()).stream().filter(e -> tell(e).isPresent())
				.sorted(Comparator.comparingInt(Teller::weight).reversed().thenComparing(Comparator.comparingInt(HistoricalEvent::year).reversed()))
				.limit(limit)
				.sorted(Comparator.comparingInt(HistoricalEvent::year).thenComparingInt(HistoricalEvent::id)).toList();
	}

	private static int weight(HistoricalEvent e) {
		return switch (e.type()) {
			case "hf destroyed site", "destroyed site" -> 10;
			case "created site", "reclaim site", "site died", "site abandoned" -> 8;
			case "artifact created", "artifact lost", "hf attacked site", "changed creature type" -> 7;
			case "site taken over", "attacked site", "hf abducted" -> 6;
			case "hf died" -> History.id(e, History.SLAYER) >= 0 ? 5 : 1;
			default -> 3;
		};
	}
}
