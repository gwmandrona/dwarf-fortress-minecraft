package io.github.gwmandrona.dfworlds.lore;

import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.util.*;

/**
 * Writes the books of a world. The export has their titles, authors and subjects but not their words, so the words are
 * put together from what really happened to whatever each one is about, up to the year it was written.
 */
public final class Scribe {
	/** Events told in one book about one thing. */
	private static final int LONG = 24;
	private static final int SHORT = 8;
	/** A life with fewer events than this is filled up with what happened around it. */
	private static final int FEW = 4;
	/** A book is about no more things than this. */
	private static final int SUBJECTS = 6;
	/** World tiles around a town that its bestiary covers. */
	private static final int REACH = 12;

	private record Composition(int year, int siteId) {}

	private final History history;
	private final Teller teller;
	private final Map<Integer, Composition> composed = new HashMap<>();
	/** Artifacts that someone learned the secrets from. */
	private final Set<Integer> teachers = new HashSet<>();
	/** What named people did and went through, for those someone asked about. */
	private final Map<Integer, List<HistoricalEvent>> lives = new HashMap<>();

	public Scribe(History history) {
		this.history = history;
		teller = new Teller(history);
		for (HistoricalEvent e : history.world().events()) {
			if (e.isType("written content composed")) {
				composed.putIfAbsent(e.fields().firstIntOf("wc_id"), new Composition(e.year(), History.id(e, History.SITE)));
			} else if (e.isType("hf learns secret")) {
				teachers.add(e.fields().firstIntOf("artifact_id", "artifact"));
			}
		}
	}

	/** True for a slab or book that holds the secrets of life and death. Gods only ever hand those out on slabs, but other slabs bind a demon. */
	public boolean teaches(Artifact artifact) {
		return isSlab(artifact) && (artifact.description().isBlank() || artifact.description().toLowerCase(Locale.ROOT).contains("secret")) || teachers.contains(artifact.id())
			|| artifact.writingIds().stream().map(history.world()::writtenContent).anyMatch(w -> w != null && w.teachesSecret());
	}

	/** Where a text was written, or -1. */
	public int writtenAt(WrittenContent work) {
		Composition c = composed.get(work.id());
		return c == null ? -1 : c.siteId();
	}

	/** Looks up many lives at once, which is much faster than one by one. */
	public void study(Collection<WrittenContent> works) {
		Set<Integer> people = new HashSet<>();
		for (WrittenContent work : works) {
			if (Forms.of(work.type()) == Forms.LIFE || work.references().isEmpty()) people.add(work.authorId());
			for (WrittenContent.Reference r : work.references()) if (kind(r).equals("FIGURE")) people.add(r.id());
		}
		research(people);
	}

	private void research(Set<Integer> people) {
		Set<Integer> wanted = new HashSet<>(people);
		wanted.removeAll(lives.keySet());
		wanted.remove(-1);
		if (wanted.isEmpty()) return;
		wanted.forEach(id -> lives.put(id, new ArrayList<>()));
		for (HistoricalEvent e : history.world().events()) {
			Set<Integer> there = new HashSet<>();
			e.fields().forEach((key, value) -> {
				// Every field that names a person has one of these in it, such as slayer_hfid, hist_figure_id and histfig.
				if (!key.contains("hf") && !key.contains("hist")) return;
				int id = Fields.parseInt(value);
				if (wanted.contains(id)) there.add(id);
			});
			there.forEach(id -> lives.get(id).add(e));
		}
	}

	// --- Works in the export ---

