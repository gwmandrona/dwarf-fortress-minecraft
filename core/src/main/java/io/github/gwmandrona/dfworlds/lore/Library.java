package io.github.gwmandrona.dfworlds.lore;

import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.util.*;
import java.util.stream.Stream;

/** Chooses which books stand where. The same place always gets the same ones for the same history. */
public final class Library {
	/** Books in one library. */
	public static final int SHELVED = 18;
	/** Works from the export in one library, so there is room for what every library has. */
	private static final int WORKS = 13;
	/** Books that the keeper of a library sells copies of. */
	private static final int ON_SALE = 5;
	/** Books left in a ruined library. */
	private static final int LEFT = 3;

	private final History history;
	private final Scribe scribe;

	public Library(History history) {
		this.history = history;
		scribe = new Scribe(history);
	}

	public Scribe scribe() { return scribe; }

	/** Every book in the library of a town. */
	public List<Book> shelves(Site town) {
		List<Book> books = new ArrayList<>(records(town));
		List<WrittenContent> works = works(town, WORKS);
		scribe.study(works);
		works.forEach(work -> books.add(scribe.write(work)));
		return List.copyOf(books.subList(0, Math.min(SHELVED, books.size())));
	}

	/** What the scribes of a town keep, with the story of the town itself first. */
	public List<Book> records(Site town) {
		int civ = Goods.civilizationOf(history, town);
		return Stream.of(scribe.annals(town), scribe.wars(civ), scribe.ruler(civ), scribe.bestiary(town), scribe.ruins(town)).flatMap(Optional::stream).toList();
	}

	/** Works written here come first, then those by people from here, by their own civilization, and by anyone else. */
	private List<WrittenContent> works(Site town, int most) {
		int civ = Goods.civilizationOf(history, town);
		record Ranked(WrittenContent work, int rank, long order) {}
		return history.world().writtenContents().stream().filter(w -> !w.teachesSecret() && w.title() != null && !w.title().isBlank())
			.map(w -> new Ranked(w, rank(w, town, civ), new Random(town.id() * 0x9E3779B97F4A7C15L ^ w.id()).nextLong()))
			.sorted(Comparator.comparingInt(Ranked::rank).thenComparingLong(Ranked::order)).limit(most).map(Ranked::work).toList();
	}

	private int rank(WrittenContent work, Site town, int civ) {
		if (scribe.writtenAt(work) == town.id()) return 0;
		HistoricalFigure author = history.world().figure(work.authorId());
		if (author == null) return 3;
		if (history.homeOf(author).filter(s -> s.id() == town.id()).isPresent()) return 1;
		return author.entityLinks().stream().anyMatch(l -> l.entityId() == civ) ? 2 : 3;
	}

	/** What the keeper of a library sells: the newest records, and a few works. */
	public List<Book> onSale(Site town) {
		List<Book> books = new ArrayList<>(records(town).stream().limit(3).toList());
		works(town, ON_SALE - books.size()).forEach(work -> books.add(scribe.write(work)));
		return books;
	}

	/** What is left among the treasures of a ruin: its last records, and some works if it had a library. */
	public List<Book> remains(Site ruin) {
		if (!SiteFate.of(history, ruin).kind().ruined()) return List.of();
		List<Book> books = new ArrayList<>(scribe.annals(ruin).stream().toList());
		if (ruin.structures().stream().anyMatch(s -> s.type() != null && s.type().toLowerCase(Locale.ROOT).contains("library"))) {
			works(ruin, LEFT).forEach(work -> books.add(scribe.write(work)));
		}
		return books;
	}
}
