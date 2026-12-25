package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.legend.Feat;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WrittenContent;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Something performed in a tavern: a few true moments from the past of one place, in order.
 *
 * @param opening what the performer does, for after their name, such as "sings of Ashenlantern."
 */
public record Ballad(String opening, List<Verse> verses) {
	private static final int VERSES = 3;
	private static final int REPERTOIRE = 12;
	/** Every so many pieces are about an adventurer. */
	private static final long HERO_SONG = 4;

	/** @param eventId the event it tells of */
	public record Verse(int eventId, String words) {
	}

	/** @param number each number gives another piece, always the same one for the same history */
	public static Ballad of(History history, Site home, long number) {
		Random random = new Random(home.id() * 0x9E3779B97F4A7C15L + number * 0xD1342543DE82EF95L);
		Teller teller = new Teller(history);
		// Every third piece comes from further away, if there is anything to tell of that place.
		Site subject = home;
		if (Math.floorMod(number, 3L) == 2) {
			List<Site> sites = List.copyOf(history.world().sites());
			Site other = sites.get(random.nextInt(sites.size()));
			if (!teller.memories(other, 1).isEmpty()) subject = other;
		}
		List<HistoricalEvent> memories = new ArrayList<>(teller.memories(subject, REPERTOIRE));
		while (memories.size() > VERSES) memories.remove(random.nextInt(memories.size()));
		List<Verse> verses = memories.stream().map(e -> new Verse(e.id(), teller.tell(e).orElseThrow())).toList();
		return new Ballad(opening(history, subject, verses.isEmpty(), random), verses);
	}

	/**
	 * Now and then, a song about an adventurer whose name got around, wherever it is sung. Otherwise the same as {@link #of(History, Site, long)}.
	 *
	 * @param since what happened since the export
	 */
	public static Ballad of(History history, List<HistoricalEvent> since, Site home, long number) {
		if (Math.floorMod(number, HERO_SONG) == HERO_SONG - 1) {
			List<Legend> famous = Legend.namesIn(since).stream().sorted().map(name -> Legend.of(history, since, name)).filter(l -> !l.byname().isEmpty()).toList();
			if (!famous.isEmpty()) return about(history, famous.get((int) Math.floorMod(number / HERO_SONG, (long) famous.size())));
		}
		return of(history, home, number);
	}

	private static Ballad about(History history, Legend hero) {
		Teller teller = new Teller(history);
		List<Verse> verses = hero.feats().stream().filter(f -> teller.tell(f.event()).isPresent()).sorted(Comparator.comparingInt(Feat::worth).reversed()).limit(VERSES)
			.map(Feat::event).sorted(History.ORDER).map(e -> new Verse(e.id(), teller.tell(e).orElseThrow())).toList();
		return new Ballad((hero.greatest().filter(Feat::dark).isPresent() ? "sings a grim song about " : "sings the song of ") + hero.fullName() + ".", verses);
	}

	private static String opening(History history, Site subject, boolean wordless, Random random) {
		if (wordless) return "plays an old tune that has no words.";
		List<WrittenContent> works = history.world().writtenContents().stream().filter(w -> w.title() != null && !w.title().isBlank()).toList();
		String about = Names.within(subject.name()).isEmpty() ? "a place without a name" : Names.within(subject.name());
		if (!works.isEmpty() && random.nextInt(3) == 0) {
			WrittenContent work = works.get(random.nextInt(works.size()));
			String author = history.figure(work.authorId()).map(f -> " by " + history.figureName(f.id())).orElse("");
			return "plays a tune set to " + Names.title(work.title()) + author + ", and sings of " + about + ".";
		}
		return switch (random.nextInt(3)) {
			case 0 -> "sings of " + about + ".";
			case 1 -> "recites the tale of " + about + ".";
			default -> "strikes a chord. This one is about " + about + ".";
		};
	}
}
