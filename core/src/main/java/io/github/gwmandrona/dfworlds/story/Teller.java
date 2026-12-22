package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/** Puts exported events into sentences a player would want to read. */
public final class Teller {
	private static final Map<String, String> CAUSES = Map.ofEntries(
			Map.entry("old age", "died of old age"), Map.entry("struck", "was struck down"),
			Map.entry("struck down", "was struck down"), Map.entry("shot", "was shot"),
			Map.entry("dragonfire", "burned in dragonfire"), Map.entry("burned in dragon fire", "burned in dragonfire"), Map.entry("burned", "burned to death"),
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
			case "created structure" -> structure(e, site, "raised");
			case "razed structure" -> structure(e, site, "tore down");
			case "hf profaned structure" -> profaned(e, site);
			case "hf wounded" -> between(e, "wounder_hfid", " wounded ", "woundee_hfid", place(e));
			case "hf reunion" -> between(e, "group_1_hfid", " was reunited with ", "group_2_hfid", place(e));
			case "hf revived" -> alone(e, "hfid", " was raised from the dead" + place(e));
			case "hf convicted" -> alone(e, "convicted_hfid", " was convicted of " + orElse(History.text(e, "crime"), "a crime") + place(e));
			case "competition" -> alone(e, "winner_hfid", " won a contest" + place(e));
			case "new site leader" -> alone(e, "new_leader_hfid", " was made ruler of " + site);
			case "insurrection started" -> "the people of " + site + " rose against " + entity(e, "target_civ_id");
			case "hf does interaction" -> curse(e);
			case "written content composed" -> writing(e);
			case "artifact found" -> alone(e, "hist_figure_id", " found " + artifact(e) + place(e));
			case "artifact recovered" -> alone(e, "hist_figure_id", " recovered " + artifact(e) + place(e));
			case "artifact possessed" -> alone(e, "hist_figure_id", " claimed " + artifact(e) + place(e));
			case "artifact stored" -> alone(e, "hist_figure_id", " laid " + artifact(e) + " to rest" + place(e));
			default -> "";
		};
		if (sentence.isEmpty()) return Optional.empty();
		return Optional.of("In the year " + e.year() + ", " + sentence + ".");
	}

	/** Something one person did or went through. Not worth telling if the export does not say who. */
	private String alone(HistoricalEvent e, String who, String what) {
		return history.figure(History.id(e, who)).isEmpty() ? "" : figure(e, who) + what;
	}

	private String between(HistoricalEvent e, String who, String did, String whom, String rest) {
		return history.figure(History.id(e, whom)).isEmpty() ? "" : alone(e, who, did + figure(e, whom) + rest);
	}

	/** Interactions have made-up ids, but the game names those of its night creatures after them. */
	private String curse(HistoricalEvent e) {
		String kind = History.text(e, "interaction").toUpperCase(Locale.ROOT);
		String form = kind.contains("VAMPIRE") ? "vampire" : kind.contains("WEREBEAST") ? "werebeast" : "";
		return form.isEmpty() ? "" : between(e, "doer_hfid", " cursed ", "target_hfid", " to live as a " + form + place(e));
	}

	private String writing(HistoricalEvent e) {
		WrittenContent work = history.world().writtenContent(History.id(e, "wc_id"));
		if (work == null || work.title() == null || work.title().isBlank()) return "";
		return alone(e, "hist_figure_id", " wrote " + Names.title(work.title()) + place(e));
	}

	private String profaned(HistoricalEvent e, String site) {
		return building(e).map(name -> alone(e, "hist_fig_id", " profaned " + name + " in " + site)).orElse("");
	}

	private String place(HistoricalEvent e) {
		int site = History.id(e, History.SITE);
		return site >= 0 ? " in " + history.siteName(site) : "";
	}

	private static String orElse(String text, String other) { return text.isBlank() ? other : text; }

	private String death(HistoricalEvent e) {
		String victim = figure(e, History.VICTIM);
		int slayer = History.id(e, History.SLAYER);
		String cause = CAUSES.getOrDefault(History.text(e, "cause").toLowerCase(Locale.ROOT), "died");
		String place = place(e);
		if (slayer < 0) return victim + " " + cause + place;
		String race = history.figure(slayer).map(f -> "the " + Names.race(f.race()) + " ").orElse("");
		return race + history.figureName(slayer) + " killed " + victim + place;
	}

	private String structure(HistoricalEvent e, String site, String did) {
		return building(e).map(name -> entity(e, "civ_id", "site_civ_id") + " " + did + " " + name + " in " + site).orElse("");
	}

	private Optional<String> building(HistoricalEvent e) {
		int id = History.id(e, "structure_id", "structure");
		return history.site(History.id(e, History.SITE)).stream().flatMap(s -> s.structures().stream())
				.filter(s -> s.id() == id && s.name() != null && !s.name().isBlank()).findFirst()
				.map(s -> Names.within(s.name()));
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
				.sorted(History.ORDER).toList();
	}

	private static int weight(HistoricalEvent e) {
		return switch (e.type()) {
			case "hf destroyed site", "destroyed site" -> 10;
			case "created site", "reclaim site", "site died", "site abandoned" -> 8;
			case "artifact created", "artifact lost", "hf attacked site", "changed creature type", "insurrection started" -> 7;
			case "site taken over", "attacked site", "hf abducted", "hf revived", "hf does interaction" -> 6;
			case "new site leader", "razed structure", "hf profaned structure" -> 5;
			case "hf died" -> History.id(e, History.SLAYER) >= 0 ? 5 : 1;
			case "hf convicted", "hf reunion", "artifact found", "artifact recovered", "artifact possessed" -> 4;
			case "competition", "artifact stored", "hf wounded" -> 2;
			default -> 3;
		};
	}
}
