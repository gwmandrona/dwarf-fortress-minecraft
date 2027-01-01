package io.github.gwmandrona.dfworlds.legend;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * What the world remembers of one adventurer, read from the events that name them. Nothing of it is saved, so it can
 * never disagree with history.
 *
 * @param feats oldest first
 */
public record Legend(String name, List<Feat> feats) {
	/** On the {@link Events#FIGURE} of a past adventurer, and on every event that is about one: their name. */
	public static final String HERO = "hero";
	/** Credit that a town must owe someone before it puts up a statue of them. */
	public static final int STATUE = 10;
	/** World tiles within which a town knows of something that happened in the wilds. */
	private static final int NEAR = 8;
	private static final List<String> NAMING = List.of(Events.PLAYER, "helper", Events.WITH_ATTACKERS, Events.WITH_DEFENDERS);

	public static Legend of(History history, Collection<HistoricalEvent> events, String name) {
		List<Feat> feats = new ArrayList<>();
		if (!name.isEmpty()) {
			for (HistoricalEvent event : events) feat(history, event, name).ifPresent(feats::add);
		}
		return new Legend(name, List.copyOf(feats));
	}

	/** Everyone that these events name for something they did, in the order they first did it. */
	public static Set<String> namesIn(Collection<HistoricalEvent> events) {
		Set<String> names = new LinkedHashSet<>();
		for (HistoricalEvent event : events) {
			for (String key : NAMING) names.addAll(names(event, key));
		}
		return names;
	}

	/** Battles can name several, as in "Urist and Olon". */
	public static List<String> names(HistoricalEvent event, String key) {
		String text = History.text(event, key);
		return text.isEmpty() ? List.of() : List.of(text.split(" and |, "));
	}

	/** True for a past adventurer who has their own place in history now. */
	public static boolean isHero(HistoricalFigure figure) { return figure.fields().has(HERO); }

	public static Optional<HistoricalFigure> heroNamed(History history, String name) {
		return history.world().figures().stream().filter(f -> name.equals(f.fields().get(HERO))).findFirst();
	}

	private static Optional<Feat> feat(History history, HistoricalEvent e, String name) {
		int site = History.id(e, History.SITE);
		if (names(e, Events.PLAYER).contains(name)) {
			return Optional.ofNullable(switch (e.type()) {
				case "hf died" -> kill(history, e, site);
				case Events.UNMASKED -> good(history, e, Feat.Kind.VAMPIRE, 5, site);
				case Events.EXPOSED -> good(history, e, Feat.Kind.VILLAIN, 5, site);
				case "hf convicted" -> good(history, e, Feat.Kind.VILLAIN, 2, site);
				case Events.FOUNDED -> good(history, e, Feat.Kind.FOUNDING, 6, -1);
				case Events.RECLAIMED -> good(history, e, Feat.Kind.FOUNDING, 6, -1);
				case Events.OPENED -> new Feat(e, Feat.Kind.BREACH, 5, true, townNear(history, site));
				case Events.CLOSED -> good(history, e, Feat.Kind.SEAL, 8, site);
				case Events.LAND_HEALED -> good(history, e, Feat.Kind.CLEANSING, 6, site);
				case "artifact stored" -> good(history, e, Feat.Kind.TREASURE, 4, site);
				case Events.CARAVAN_LOST -> new Feat(e, Feat.Kind.ROBBERY, 3, true, townNear(history, site));
				case Events.CARAVAN_GUARDED -> good(history, e, Feat.Kind.ROAD, History.text(e, "fought").equals("true") ? 3 : 2, site);
				// Whoever freed a road is known for the fight already.
				case Events.RELIEVED -> good(history, e, Feat.Kind.HELP, History.text(e, "how").equals("road") ? 2 : 3, site);
				case Events.CROWNED -> good(history, e, Feat.Kind.THRONE, 9, site);
				case Events.LAND_GRANTED -> good(history, e, Feat.Kind.LAND, 4, site);
				case Events.LAND_LOST, Events.DETHRONED -> History.text(e, Events.CAUSE).equals("revolt") ? new Feat(e, Feat.Kind.TYRANNY, 5, true, townNear(history, site)) : null;
				case Events.PEACE -> good(history, e, Feat.Kind.PEACE, 4, -1);
				case Events.FAITH_FOUNDED -> good(history, e, Feat.Kind.FAITH, 6, site);
				case Events.TURNED -> good(history, e, Feat.Kind.FAITH, 4, site);
				case Events.SPARED -> good(history, e, Feat.Kind.HELP, 2, site);
				case Events.CULT_FOUND -> good(history, e, Feat.Kind.VILLAIN, 6, site);
				case Events.WALLED, Events.GREW -> good(history, e, Feat.Kind.HELP, 2, site);
				case Events.DOOM_OVER -> good(history, e, Feat.Kind.DOOM, 12, site);
				case Events.DOOM_RAZED, Events.DOOM_PACT -> good(history, e, Feat.Kind.DOOM, 4, site);
				case Events.DOOM_READY, Events.DOOM_REPELLED -> good(history, e, Feat.Kind.HELP, 3, site);
				default -> null;
			});
		}
		if (names(e, "helper").contains(name)) {
			return Optional.of(e.isType("artifact created") ? good(history, e, Feat.Kind.HELP, 2, site) : good(history, e, Feat.Kind.DEFENCE, 5, site));
		}
		if (names(e, Events.WITH_DEFENDERS).contains(name)) return Optional.of(good(history, e, Feat.Kind.BATTLE, 5, site));
		if (names(e, Events.WITH_ATTACKERS).contains(name)) {
			// Those who sent the army are proud of them. In a town that was stormed, nobody is.
			return Optional.of(e.isType(Events.BATTLE) ? good(history, e, Feat.Kind.BATTLE, 5, e.fields().getInt(Events.ORIGIN))
				: new Feat(e, Feat.Kind.BATTLE, 4, true, townNear(history, site)));
		}
		return Optional.empty();
	}

