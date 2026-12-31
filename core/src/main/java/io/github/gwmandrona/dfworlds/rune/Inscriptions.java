package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.faith.Domain;
import io.github.gwmandrona.dfworlds.faith.Gods;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/** What people of old times carved into stones, altars, gates and weapons. All of it follows the rules of the world's {@link Script}, so whoever studies it learns how to write. */
public final class Inscriptions {
	/** Words in the story of a place that make its people think of a power. The first that fits wins. */
	private static final Map<String, Sense> THEMES = Map.of("dragon", Sense.FIRE, "burn", Sense.FIRE, "underworld", Sense.SHADOW, "night", Sense.SHADOW, "tomb", Sense.STONE, "fortress", Sense.STONE, "settled", Sense.LIFE);
	private static final int WHOLE = 4, LONG = 3, UNPAID = 5;

	private Inscriptions() {}

	private static <T> T any(List<T> from, Random random) { return from.get(random.nextInt(from.size())); }

	static Sense power(Domain domain, Random random) {
		return switch (domain) {
			case WAR -> any(List.of(Sense.STORM, Sense.FIRE), random);
			case EARTH -> Sense.STONE;
			case NATURE, MERCY -> Sense.LIFE;
			case SEA -> Sense.FROST;
			case FIRE -> Sense.FIRE;
			case DARKNESS -> Sense.SHADOW;
			case SKY -> any(List.of(Sense.STORM, Sense.WIND), random);
			case FORTUNE -> Sense.ROAD;
		};
	}

	/** A sentence that works, with this power and perhaps another one that it can stand. */
	static List<Sense> sentence(Script script, Sense power, List<Sense> moments, boolean longer, boolean paid, Random random) {
		List<Sense> all = new ArrayList<>(List.of(power));
		Sense moment = any(moments, random);
		all.add(random.nextInt(all.size() + 1), moment);
		if (longer) {
			List<Sense> others = new ArrayList<>(Sense.of(Sense.Kind.POWER));
			others.remove(power);
			others.remove(script.foe(power));
			all.add(random.nextInt(all.size() + 1), any(others, random));
		}
		if (paid) all.add(random.nextInt(all.size() + 1), any(Sense.of(Sense.Kind.PRICE), random));
		return all;
	}

	/** @param missing how many of the plain words are gone */
	private static Clue clue(Script script, String title, List<Sense> sentence, int missing, String words, Random random) {
		List<Sense> named = new ArrayList<>(new LinkedHashSet<>(sentence));
		// Their order must not give away which is which.
		Collections.shuffle(named, random);
		return new Clue(title, sentence.stream().map(script::sign).toList(), named.subList(0, Math.max(1, named.size() - missing)), words);
	}

	private static Clue carved(Script script, String title, Sense power, String words, Random random) {
		List<Sense> sentence = sentence(script, power, Sense.of(Sense.Kind.MOMENT), random.nextInt(LONG) == 0, random.nextInt(UNPAID) > 0, random);
		return clue(script, title, sentence, random.nextInt(WHOLE) == 0 ? 0 : 1, words, random);
	}

	/** The stone that stands by a place. */
	public static Clue stone(Script script, History history, Site site, Random random) {
		String place = Names.within(history.siteName(site.id()));
		List<String> story = new Teller(history).storyOf(site, 4);
		String words = story.isEmpty() ? "" : any(story, random);
		String lower = words.toLowerCase(Locale.ROOT);
		Sense theme = THEMES.entrySet().stream().filter(e -> lower.contains(e.getKey())).map(Map.Entry::getValue).sorted().findFirst().orElse(null);
		HistoricalFigure god = history.gods().patron(site).orElse(null);
		Sense power = theme != null ? theme : god != null ? power(Domain.of(god), random) : any(Sense.of(Sense.Kind.POWER), random);
		return carved(script, "The stone by " + place, power, words, random);
	}

	/** One that stands in the wild, far from everything. */
	public static Clue lonely(Script script, Random random) {
		return carved(script, "A stone in the wild", any(Sense.of(Sense.Kind.POWER), random), "Nobody knows who raised it.", random);
	}

	/** What is cut into the altar of a god. It always speaks of the god's own power. */
	public static Clue altar(Script script, HistoricalFigure god, Random random) {
		Sense power = power(Domain.of(god), random);
		List<Sense> sentence = sentence(script, power, Sense.of(Sense.Kind.MOMENT), false, true, random);
		List<Sense> named = random.nextBoolean() ? List.of(power) : List.of(power, sentence.stream().filter(s -> s != power).findFirst().orElseThrow());
		return new Clue("The altar of " + Names.title(god.name()), sentence.stream().map(script::sign).toList(), named, Names.title(god.name()) + ", " + Gods.title(god) + ".");
	}

	/** What keeps a gate shut. Whoever can read it aloud may pass. */
	public static Clue gate(Script script, String place, Random random) {
		List<Sense> sentence = sentence(script, any(List.of(Sense.STONE, Sense.SHADOW, Sense.ROAD), random), Sense.of(Sense.Kind.MOMENT), false, true, random);
		return clue(script, "The gate in " + place, sentence, 2, "", random);
	}

	/** Runes for a weapon, or for armor. Everything in them is of use to whoever carries it. */
	public static List<Integer> forGear(Script script, boolean weapon, boolean longer, Random random) {
		Sense moment = any(weapon ? List.of(Sense.STRIKE, Sense.STRIKE, Sense.SLAYING) : List.of(Sense.WOUND, Sense.WOUND, Sense.PERIL, Sense.LANDING), random);
		boolean out = moment == Sense.STRIKE || moment == Sense.WOUND && random.nextBoolean();
		Sense power = any(out ? List.of(Sense.FIRE, Sense.FROST, Sense.STORM, Sense.STONE, Sense.WIND, Sense.LIFE, Sense.SHADOW) : List.of(Sense.STONE, Sense.LIFE, Sense.FROST, Sense.STORM, Sense.SHADOW), random);
		List<Sense> all = new ArrayList<>(out == script.outwardFirst() ? List.of(power, moment) : List.of(moment, power));
		if (longer) all.add(random.nextBoolean() ? 0 : all.size(), any(Sense.of(Sense.Kind.PRICE), random));
		return all.stream().map(script::sign).toList();
	}
}