	/** The text of a book in the export. */
	public Book write(WrittenContent work) {
		if (work.teachesSecret()) return secrets(Names.title(work.title()), work.authorId());
		Draft draft = new Draft(title(work), name(work.authorId()));
		Composition made = composed.get(work.id());
		draft.workId = work.id();
		HistoricalFigure author = history.world().figure(work.authorId());
		int until = made != null ? made.year() : author != null && !author.isAlive() ? author.deathYear() : history.world().currentYear();
		Forms form = Forms.of(work.type());
		draft.cover(kindOf(work), made == null ? "" : "Written in the year " + made.year() + (made.siteId() < 0 ? "" : " in " + history.siteName(made.siteId())) + ".");

		List<WrittenContent.Reference> subjects = work.references().stream().filter(r -> isKnown(r)).distinct().limit(SUBJECTS).toList();
		if (form == Forms.LIFE && subjects.stream().noneMatch(r -> kind(r).equals("FIGURE")) && author != null) {
			subjects = new ArrayList<>(subjects);
			subjects.addFirst(new WrittenContent.Reference("HISTORICAL_FIGURE", author.id()));
		}
		if (subjects.isEmpty()) {
			// About a school of thought, or a form of dance, or nothing on record. The author still lived somewhere.
			int home = made != null && made.siteId() >= 0 ? made.siteId() : author == null ? -1 : history.homeOf(author).map(Site::id).orElse(-1);
			if (home >= 0) {
				if (form == Forms.STUDY) draft.say("Before I come to my subject, I set down what is known of the place where I write.");
				subjects = List.of(new WrittenContent.Reference("SITE", home));
			} else if (author != null) {
				subjects = List.of(new WrittenContent.Reference("HISTORICAL_FIGURE", author.id()));
			}
		}
		int most = subjects.size() > 1 || form == Forms.VERSE || form == Forms.TALE ? SHORT : LONG;
		for (WrittenContent.Reference subject : subjects) about(draft, form, subject, until, most);
		if (draft.isBare()) draft.say("The ink has run, and the rest cannot be read.");
		else if (form == Forms.VERSE) draft.say("So it was.\nRemember it.");
		else if (form == Forms.TALE) draft.say("That is all I know, and I have added nothing.");
		return draft.done(false);
	}

	private String title(WrittenContent work) {
		String title = Names.title(work.title());
		return title.isEmpty() ? "Untitled" : title;
	}

	/** Such as "a melancholy and serious chronicle". */
	private String kindOf(WrittenContent work) {
		String type = work.type().isBlank() ? "text" : work.type();
		List<String> styles = work.styles().stream().limit(2).toList();
		return Names.sentences(Names.withArticle((String.join(" and ", styles) + " " + type).trim()));
	}

	private boolean isKnown(WrittenContent.Reference r) {
		return switch (kind(r)) {
			case "FIGURE" -> history.figure(r.id()).filter(f -> !name(f.id()).isEmpty()).isPresent();
			case "SITE" -> history.site(r.id()).isPresent();
			case "ENTITY" -> history.entity(r.id()).filter(e -> !e.name().isBlank()).isPresent();
			case "EVENT" -> history.world().event(r.id()) != null && teller.tell(history.world().event(r.id())).isPresent();
			case "ARTIFACT" -> history.artifact(r.id()).isPresent();
			case "REGION" -> history.world().region(r.id()) != null;
			case "WRITING" -> history.world().writtenContent(r.id()) != null;
			default -> false;
		};
	}

	private static String kind(WrittenContent.Reference r) {
		String type = r.type();
		return type.contains("EVENT") ? type.contains("COLLECTION") ? "" : "EVENT"
			: type.contains("FIGURE") ? "FIGURE" : type.equals("SITE") ? "SITE" : type.contains("ENTITY") && !type.contains("LINK") ? "ENTITY"
			: type.equals("ARTIFACT") ? "ARTIFACT" : type.equals("SUBREGION") ? "REGION" : type.contains("WRITTEN") ? "WRITING" : "";
	}

