package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.List;
import java.util.Optional;

/** Says in a sentence how a town that is lived in fares, and why. */
public final class Fortunes {
	/** Years for which people still call something new. */
	private static final int LATELY = 3;
	private static final List<String> ATTACKS = List.of("attacked site", "plundered site", "site taken over", "hf attacked site");

	private Fortunes() {}

	/** For the moment a player arrives, so it has to fit on the screen. Empty if nothing changed there lately. */
	public static Optional<String> of(History history, Site site) {
		int now = history.world().currentYear();
		List<HistoricalEvent> events = history.eventsAt(site.id()).reversed();
		HistoricalEvent last = events.stream().filter(e -> now - e.year() <= LATELY && (e.isType("site grew") || e.isType("site shrank") || e.isType("site walled"))).findFirst().orElse(null);
		if (last == null) return origin(history, site);
		return Optional.of(switch (last.type()) {
			case "site grew" -> "Its people thrive, and more come to stay.";
			case "site shrank" -> "Many of its people have left.";
			default -> "Its people live behind a new wall.";
		});
	}

	/** Where the people of a new village came from. Empty for places older than the export, or founded by a player. */
	private static Optional<String> origin(History history, Site site) {
		return history.eventsAt(site.id()).stream().filter(e -> e.isType("created site") && e.fields().has("origin_site_id")).findFirst()
			.map(e -> "Settled from " + history.siteName(e.fields().getInt("origin_site_id")) + " in the year " + e.year() + ".");
	}

	/** Why there are more people than before. */
	public static String whyMore(History history, Site site) {
		int now = history.world().currentYear();
		int attack = history.eventsAt(site.id()).stream().filter(e -> ATTACKS.contains(e.type())).mapToInt(HistoricalEvent::year).max().orElse(Integer.MIN_VALUE);
		if (attack != Integer.MIN_VALUE && now - attack >= 2) return "Nobody has attacked it for " + (now - attack) + " years, and people settle where it is safe.";
		return history.eventsAt(site.id()).stream().filter(e -> e.isType("created site") && e.fields().has("origin_site_id")).findFirst()
			.map(e -> "Settlers keep coming from " + history.siteName(e.fields().getInt("origin_site_id")) + ", which had become too crowded.").orElse("Life is good here, and people come to stay.");
	}

	/** Why there are fewer. The latest thing that drove people away, as {@link Teller} tells it. */
	public static String whyFewer(History history, Site site) {
		Teller teller = new Teller(history);
		List<HistoricalEvent> events = history.eventsAt(site.id()).reversed();
		return events.stream().filter(e -> e.isType("site shrank")).findFirst().or(() -> events.stream().filter(e -> ATTACKS.contains(e.type())).findFirst())
			.flatMap(teller::tell).orElse("Too many have died here, or went to live elsewhere.");
	}
}
