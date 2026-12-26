package io.github.gwmandrona.dfworlds.archive;

import io.github.gwmandrona.dfworlds.archive.Leaf.Fact;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.faith.Gods;
import io.github.gwmandrona.dfworlds.living.Present;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.*;
import java.util.stream.Stream;

/**
 * What stands above the events on each page of the legends.
 *
 * <p>Some things are for players to find out: a vampire's false name and home, and who holds a captive. Nothing here may hint
 * at them, however much the reader knows.
 */
final class Dossier {
	/** Names in one fact, before it only says how many more there are. */
	private static final int MOST = 6;
	private static final Set<String> NO_JOB = Set.of("", "standard", "creature", "adventurer");

	private record Office(Entity group, HistoricalFigure holder, String title) {
	}

	private final Archive archive;
	/** Every name in it is a link. */
	private final History history;
	private final DfWorld world;
	private final Map<Integer, Office> offices = new HashMap<>();
	private final Map<Integer, List<Ref>> members = new HashMap<>();
	private final Map<Integer, List<Ref>> held = new HashMap<>();
	private final Map<Integer, List<Ref>> kept = new HashMap<>();
	private final Map<Integer, List<Ref>> written = new HashMap<>();
	private final Map<Integer, List<Ref>> worshippers = new HashMap<>();
	private final Map<Integer, List<Ref>> towns = new HashMap<>();
	private final Map<Integer, List<Ref>> copies = new HashMap<>();
	private final Map<Integer, List<Ref>> temples = new HashMap<>();

	Dossier(Archive archive, History history) {
		this.archive = archive;
		this.history = history;
		world = history.world();
		for (Entity group : world.entities()) {
			for (Entity.Assignment each : group.assignments()) {
				HistoricalFigure holder = world.figure(each.figureId());
				if (holder == null || !holder.isAlive() || Curses.isHiding(holder)) continue;
				String title = group.positions().stream().filter(p -> p.id() == each.positionId()).findFirst().map(p -> p.titleFor(holder.sex())).orElse("");
				if (!title.isBlank()) offices.putIfAbsent(holder.id(), new Office(group, holder, title.toLowerCase(Locale.ROOT)));
			}
			group.worshipIds().forEach(god -> file(worshippers, god, Ref.Kind.GROUP, group.id()));
		}
		for (HistoricalFigure figure : world.figures()) {
			if (Curses.isHiding(figure)) continue;
			figure.entityLinks().stream().filter(l -> l.type().equals("member")).forEach(l -> file(members, l.entityId(), Ref.Kind.FIGURE, figure.id()));
		}
		for (Artifact artifact : world.artifacts()) {
			if (artifact.holderId() >= 0) file(held, artifact.holderId(), Ref.Kind.ARTIFACT, artifact.id());
			else if (artifact.siteId() >= 0) file(kept, artifact.siteId(), Ref.Kind.ARTIFACT, artifact.id());
			artifact.writingIds().forEach(work -> file(copies, work, Ref.Kind.ARTIFACT, artifact.id()));
		}
		world.writtenContents().stream().filter(w -> w.authorId() >= 0).forEach(w -> file(written, w.authorId(), Ref.Kind.WRITING, w.id()));
		for (Site site : world.sites()) {
			if (site.ownerId() < 0) continue;
			int faith = Gods.beliefs(site).temple();
			if (faith != -1) file(temples, faith, Ref.Kind.SITE, site.id());
			file(towns, site.ownerId(), Ref.Kind.SITE, site.id());
			int realm = Goods.civilizationOf(history, site);
			if (realm != site.ownerId()) file(towns, realm, Ref.Kind.SITE, site.id());
		}
	}

	private static void file(Map<Integer, List<Ref>> under, int id, Ref.Kind kind, int what) {
		List<Ref> all = under.computeIfAbsent(id, k -> new ArrayList<>());
		Ref ref = new Ref(kind, what);
		if (!all.contains(ref)) all.add(ref);
	}

	// --- One line for the lists --------------------------------------------------------------------------------------

	/** Such as "dwarf, queen, died 134". */
	String kind(HistoricalFigure figure, boolean buried) {
		if (figure.force()) return "force of nature";
		String race = Names.race(figure);
		if (figure.deity()) return figure.spheres().isEmpty() ? "god" : "god of " + String.join(", ", figure.spheres());
		String job = offices.containsKey(figure.id()) ? offices.get(figure.id()).title() : Names.race(figure.associatedType());
		return race + (Beasts.isBeast(figure) || NO_JOB.contains(job) ? "" : ", " + job) + (!figure.isAlive() ? ", died " + figure.deathYear() : buried ? ", dead" : "");
	}