	private void about(Draft draft, Forms form, WrittenContent.Reference r, int until, int most) {
		switch (kind(r)) {
			case "FIGURE" -> life(draft, form, history.figure(r.id()).orElseThrow(), until, most);
			case "SITE" -> {
				Site site = history.site(r.id()).orElseThrow();
				draft.head(form, site.name());
				if (form == Forms.ATLAS || form == Forms.STUDY) draft.say(place(site));
				tell(draft, form, teller.memories(site, Integer.MAX_VALUE), until, most);
			}
			case "ENTITY" -> {
				Entity group = history.entity(r.id()).orElseThrow();
				draft.head(form, group.name());
				group(draft, form, group, until, most);
			}
			case "EVENT" -> tell(draft, form, List.of(history.world().event(r.id())), Integer.MAX_VALUE, 1);
			case "ARTIFACT" -> {
				Artifact artifact = history.artifact(r.id()).orElseThrow();
				draft.head(form, artifact.name());
				if (!artifact.description().isBlank()) draft.say(Names.sentences(artifact.description()) + ".");
				tell(draft, form, history.eventsAbout(artifact), until, most);
			}
			case "REGION" -> {
				Region region = history.world().region(r.id());
				draft.head(form, region.name());
				Set<Coord> tiles = new HashSet<>(region.tiles());
				List<String> there = history.world().sites().stream().filter(s -> tiles.contains(s.coord()) && !s.name().isBlank())
					.limit(SHORT).map(s -> "- " + Names.title(s.name()) + ", " + Names.withArticle(s.type().toLowerCase(Locale.ROOT))).toList();
				draft.say(Names.sentences(Names.within(region.name()) + " is " + Names.withArticle((region.evilness() + " land of " + region.type()).trim().toLowerCase(Locale.ROOT))
					+ "." + (there.isEmpty() ? " Nobody has ever settled there." : " These places lie in it:")));
				if (!there.isEmpty()) draft.say(String.join("\n", there));
			}
			case "WRITING" -> {
				WrittenContent other = history.world().writtenContent(r.id());
				String by = name(other.authorId());
				draft.say("Every reader should know " + title(other) + ", " + Names.withArticle(other.type().isBlank() ? "text" : other.type()) + (by.isEmpty() ? "" : " by " + by) + ".");
			}
			default -> { }
		}
	}

	/** One line on where a place is, for travelers. */
	private String place(Site site) {
		String type = site.type().toLowerCase(Locale.ROOT);
		int civ = Goods.civilizationOf(history, site);
		String of = history.entity(civ).map(e -> " of " + history.entityName(civ)).orElse("");
		Site near = history.world().sites().stream().filter(s -> s.id() != site.id() && !s.name().isBlank())
			.min(Comparator.comparingInt((Site s) -> distance(s, site)).thenComparingInt(Site::id)).orElse(null);
		return Names.sentences(Names.within(site.name()) + " is " + Names.withArticle(type) + of + "."
			+ (near == null || distance(near, site) == 0 ? "" : " It lies " + Compass.toward(site.coord().x() - near.coord().x(), site.coord().y() - near.coord().y()) + " of "
				+ history.siteName(near.id()) + "."));
	}

	private static int distance(Site a, Site b) {
		return Math.max(Math.abs(a.coord().x() - b.coord().x()), Math.abs(a.coord().y() - b.coord().y()));
	}

	private void life(Draft draft, Forms form, HistoricalFigure person, int until, int most) {
		research(Set.of(person.id()));
		String name = history.figureName(person.id());
		draft.head(form, person.name());
		if (form != Forms.VERSE) {
			StringBuilder about = new StringBuilder(name);
			if (person.deity()) {
				about.append(" is a god").append(person.spheres().isEmpty() ? "" : " of " + Company.list(person.spheres()));
			} else {
				about.append(person.isAlive() ? " is " : " was ").append(Names.withArticle(Names.race(person)));
				if (person.birthYear() > 0) about.append(", born in the year ").append(person.birthYear());
				else about.append(", born before the years were counted");
			}
			about.append(".");
			List<String> parents = kin(person, "mother", "father"), partners = kin(person, "spouse"), children = kin(person, "child");
			if (!parents.isEmpty()) about.append(" Child of ").append(Company.list(parents)).append(".");
			if (!partners.isEmpty()) about.append(" Married to ").append(Company.list(partners)).append(".");
			if (!children.isEmpty()) about.append(" Parent of ").append(Company.list(children.stream().limit(6).toList())).append(".");
			if (person.isAlive() && !person.deity()) history.homeOf(person).filter(s -> !s.name().isBlank()).ifPresent(s -> about.append(" Lives in ").append(history.siteName(s.id())).append("."));
			long kills = history.killsBy(person.id()).stream().filter(e -> e.year() <= until).count();
			if (kills > 1) about.append(" ").append(kills).append(" deaths are laid at the feet of ").append(name).append(".");
			draft.say(Names.sentences(about.toString()));
		}
		int before = draft.told.size();
		tell(draft, form, lives.getOrDefault(person.id(), List.of()), until, most);
		Site home = history.homeOf(person).orElse(null);
		if (form != Forms.LIFE || home == null || draft.told.size() - before >= FEW) return;
		// Most people did little that was written down, but they lived through something.
		List<HistoricalEvent> times = teller.memories(home, Integer.MAX_VALUE).stream().filter(e -> e.year() >= person.birthYear() && e.year() <= until).toList();
		if (times.stream().allMatch(e -> draft.told.contains(e.id()) || draft.isOwn(e))) return;
		draft.head(form, "the times in " + history.siteName(home.id()));
		draft.subject = history.siteName(home.id());
		tell(draft, form, times, until, SHORT);
	}

