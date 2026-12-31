package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.faith.Gods;
import io.github.gwmandrona.dfworlds.guild.Guilds;
import io.github.gwmandrona.dfworlds.lore.Library;
import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/**
 * Finds things in the exported history by place, person and artifact.
 * The two export files spell some event fields differently (slayer_hfid and slayer_hf), so
 * every lookup of an event's participants goes through the helpers here.
 */
public final class History {
	/** Order in time. Ids alone are not always in order within a year. */
	public static final Comparator<HistoricalEvent> ORDER = Comparator.comparingInt(HistoricalEvent::year)
		.thenComparingInt(HistoricalEvent::seconds72).thenComparingInt(HistoricalEvent::id);

	/** On a figure whom a villain keeps hidden: the villain. Whoever has it cannot be found at home. */
	public static final String CAPTIVE = "held_captive_by";

	public static final String[] VICTIM = {"hfid", "victim_hf"};
	static final String[] SLAYER = {"slayer_hfid", "slayer_hf"};
	public static final String[] SITE = {"site_id", "site"};
	static final String[] ARTIFACT = {"artifact_id", "artifact"};

	private final DfWorld world;
	private final boolean ownersKnown;
	private final Map<Integer, List<HistoricalEvent>> bySite = new HashMap<>();
	private final Map<Integer, List<HistoricalEvent>> byArtifact = new HashMap<>();
	private final Map<Integer, List<HistoricalEvent>> kills = new HashMap<>();
	/** Every group that someone ever held an office in. */
	private final Map<Integer, Set<Integer>> offices = new HashMap<>();
	private final Map<Integer, Integer> lastSettledAt = new HashMap<>();
	private final Map<Integer, List<HistoricalFigure>> livingAt = new HashMap<>();
	/** True if names come with a mark that says whose they are. */
	private final boolean linked;
	/** Worked out when first asked for. */
	private Gods gods;
	private Library library;
	private Guilds guilds;

	public History(DfWorld world) {
		this.world = world;
		linked = false;
		ownersKnown = world.sites().stream().anyMatch(s -> s.ownerId() >= 0);
		world.events().stream()
			.sorted(ORDER)
			.forEach(this::index);
		for (HistoricalFigure figure : world.figures()) {
			if (!figure.isAlive() || figure.deity() || figure.force()) continue;
			homeOf(figure).ifPresent(s -> livingAt.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(figure));
		}
	}

	private History(History plain) {
		world = plain.world;
		linked = true;
		ownersKnown = plain.ownersKnown;
		bySite.putAll(plain.bySite);
		byArtifact.putAll(plain.byArtifact);
		kills.putAll(plain.kills);
		offices.putAll(plain.offices);
		lastSettledAt.putAll(plain.lastSettledAt);
		livingAt.putAll(plain.livingAt);
	}

	/** The same history with every name marked, so that whatever is told of it can be turned into links. See {@link Ref#mark}. */
	public History linked() { return new History(this); }

	private void index(HistoricalEvent event) {
		int site = id(event, SITE);
		if (site >= 0) bySite.computeIfAbsent(site, k -> new ArrayList<>()).add(event);
		int artifact = id(event, ARTIFACT);
		if (artifact >= 0) byArtifact.computeIfAbsent(artifact, k -> new ArrayList<>()).add(event);
		if (event.isType("hf died")) {
			int slayer = id(event, SLAYER);
			if (slayer >= 0) kills.computeIfAbsent(slayer, k -> new ArrayList<>()).add(event);
		}
		if (event.isType("add hf entity link") && text(event, "link").equals("position")) {
			offices.computeIfAbsent(id(event, "hfid", "histfig"), k -> new HashSet<>()).add(id(event, "civ_id", "civ"));
		}
		// A visit does not move anyone. Any other state does, and wandering off has no site, which clears the address.
		if (event.isType("change hf state") && !text(event, "state").equals("visiting")) {
			lastSettledAt.put(id(event, "hfid"), site);
		}
	}