	private static Feat kill(History history, HistoricalEvent e, int site) {
		HistoricalFigure victim = history.world().figure(History.id(e, "hfid", "victim_hf"));
		if (victim == null || History.text(e, "cause").equals("drained")) return null;
		if (Beasts.isBeast(victim) || Beasts.isGuardian(victim)) {
			String race = Names.race(victim.race());
			return race.equals("dragon") ? good(history, e, Feat.Kind.DRAGON, 9, site) : race.contains("demon") ? good(history, e, Feat.Kind.DEMON, 9, site)
				: good(history, e, Feat.Kind.BEAST, 7, site);
		}
		if (Curses.isVampire(victim) || Curses.isWerebeast(victim)) return good(history, e, Feat.Kind.VAMPIRE, 5, site);
		boolean outlaw = history.site(site).filter(Outlaws::isCamp).isPresent() || history.site(site).filter(s -> s.type().contains("tower")).isPresent()
			|| !history.killsBy(victim.id()).isEmpty();
		return outlaw ? good(history, e, Feat.Kind.ENEMY, 4, site) : new Feat(e, Feat.Kind.MURDER, 4, true, townNear(history, site));
	}

	private static Feat good(History history, HistoricalEvent e, Feat.Kind kind, int worth, int site) {
		return new Feat(e, kind, worth, false, townNear(history, site));
	}

	/** This place if people live there, else the closest one where they do. */
	private static int townNear(History history, int id) {
		Site site = history.world().site(id);
		if (site == null || isTown(history, site)) return site == null ? -1 : id;
		return history.world().sites().stream().filter(s -> Ambitions.distance(s, site) <= NEAR && isTown(history, s))
			.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, site)).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
	}

	/** Bandits and wizards put up no statues. */
	private static boolean isTown(History history, Site site) {
		return site.ownerId() >= 0 && !Outlaws.isCamp(site) && !site.type().contains("tower") && SiteFate.of(history, site).kind() == SiteFate.Kind.STANDING;
	}

	public int renown() { return sum(false); }

	/** The same for what people hold against them. */
	public int infamy() { return sum(true); }

	private int sum(boolean dark) { return feats.stream().filter(f -> f.dark() == dark).mapToInt(Feat::worth).sum(); }

	/** What each town owes them. What they did against it counts double. */
	public Map<Integer, Integer> credit() {
		Map<Integer, Integer> credit = new TreeMap<>();
		feats.stream().filter(f -> f.townId() >= 0).forEach(f -> credit.merge(f.townId(), f.dark() ? -2 * f.worth() : f.worth(), Integer::sum));
		return credit;
	}

	/** The one that is told first, if there is any. */
	public Optional<Feat> greatest() { return greatest(renown() >= infamy()); }

	private Optional<Feat> greatest(boolean good) {
		// Of two that are worth the same, the later one is fresher in people's minds.
		return feats.stream().filter(f -> f.dark() != good).reduce((a, b) -> b.worth() >= a.worth() ? b : a);
	}

	/** The best thing they did for this town. */
	public Optional<Feat> greatestFor(int town) {
		return feats.stream().filter(f -> !f.dark() && f.townId() == town).reduce((a, b) -> b.worth() >= a.worth() ? b : a);
	}

	/** What people add to their name, such as "the Dragonslayer". Empty while nobody has a reason to. */
	public String byname() {
		if (Math.max(renown(), infamy()) < 5) return "";
		boolean good = renown() >= infamy();
		// What they did most, but one dragon outweighs any number of caravans.
		Map<Feat.Kind, Integer> kinds = feats.stream().filter(f -> f.dark() != good).collect(Collectors.toMap(Feat::kind, f -> f.worth() * f.worth(), Integer::sum, TreeMap::new));
		return kinds.entrySet().stream().max(Map.Entry.<Feat.Kind, Integer>comparingByValue().thenComparing(e -> -e.getKey().ordinal())).map(e -> e.getKey().byname()).orElse("");
	}

	/** "Urist the Dragonslayer", or only the name. */
	public String fullName() { return byname().isEmpty() ? name : name + " " + byname(); }

	/** How far word of them has spread. */
	public String standing() {
		int renown = renown(), infamy = infamy();
		if (infamy > renown) return infamy >= 20 ? "Feared far and wide" : "Whispered about";
		return renown >= 80 ? "A living legend" : renown >= 40 ? "Known in every tavern" : renown >= 15 ? "Known in these lands" : renown > 0 ? "Known to a few" : "Unknown";
	}
}