	private List<String> kin(HistoricalFigure person, String... ties) {
		return person.figureLinks().stream().filter(l -> List.of(ties).contains(l.type())).map(l -> name(l.figureId())).filter(n -> !n.isEmpty()).toList();
	}

	/** Its places and its wars. */
	private void group(Draft draft, Forms form, Entity group, int until, int most) {
		if (!group.race().isBlank()) {
			long places = history.world().sites().stream().filter(s -> s.ownerId() >= 0 && Goods.civilizationOf(history, s) == group.id()).count();
			if (form != Forms.VERSE) draft.say(Names.sentences(history.entityName(group.id()) + " are " + Names.people(group.race())
				+ (places == 0 ? "." : ", and hold " + (places == 1 ? "one place" : places + " places") + ".")));
		}
		List<HistoricalEvent> events = new ArrayList<>();
		for (HistoricalEvent e : history.world().events()) {
			if (Teller.weight(e) >= 6 && e.fields().firstIntOf("civ_id", "attacker_civ_id", "aggressor_ent_id", "source") == group.id()
				|| Teller.weight(e) >= 6 && e.fields().firstIntOf("defender_civ_id", "defender_ent_id", "destination") == group.id()) events.add(e);
		}
		tell(draft, form, events, until, most);
	}

	/** The weightiest of these events, in order of time, in the manner of the form. */
	private void tell(Draft draft, Forms form, List<HistoricalEvent> events, int until, int most) {
		events.stream().filter(e -> e.year() <= until && !draft.told.contains(e.id()) && !draft.isOwn(e) && teller.tell(e).isPresent())
			.sorted(Comparator.comparingInt(Teller::weight).reversed().thenComparing(Comparator.comparingInt(HistoricalEvent::year).reversed()))
			.limit(most).sorted(History.ORDER).forEach(e -> draft.event(form, e, teller.tell(e).orElseThrow()));
	}

	// --- Works put together from history, so that every library has some ---

	/** The story of one place up to today. */
	public Optional<Book> annals(Site site) {
		List<HistoricalEvent> events = teller.memories(site, LONG);
		if (events.isEmpty() || site.name().isBlank()) return Optional.empty();
		boolean ruined = SiteFate.of(history, site).kind().ruined();
		Draft draft = new Draft((ruined ? "The Last Days of " : "Annals of ") + Names.within(site.name()), "");
		draft.cover(ruined ? "What was written down before the end, and after it" : "Kept by its scribes", "Up to the year " + history.world().currentYear() + ".");
		draft.say(place(site));
		draft.subject = history.siteName(site.id());
		events.forEach(e -> draft.event(Forms.CHRONICLE, e, teller.tell(e).orElseThrow()));
		return Optional.of(draft.done(false));
	}