	static String kind(Entity group) {
		String type = switch (group.type().toLowerCase(Locale.ROOT)) {
			case "sitegovernment" -> "town government";
			case "nomadicgroup" -> "nomads";
			case "migratinggroup" -> "wanderers";
			case "outcast" -> "outcasts";
			case "performancetroupe" -> "performers";
			case "militaryunit" -> "soldiers";
			case "merchantcompany" -> "merchants";
			case String other -> other;
		};
		return group.race().isBlank() ? type : type + " of " + Names.people(group.race());
	}

	static String kind(Artifact artifact) {
		String thing = (artifact.itemSubtype().isBlank() ? artifact.itemType() : artifact.itemSubtype()).toLowerCase(Locale.ROOT);
		return (artifact.material().toLowerCase(Locale.ROOT) + " " + thing).trim();
	}

	static String years(EventCollection war) {
		return war.startYear() == war.endYear() ? "" + war.startYear() : war.endYear() < 0 ? "since " + war.startYear() : war.startYear() + " to " + war.endYear();
	}

	String yearsOf(int age) {
		int start = world.eras().get(age).startYear(), next = age + 1 < world.eras().size() ? world.eras().get(age + 1).startYear() : -1;
		return next < 0 ? "since " + Math.max(0, start) : start <= 0 ? "until " + (next - 1) : start + " to " + (next - 1);
	}

	/** Those of the events that happened in this age. */
	List<HistoricalEvent> during(int age, List<HistoricalEvent> events) {
		int start = age == 0 ? Integer.MIN_VALUE : world.eras().get(age).startYear(), next = age + 1 < world.eras().size() ? world.eras().get(age + 1).startYear() : Integer.MAX_VALUE;
		return events.stream().filter(e -> e.year() >= start && e.year() < next).toList();
	}

	// --- A sentence or two -------------------------------------------------------------------------------------------

	String describe(Ref ref, Reader reader) {
		return Ref.capital(switch (ref.kind()) {
			case FIGURE -> describe(world.figure(ref.id()), reader);
			case SITE -> {
				Site site = world.site(ref.id());
				SiteFate fate = SiteFate.of(history, site);
				yield site.type().toLowerCase(Locale.ROOT) + ". " + (SiteFate.isMysterious(site) ? "It was here before history began."
					: fate.culpritId() >= 0 && !reader.knows(new Ref(fate.kind() == SiteFate.Kind.RAVAGED ? Ref.Kind.FIGURE : Ref.Kind.GROUP, fate.culpritId())) ? "It lies in ruins." : fate.describe(history));
			}
			case GROUP -> kind(world.entity(ref.id())) + ".";
			case WAR -> {
				EventCollection war = world.eventCollection(ref.id());
				yield war.type().equals("battle") ? "Battle in the year " + war.startYear() + "." : "War, " + years(war) + (war.endYear() < 0 ? ". It still goes on." : ".");
			}
			case ARTIFACT -> {
				Artifact artifact = world.artifact(ref.id());
				String what = Names.withArticle(kind(artifact)), known = Names.sentences(artifact.description().trim());
				String told = known.isEmpty() || known.endsWith(".") ? known : known + ".";
				// The description often begins with what it is.
				yield told.toLowerCase(Locale.ROOT).startsWith(what.toLowerCase(Locale.ROOT)) ? told : (what + ". " + told).trim();
			}
			case WRITING -> {
				WrittenContent work = world.writtenContent(ref.id());
				yield Names.withArticle(work.type()) + (work.styles().isEmpty() ? "" : ", " + String.join(" and ", work.styles().stream().limit(2).toList())) + ".";
			}
			case AGE -> yearsOf(ref.id()) + ".";
		});
	}

	private String describe(HistoricalFigure figure, Reader reader) {
		if (figure.deity() || figure.force()) return kind(figure, false) + ".";
		String job = Names.race(figure.associatedType());
		String who = Names.race(figure) + (Beasts.isBeast(figure) || NO_JOB.contains(job) ? "" : ", " + job) + ".";
		String born = figure.birthYear() <= 0 ? " Born before history began" : " Born in " + figure.birthYear();
		if (!figure.isAlive()) {
			int age = figure.deathYear() - figure.birthYear();
			return who + born + ", died in " + figure.deathYear() + (figure.birthYear() > 0 ? age == 0 ? ", not a year old." : " at " + age + "." : ".");
		}
		return who + born + (reader.buried(figure.id()) ? ". Dead." : ".");
	}

	// --- Facts -------------------------------------------------------------------------------------------------------

	/** Gathers facts, without names that the reader has never heard. */
	private final class Facts {
		private final Reader reader;
		private final List<Fact> all = new ArrayList<>();