	/** The first of these fields that holds an id, or -1. */
	public static int id(HistoricalEvent event, String... keys) { return event.fields().firstIntOf(keys); }

	public static String text(HistoricalEvent event, String key) {
		String value = event.fields().get(key);
		return value == null ? "" : value;
	}

	public DfWorld world() { return world; }

	public synchronized Gods gods() {
		if (gods == null) gods = new Gods(this);
		return gods;
	}

	/** The guilds as they were at the end of this history. Ask the export's, because what happened since is in the living world. */
	public synchronized Guilds guilds() {
		if (guilds == null) guilds = Guilds.of(this);
		return guilds;
	}

	/** Its books. Only for the server's own thread. */
	public Library library() {
		if (library == null) library = new Library(this);
		return library;
	}

	/** False if the export came without DFHack's file, which is the one that says who owns each site. */
	public boolean ownersKnown() { return ownersKnown; }
	public Optional<Site> site(int id) { return Optional.ofNullable(world.site(id)); }
	public Optional<Entity> entity(int id) { return Optional.ofNullable(world.entity(id)); }
	public Optional<HistoricalFigure> figure(int id) { return Optional.ofNullable(world.figure(id)); }
	public Optional<Artifact> artifact(int id) { return Optional.ofNullable(world.artifact(id)); }
	public List<HistoricalEvent> eventsAt(int siteId) { return bySite.getOrDefault(siteId, List.of()); }
	public List<HistoricalEvent> eventsAbout(Artifact artifact) { return byArtifact.getOrDefault(artifact.id(), List.of()); }
	public List<HistoricalEvent> killsBy(int figureId) { return kills.getOrDefault(figureId, List.of()); }

	/** True if the history says that they once held an office of this group. */
	public boolean hasRuled(int figureId, int entityId) { return offices.getOrDefault(figureId, Set.of()).contains(entityId); }

	/** Whoever made it, or -1 if nobody knows. */
	public int makerOf(Artifact artifact) {
		return eventsAbout(artifact).stream().filter(e -> e.isType("artifact created")).findFirst()
			.map(e -> id(e, "hist_figure_id", "hist_fig_id", "creator_hfid")).orElse(-1);
	}

	/** Every living figure whose home is this site, beasts included. */
	public List<HistoricalFigure> livingAt(int siteId) { return livingAt.getOrDefault(siteId, List.of()); }

	/** Where a figure can be found: a home or lair on record, else where they last settled. */
	public Optional<Site> homeOf(HistoricalFigure figure) {
		if (Curses.isHiding(figure) || figure.fields().has(CAPTIVE)) return Optional.empty();
		for (HistoricalFigure.SiteLink link : figure.siteLinks()) {
			if (world.site(link.siteId()) != null) return site(link.siteId());
		}
		return site(lastSettledAt.getOrDefault(figure.id(), -1));
	}

	public String figureName(int id) {
		return figure(id).map(f -> name(Ref.Kind.FIGURE, id, f.name())).filter(n -> !n.isEmpty()).orElse("someone forgotten");
	}

	public String entityName(int id) {
		return entity(id).map(e -> name(Ref.Kind.GROUP, id, e.name())).filter(n -> !n.isEmpty()).orElse("an unknown people");
	}

	public String siteName(int id) {
		return site(id).map(s -> name(Ref.Kind.SITE, id, s.name())).filter(n -> !n.isEmpty()).orElse("a nameless place");
	}

	/** An empty string if it has no name. */
	public String artifactName(Artifact artifact) { return name(Ref.Kind.ARTIFACT, artifact.id(), artifact.name()); }

	/** An empty string if it has none. */
	public String titleOf(WrittenContent work) {
		String title = Names.title(work.title());
		return linked ? new Ref(Ref.Kind.WRITING, work.id()).mark(title) : title;
	}

	private String name(Ref.Kind kind, int id, String raw) {
		String name = Names.within(raw);
		return linked ? new Ref(kind, id).mark(name) : name;
	}
}