	/** Every war a people fought. */
	public Optional<Book> wars(int civId) {
		List<EventCollection> wars = history.world().eventCollections().stream()
			.filter(c -> c.type().equals("war") && (c.aggressorId() == civId || c.defenderId() == civId))
			.sorted(Comparator.comparingInt(EventCollection::startYear).reversed()).limit(SUBJECTS).sorted(Comparator.comparingInt(EventCollection::startYear)).toList();
		if (wars.isEmpty() || history.entity(civId).filter(e -> !e.name().isBlank()).isEmpty()) return Optional.empty();
		Draft draft = new Draft("The Wars of " + Names.within(history.entity(civId).orElseThrow().name()), "");
		draft.cover("A record of every war", "Up to the year " + history.world().currentYear() + ".");
		for (EventCollection war : wars) {
			draft.head(Forms.CHRONICLE, war.name().isBlank() ? "A war without a name" : war.name());
			draft.say(Names.sentences(history.entityName(war.aggressorId()) + " fought " + history.entityName(war.defenderId()) + " from the year " + war.startYear()
				+ (war.endYear() < 0 ? ". It is not over." : " to the year " + war.endYear() + ".")));
			tell(draft, Forms.CHRONICLE, eventsOf(war), Integer.MAX_VALUE, SHORT);
		}
		return Optional.of(draft.done(false));
	}

	/** With those of its battles. */
	private List<HistoricalEvent> eventsOf(EventCollection war) {
		List<HistoricalEvent> events = new ArrayList<>();
		Deque<Integer> open = new ArrayDeque<>(List.of(war.id()));
		Set<Integer> seen = new HashSet<>();
		while (!open.isEmpty()) {
			EventCollection c = history.world().eventCollection(open.pop());
			if (c == null || !seen.add(c.id())) continue;
			c.eventIds().stream().map(history.world()::event).filter(Objects::nonNull).forEach(events::add);
			open.addAll(c.childIds());
		}
		return events;
	}

	/** The beasts that live near a town, and whom they killed. */
	public Optional<Book> bestiary(Site site) {
		Draft draft = new Draft("Beasts near " + Names.within(site.name()), "");
		draft.cover("For those who travel", "As known in the year " + history.world().currentYear() + ".");
		history.world().sites().stream().filter(s -> distance(s, site) <= REACH)
			.sorted(Comparator.comparingInt((Site s) -> distance(s, site)).thenComparingInt(Site::id))
			.flatMap(s -> history.livingAt(s.id()).stream().filter(f -> Beasts.isBeast(f) && !f.name().isBlank()).limit(1).map(f -> Map.entry(s, f)))
			.limit(SUBJECTS + 2).forEach(found -> {
				Site lair = found.getKey();
				HistoricalFigure beast = found.getValue();
				List<HistoricalEvent> kills = history.killsBy(beast.id());
				draft.head(Forms.STUDY, beast.name());
				draft.say(Names.sentences(Names.withArticle(Names.race(beast)) + ". It lives in " + history.siteName(lair.id())
					+ (distance(lair, site) == 0 ? ", close by" : ", to the " + Compass.toward(lair.coord().x() - site.coord().x(), lair.coord().y() - site.coord().y()))
					+ ". " + (kills.isEmpty() ? "Nobody is known to have died by it." : kills.size() == 1 ? "It has killed one person." : "It has killed " + kills.size() + " people.")));
				tell(draft, Forms.CHRONICLE, kills, Integer.MAX_VALUE, 2);
			});
		return draft.isBare() ? Optional.empty() : Optional.of(draft.done(false));
	}

	/** The life of whoever rules a civilization. */
	public Optional<Book> ruler(int civId) {
		Entity civ = history.world().entity(civId);
		if (civ == null) return Optional.empty();
		return civ.assignments().stream().map(a -> history.world().figure(a.figureId())).filter(f -> f != null && f.isAlive() && !f.name().isBlank()).findFirst().map(ruler -> {
			Draft draft = new Draft("The Life of " + Names.within(ruler.name()), "");
			String title = civ.positions().stream().filter(p -> civ.assignments().stream().anyMatch(a -> a.figureId() == ruler.id() && a.positionId() == p.id()))
				.map(p -> p.titleFor(ruler.sex())).filter(t -> !t.isBlank()).findFirst().orElse("ruler");
			draft.cover(Names.sentences(title) + " of " + history.entityName(civId), "Up to the year " + history.world().currentYear() + ".");
			life(draft, Forms.LIFE, ruler, Integer.MAX_VALUE, LONG);
			return draft.done(false);
		});
	}