		Facts(Reader reader) { this.reader = reader; }

		void say(String label, String text) {
			if (!text.isEmpty()) all.add(new Fact(label, text));
		}

		void one(String label, Ref.Kind kind, int id) { some(label, id < 0 ? List.of() : List.of(new Ref(kind, id))); }

		/** In this order. */
		void some(String label, List<Ref> refs) {
			List<String> names = refs.stream().distinct().filter(reader::knows).map(archive::mark).filter(n -> !n.isEmpty()).toList();
			if (names.isEmpty()) return;
			// One more takes no more room than the words for it.
			int shown = names.size() <= MOST + 1 ? names.size() : MOST;
			say(label, String.join(", ", names.subList(0, shown)) + (shown == names.size() ? "" : " and " + (names.size() - shown) + " more"));
		}

		/** The best remembered first. */
		void best(String label, List<Ref> refs) { some(label, refs.stream().sorted(Comparator.comparingInt((Ref r) -> -archive.renown(r))).toList()); }
	}

	private static List<Ref> figures(Collection<HistoricalFigure> figures) { return figures.stream().map(f -> new Ref(Ref.Kind.FIGURE, f.id())).toList(); }

	List<Fact> facts(Ref ref, Reader reader) {
		Facts facts = new Facts(reader);
		switch (ref.kind()) {
			case FIGURE -> figure(world.figure(ref.id()), facts);
			case SITE -> site(world.site(ref.id()), facts);
			case GROUP -> group(world.entity(ref.id()), facts);
			case WAR -> war(world.eventCollection(ref.id()), facts);
			case ARTIFACT -> artifact(world.artifact(ref.id()), facts);
			case WRITING -> writing(world.writtenContent(ref.id()), facts);
			case AGE -> { }
		}
		return facts.all;
	}

	private void figure(HistoricalFigure figure, Facts facts) {
		int id = figure.id();
		boolean hiding = Curses.isHiding(figure);
		Office office = offices.get(id);
		if (office != null && !facts.reader.buried(id) && facts.reader.knows(new Ref(Ref.Kind.GROUP, office.group().id()))) {
			facts.say("Office", office.title() + " of " + history.entityName(office.group().id()));
		}
		if (figure.isAlive() && !figure.deity() && !figure.force() && !facts.reader.buried(id)) {
			if (hiding || figure.fields().has(History.CAPTIVE)) facts.say("Home", "nobody knows where they are");
			else facts.one(Beasts.isBeast(figure) ? "Lair" : "Home", Ref.Kind.SITE, history.homeOf(figure).map(Site::id).orElse(-1));
		}
		if (!hiding) {
			facts.some("Belongs to", figure.entityLinks().stream().filter(l -> l.type().equals("member")).map(l -> new Ref(Ref.Kind.GROUP, l.entityId())).toList());
		}
		facts.some("Parents", figures(Kin.parents(world, figure)));
		facts.some("Married to", figures(Kin.spouses(world, figure)));
		facts.some("Children", figures(Kin.children(world, figure)));
		facts.some("Worships", figure.figureLinks().stream().filter(l -> l.type().equals("deity")).map(l -> new Ref(Ref.Kind.FIGURE, l.figureId())).toList());
		if (!hiding && figure.isAlive() && !figure.deity() && !figure.force()) faith("Follows", history.gods().faithOf(figure), facts);
		facts.best("Worshipped by", worshippers.getOrDefault(id, List.of()));
		facts.best("Slew", history.killsBy(id).stream().filter(e -> facts.reader.knowsEvent(e.id())).map(e -> new Ref(Ref.Kind.FIGURE, History.id(e, "hfid", "victim_hf"))).toList());
		facts.best("Has", held.getOrDefault(id, List.of()));
		facts.best("Wrote", written.getOrDefault(id, List.of()));
	}

	/** A cult has no group in this world, so nobody learns of one here. */
	private void faith(String label, int faith, Facts facts) {
		if (faith >= 0 && world.entity(faith) != null) facts.one(label, Ref.Kind.GROUP, faith);
	}

	private void site(Site site, Facts facts) {
		int realm = Goods.civilizationOf(history, site);
		if (site.ownerId() >= 0) facts.some("Held by", Stream.of(site.ownerId(), realm).distinct().map(id -> new Ref(Ref.Kind.GROUP, id)).toList());
		facts.one("Founded by", Ref.Kind.GROUP, site.civId());
		int temple = Gods.beliefs(site).temple();
		faith("Faith", temple, facts);
		if (temple != -1) facts.one("Prays to", Ref.Kind.FIGURE, history.gods().figureOf(temple).map(HistoricalFigure::id).orElse(-1));
		facts.best("Lives here", figures(history.livingAt(site.id()).stream().filter(f -> !facts.reader.buried(f.id())).toList()));
		facts.best("Kept here", kept.getOrDefault(site.id(), List.of()));
		facts.say("Buildings", some(site.structures().stream().filter(s -> s.name() != null && !s.name().isBlank()).map(s -> Names.within(s.name())).distinct().toList()));
		facts.some("Battles", battles(c -> c.siteId() == site.id()));
	}