	/** Every town that was lost, for those who look for ruins. */
	public Optional<Book> ruins(Site from) {
		Draft draft = new Draft("Places That Are No More", "");
		draft.cover("A list of ruins", "As known in " + history.siteName(from.id()) + " in the year " + history.world().currentYear() + ".");
		history.world().sites().stream().filter(s -> !s.name().isBlank() && SiteFate.of(history, s).kind().ruined())
			.sorted(Comparator.comparingInt((Site s) -> distance(s, from)).thenComparingInt(Site::id)).limit(LONG / 2).forEach(s -> {
				draft.head(Forms.STUDY, s.name());
				draft.say(place(s) + " " + SiteFate.of(history, s).describe(history));
			});
		return draft.isBare() ? Optional.empty() : Optional.of(draft.done(false));
	}

	// --- Secrets ---

	/** What a slab or book of necromancy says. The game does not export the words. */
	public Book secrets(String title, int authorId) {
		Draft draft = new Draft(title.isBlank() ? "The Secrets of Life and Death" : title, name(authorId));
		draft.cover("The secrets of life and death", "");
		draft.say("Know that death is a door, and that a door can be opened from either side.");
		draft.say("The fallen do not go far at first. Stand close, hold out a bone, and call.");
		draft.say("Where nobody has fallen, eight bones laid on the ground will do.");
		draft.say("They will follow. They will fight. They do not forget who called them.");
		draft.say("You will not starve, and you will lie awake without harm. The dead will let you pass, unless you strike them.");
		draft.say("The living will not forgive you. Let nobody see.");
		List<HistoricalEvent> learned = history.world().events().stream().filter(e -> e.isType("hf learns secret")).toList();
		if (!learned.isEmpty()) {
			draft.head(Forms.STUDY, "Those who learned before you");
			tell(draft, Forms.CHRONICLE, learned, Integer.MAX_VALUE, SHORT);
		}
		return draft.done(true);
	}

	/**
	 * What lies open in a necromancer's tower: the secrets themselves, or, if a slab or book with them is still in
	 * someone's hands there, notes that say whose.
	 */
	public Optional<Book> notes(Site tower) {
		HistoricalFigure owner = history.livingAt(tower.id()).stream().filter(Scribe::isNecromancer).findFirst().orElse(null);
		if (owner == null) return Optional.empty();
		Artifact held = history.world().artifacts().stream().filter(a -> a.holderId() == owner.id() && teaches(a)).findFirst().orElse(null);
		String title = "Notes of " + Names.within(owner.name());
		if (held == null) return Optional.of(secrets(title, owner.id()));
		Draft draft = new Draft(title, history.figureName(owner.id()));
		draft.cover("A necromancer's notes", "");
		draft.say("The work goes well. I no longer sleep, and I do not miss it.");
		draft.say(Names.sentences("all I know I learned from " + Names.within(held.name()) + ". I never put it down. Whoever wants it will have to take it from me."));
		life(draft, Forms.LIFE, owner, Integer.MAX_VALUE, SHORT);
		return Optional.of(draft.done(false));
	}

	/** The export lists the secrets a figure has learned. */
	public static boolean isNecromancer(HistoricalFigure figure) {
		return figure.fields().all("interaction_knowledge").stream().anyMatch(secret -> secret.startsWith("SECRET"));
	}

	/** The words in a book, scroll or slab that is itself an artifact. Empty for everything else. */
	public Optional<Book> read(Artifact artifact) {
		if (teaches(artifact)) {
			WrittenContent work = artifact.writingIds().stream().map(history.world()::writtenContent).filter(Objects::nonNull).findFirst().orElse(null);
			return Optional.of(secrets(Names.title(artifact.name()), work == null ? -1 : work.authorId()));
		}
		List<Book> texts = artifact.writingIds().stream().map(history.world()::writtenContent).filter(Objects::nonNull).limit(3).map(this::write).toList();
		if (texts.isEmpty()) return isSlab(artifact) ? Optional.of(carved(artifact)) : Optional.empty();
		List<String> pages = texts.stream().flatMap(t -> t.pages().stream()).limit(Pages.MOST).toList();
		Set<Integer> events = new LinkedHashSet<>();
		texts.forEach(t -> events.addAll(t.eventIds()));
		return Optional.of(new Book(texts.getFirst().title(), texts.getFirst().author(), pages, events, false));
	}