	private static String some(List<String> names) {
		return String.join(", ", names.subList(0, Math.min(MOST, names.size()))) + (names.size() > MOST ? " and " + (names.size() - MOST) + " more" : "");
	}

	private void group(Entity group, Facts facts) {
		facts.some("Part of", group.links().stream().filter(l -> l.type().equals("PARENT")).map(l -> new Ref(Ref.Kind.GROUP, l.targetId())).toList());
		String crowned = group.fields().get(Present.CROWN);
		if (crowned != null) facts.say("Ruler", crowned);
		List<Office> all = group.assignments().stream().map(a -> offices.get(a.figureId())).filter(o -> o != null && o.group().id() == group.id()).distinct()
			.filter(o -> !facts.reader.buried(o.holder().id()) && facts.reader.knows(new Ref(Ref.Kind.FIGURE, o.holder().id()))).toList();
		facts.say("Offices", some(all.stream().map(o -> o.title() + " " + history.figureName(o.holder().id())).toList()));
		facts.best("Holds", towns.getOrDefault(group.id(), List.of()));
		facts.best("Has the temple in", temples.getOrDefault(group.id(), List.of()));
		facts.some("Worships", group.worshipIds().stream().map(god -> new Ref(Ref.Kind.FIGURE, god)).toList());
		facts.some("Wars", collections(c -> c.type().equals("war") && (c.aggressorId() == group.id() || c.defenderId() == group.id())));
		facts.best("Members", members.getOrDefault(group.id(), List.of()));
	}

	private void war(EventCollection war, Facts facts) {
		facts.one("Attackers", Ref.Kind.GROUP, war.aggressorId());
		facts.one("Defenders", Ref.Kind.GROUP, war.defenderId());
		facts.one("Place", Ref.Kind.SITE, war.siteId());
		facts.one("Part of", Ref.Kind.WAR, war.parentId());
		String outcome = war.fields().get("outcome");
		if (outcome != null) facts.say("Outcome", outcome.replace("attacker won", "the attackers won").replace("defender won", "the defenders won"));
		facts.some("Battles", battles(c -> c.parentId() == war.id()));
		long dead = archive.about(new Ref(Ref.Kind.WAR, war.id())).stream().filter(e -> e.isType("hf died") && facts.reader.knowsEvent(e.id())).count();
		if (dead > 0) facts.say("Remembered dead", "" + dead);
	}

	private List<Ref> battles(java.util.function.Predicate<EventCollection> which) { return collections(c -> c.type().equals("battle") && which.test(c)); }

	private List<Ref> collections(java.util.function.Predicate<EventCollection> which) {
		return world.eventCollections().stream().filter(Archive::isNamed).filter(which).map(c -> new Ref(Ref.Kind.WAR, c.id())).toList();
	}

	private void artifact(Artifact artifact, Facts facts) {
		facts.one("Made by", Ref.Kind.FIGURE, history.makerOf(artifact));
		facts.one("In the hands of", Ref.Kind.FIGURE, artifact.holderId());
		if (artifact.holderId() < 0) facts.one("Kept in", Ref.Kind.SITE, artifact.siteId());
		facts.some("Holds", artifact.writingIds().stream().map(w -> new Ref(Ref.Kind.WRITING, w)).toList());
	}

	private void writing(WrittenContent work, Facts facts) {
		facts.one("Written by", Ref.Kind.FIGURE, work.authorId());
		facts.some("Tells of", work.references().stream().map(r -> switch (r.type().toUpperCase(Locale.ROOT)) {
			case "HISTORICAL_FIGURE" -> new Ref(Ref.Kind.FIGURE, r.id());
			case "SITE" -> new Ref(Ref.Kind.SITE, r.id());
			case "ENTITY" -> new Ref(Ref.Kind.GROUP, r.id());
			case "ARTIFACT" -> new Ref(Ref.Kind.ARTIFACT, r.id());
			case "WRITTEN_CONTENT" -> new Ref(Ref.Kind.WRITING, r.id());
			default -> null;
		}).filter(Objects::nonNull).toList());
		facts.best("Copies", copies.getOrDefault(work.id(), List.of()));
	}
}