	private static boolean isSlab(Artifact artifact) { return artifact.itemType().equalsIgnoreCase("slab"); }

	/** What the export says is carved into a slab. */
	private Book carved(Artifact slab) {
		Draft draft = new Draft(Names.title(slab.name()), "");
		draft.say(Names.sentences(slab.description()).replace(" i ", " I "));
		return draft.done(false);
	}

	/** A book about an artifact, for one whose own words are lost. */
	public Book about(Artifact artifact) {
		Draft draft = new Draft(Names.title(artifact.name()), "");
		draft.cover("The words have faded", "");
		about(draft, Forms.CHRONICLE, new WrittenContent.Reference("ARTIFACT", artifact.id()), Integer.MAX_VALUE, LONG);
		return draft.done(false);
	}

	/** Without a stand-in for people whose name is not on record. */
	private String name(int figureId) {
		return history.figure(figureId).map(f -> Names.within(f.name())).orElse("");
	}

	/** A book that is being written. */
	private static final class Draft {
		private final String title;
		private final String author;
		private final Pages pages = new Pages();
		private final Set<Integer> told = new LinkedHashSet<>();
		private boolean bare = true;
		/** Of the text in the export, or -1. */
		private int workId = -1;
		/** What is told of right now, in the middle of a sentence. */
		private String subject = "";
		private int year = Integer.MIN_VALUE;

		Draft(String title, String author) {
			this.title = title;
			this.author = author;
		}

		void cover(String kind, String when) {
			pages.paragraph(title);
			pages.paragraph(kind + (author.isEmpty() ? "" : " by " + author) + ".");
			if (!when.isEmpty()) pages.paragraph(when);
			pages.turn();
		}

		void say(String text) {
			pages.paragraph(text);
			bare = false;
		}

		/** Nobody needs to read that the book they hold was written. */
		boolean isOwn(HistoricalEvent e) {
			return workId >= 0 && e.isType("written content composed") && e.fields().firstIntOf("wc_id") == workId;
		}

		/** Names what comes next. Stories go without. */
		void head(Forms form, String name) {
			subject = Names.within(name);
			year = Integer.MIN_VALUE;
			if (form == Forms.VERSE) pages.paragraph("I sing of " + Names.within(name) + ".");
			else if (form != Forms.TALE) pages.turn().paragraph("~ " + Names.title(name) + " ~");
		}

		void event(Forms form, HistoricalEvent event, String sentence) {
			told.add(event.id());
			bare = false;
			// The teller always starts with the year.
			String opening = "In the year " + event.year() + ", ";
			String happened = sentence.startsWith(opening) ? sentence.substring(opening.length()) : sentence;
			// In a book about a town, everything happened there.
			String there = " in " + subject + ".";
			if (happened.endsWith(there)) happened = happened.substring(0, happened.length() - there.length()) + ".";
			switch (form) {
				case CHRONICLE, LIFE, ATLAS -> pages.paragraph((event.year() == year ? "" : "Year " + event.year() + "\n") + Names.sentences(happened));
				case VERSE -> pages.paragraph("In the year " + event.year() + "\n" + happened.replaceAll(",? (in|and|from|of|with|because) (?=\\S+ )", "\n$1 "));
				default -> pages.paragraph((event.year() == year ? Names.sentences("that same year, ") : opening) + happened);
			}
			year = event.year();
		}

		boolean isBare() { return bare; }

		Book done(boolean teaches) { return new Book(title, author, pages.done(), Collections.unmodifiableSet(told), teaches); }
	}

	/** Lists of names. */
	private static final class Company {
		static String list(List<String> names) {
			return names.size() < 2 ? String.join("", names) : String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
		}
	}
}
