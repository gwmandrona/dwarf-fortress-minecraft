package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.faith.Creed;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.plot.*;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.*;
import java.util.stream.Stream;

/**
 * The world as it is now: the export, changed by every event since. Events are the only way to change it, so a saved
 * game needs only the events, and applying them again always gives the same world. Not safe to share between threads,
 * unlike the {@link DfWorld} it makes.
 */
public final class Present {
	/** A town without its leader. {@code before} held the office last. */
	record Vacancy(int entityId, int assignmentId, int before) {
	}

	/** Someone rules in place of this child, who will inherit from {@code before}. */
	record Claim(int child, int before) {
	}

	private record Office(int entityId, int assignmentId) {
	}

	/** Someone whom a villain or a night troll keeps hidden, where they belong, and how many seasons had passed when they were taken. */
	record Captive(int villain, int home, int since) {
	}

	/** A village that nobody but history founded. */
	record Village(int civ, int season) {
	}

	private static final int SETTLERS = 25;
	/** How many follow the founders to a new village each season, until it is full. */
	private static final int NEWCOMERS = 3;
	/** Chunks from the middle of a new village to its edge. */
	private static final int VILLAGE_REACH = 5;
	/** What a place is called that a player founded. Not "fortress", because the mod builds those inside mountains. */
	public static final String STRONGHOLD = "stronghold";
	/** Chunks from the bell to the edge of such a place. */
	private static final int STRONGHOLD_REACH = 3;

	/** On a people that a player rules: the name of that player. */
	public static final String CROWN = "crown_hero";

	/** Evilness of land that turned evil, and of evil land that was healed. */
	private static final int EVIL = 80, HEALED = 50;

	/** What someone made evil, and from where. */
	private record Blight(int site, Set<Coord> tiles) {
	}

	private final DfWorld export;
	private final Map<Integer, HistoricalFigure> figures = new LinkedHashMap<>();
	private final Map<Integer, Entity> entities = new LinkedHashMap<>();
	private final Map<Integer, Site> sites = new LinkedHashMap<>();
	private final Map<Integer, Artifact> artifacts = new LinkedHashMap<>();
	private final Map<Integer, EventCollection> collections = new LinkedHashMap<>();
	private final List<HistoricalEvent> told = new ArrayList<>();
	private final Map<Integer, Integer> homes = new HashMap<>();
	/** Living people and beasts by home, so a season does not have to look at everyone who ever lived. */
	private final Map<Integer, Set<Integer>> livingAt = new HashMap<>();
	private final Map<Integer, Integer> people = new HashMap<>();
	/** Room for more people than a place of its kind has, by site. */
	private final Map<Integer, Integer> extraRoom = new HashMap<>();
	private final Map<Integer, Trouble> troubles = new HashMap<>();
	private final Set<Integer> walled = new HashSet<>();
	/** What towns lack, and what they have too much of, by site. */
	private final Map<Integer, Shortage> shortages = new TreeMap<>();
	private final Map<Integer, Plenty> plenties = new TreeMap<>();
	private final Map<Integer, Village> villages = new LinkedHashMap<>();
	private final Map<Integer, Integer> civilizations = new HashMap<>();
	/** Places that a player founded or reclaimed. Only those who settled there live there. */
	private final Set<Integer> playersOwn = new HashSet<>();
	/** Those who lost their mind and are still alive. */
	private final Map<Integer, Madness> mad = new LinkedHashMap<>();
	private final Set<Vacancy> vacancies = new LinkedHashSet<>();
	private final Map<Office, Claim> claims = new LinkedHashMap<>();
	/** Open ways to the underworld, by the demon below. */
	private final Map<Integer, Breach> breaches = new LinkedHashMap<>();
	/** Demons who wait below a way that was ever opened. */
	private final Set<Integer> lords = new HashSet<>();
	/** By villain. */
	private final Map<Integer, Plot> plots = new LinkedHashMap<>();
	private final Map<Integer, Captive> captives = new HashMap<>();
	/** The hunting ground of each beast, and the beast that holds each tile. */
	private final Map<Integer, Set<Coord>> hunts = new TreeMap<>();
	private final Map<Coord, Integer> hunters = new HashMap<>();
	/** By whoever feeds the evil. */
	private final Map<Integer, Blight> blights = new TreeMap<>();
	/** Evilness of tiles where it is not as exported any more. */
	private final Map<Coord, Integer> evilness = new HashMap<>();
	/** Everyone who ever began a plot since the export. */
	private final Set<Integer> schemed = new HashSet<>();
	/** Armies on their way, by id. */
	private final Map<Integer, Campaign> campaigns = new TreeMap<>();
	/** Who believes what. */
	private final Beliefs beliefs;
	/** Players who hold land or a throne. */
	private final Crowns crowns = new Crowns(this);
	/** Where the guilds are now, and who leads them. */
	private final Chapters guilds;
	private final Menace menace = new Menace();
	private int seasons;
	private int nextEvent;
	private int nextFigure;
	private int nextArtifact;
	private int nextSite;
	private int nextCollection;
	private int nextEntity;

	public Present(DfWorld export, List<HistoricalEvent> since) {
		this.export = export;
		export.figures().forEach(f -> figures.put(f.id(), f));
		export.entities().forEach(e -> entities.put(e.id(), e));
		export.sites().forEach(s -> sites.put(s.id(), s));
		export.artifacts().forEach(a -> artifacts.put(a.id(), a));
		export.eventCollections().forEach(c -> collections.put(c.id(), c));
		nextEvent = 1 + export.events().stream().mapToInt(HistoricalEvent::id).max().orElse(-1);
		nextFigure = 1 + figures.keySet().stream().mapToInt(i -> i).max().orElse(-1);
		nextArtifact = 1 + artifacts.keySet().stream().mapToInt(i -> i).max().orElse(-1);
		nextSite = 1 + sites.keySet().stream().mapToInt(i -> i).max().orElse(-1);
		nextCollection = 1 + collections.keySet().stream().mapToInt(i -> i).max().orElse(-1);
		nextEntity = 1 + entities.keySet().stream().mapToInt(i -> i).max().orElse(-1);
		History history = new History(export);
		for (HistoricalFigure figure : figures.values()) {
			if (!figure.isAlive() || figure.deity() || figure.force()) continue;
			history.homeOf(figure).ifPresent(home -> settle(figure.id(), home.id()));
		}
		for (Site site : sites.values()) {
			if (SiteFate.of(history, site).kind() == SiteFate.Kind.STANDING) people.put(site.id(), capacity(site) * 3 / 4);
		}
		beliefs = new Beliefs(this, history);
		guilds = new Chapters(this, history.guilds());
		imprison();
		since.forEach(this::apply);
	}

	/** Records something new, and changes the world to match. */
	HistoricalEvent happen(int year, int seconds, String type, Object... fields) {
		HistoricalEvent event = new HistoricalEvent(nextEvent, type, "", year, seconds, fields(fields));
		apply(event);
		return event;
	}

	private void apply(HistoricalEvent event) {
		nextEvent = Math.max(nextEvent, event.id() + 1);
		if (!isHidden(event)) told.add(event);
		Fields f = event.fields();
		int site = f.getInt("site_id");
		crowns.before(event);
		switch (event.type()) {
			case SEASON -> {
				seasons++;
				plenties.values().removeIf(p -> p.until() <= seasons);
				people.replaceAll((id, count) -> count + Math.max(0, Math.min(roomIn(id) - count, (roomIn(id) - count + 30) / 40 + (villages.containsKey(id) ? NEWCOMERS : 0))));
			}
			case FIGURE -> addFigure(event);
			case ARTIFACT -> {
				int id = f.getInt("artifact_id");
				artifacts.put(id, new Artifact(id, f.get("name"), f.get("item_type"), f.get("item_subtype"), f.get("mat"),
					f.has("description") ? f.get("description") : "", site, -1, f));
				nextArtifact = Math.max(nextArtifact, id + 1);
			}
			case DIED -> die(f.getInt("hfid"), f.getInt("slayer_hfid"), event.year(), site);
			case LINKED -> marry(f.getInt("hfid"), f.getInt("hfid_target"));
			case MOVED -> settle(f.getInt("hfid"), site);
			case APPOINTED -> {
				Office office = new Office(f.getInt("civ_id"), f.getInt("assignment_id"));
				if (f.getInt(REGENT_FOR) >= 0) claims.put(office, new Claim(f.getInt(REGENT_FOR), f.getInt(HEIR_OF)));
				else claims.remove(office);
				appoint(office.entityId(), office.assignmentId(), f.getInt("hfid"));
			}
			case GREW_UP -> learn(f.getInt("hfid"), f.get("job"), f.getInt(TEACHER));
			case HANDED_ON -> {
				learn(f.getInt("hfid"), f.get("job"), f.getInt(TEACHER));
				HistoricalFigure old = figures.get(f.getInt(TEACHER));
				if (old != null && old.isAlive()) figures.put(old.id(), old.with(Families.ELDER, old.skills()));
			}
			case FEUD -> figures.computeIfPresent(f.getInt("hfid"), (id, who) -> who.with(new HistoricalFigure.Relationship(Families.FEUD_TIE, f.getInt("target_hfid"))));
			case WAR -> {
				int id = nextCollection++;
				collections.put(id, new EventCollection(id, "war", f.get("name"), event.year(), -1, f.getInt("aggressor_ent_id"),
					f.getInt("defender_ent_id"), -1, -1, List.of(event.id()), List.of(), Fields.EMPTY));
			}
			case PEACE -> {
				collections.replaceAll((id, war) -> isWar(war, f.getInt("source"), f.getInt("destination"))
					? new EventCollection(id, war.type(), war.name(), war.startYear(), event.year(), war.aggressorId(), war.defenderId(),
						war.siteId(), war.parentId(), war.eventIds(), war.childIds(), war.fields()) : war);
				campaigns.values().removeIf(c -> c.isBetween(f.getInt("source"), f.getInt("destination")));
			}
			case ATTACKED, PLUNDERED -> {
				lose(site, f.getInt("lost"));
				trouble(site, event.type(), f.getInt("attacker_civ_id"));
				campaigns.remove(f.getInt(CAMPAIGN));
			}
			case BEAST_ATTACKED -> {
				lose(site, f.getInt("lost"));
				trouble(site, event.type(), f.getInt("attacker_hfid"));
			}
			case SEIZED -> {
				own(site, f.getInt("attacker_civ_id"));
				trouble(site, event.type(), f.getInt("attacker_civ_id"));
			}
			case DOOM -> settle(f.getInt("hfid"), -1);
			case DOOM_RAID -> {
				lose(site, f.getInt("lost"));
				trouble(site, event.type(), f.getInt("hfid"));
			}
			case DOOM_LOST -> lose(site, f.getInt("lost"));
			case GREW -> {
				extraRoom.merge(site, f.getInt("room"), Integer::sum);
				gain(site, f.getInt("came"));
			}
			case SHRANK -> {
				lose(site, f.getInt("gone"));
				gain(f.getInt("refuge_site_id"), f.getInt("gone"));
			}
			case SHORTAGE -> {
				Ware ware = Ware.valueOf(f.get("ware"));
				if (plenties.containsKey(site) && plenties.get(site).ware() == ware) plenties.remove(site);
				shortages.put(site, new Shortage(site, ware, Cause.valueOf(f.get(CAUSE)), f.getInt("culprit"), f.getInt("chief_hfid"), seasons, f.getInt("need"), f.getInt("need")));
			}
			case SUPPLIED -> shortages.computeIfPresent(site, (id, s) -> s.after(f.getInt("amount")));
			case RELIEVED -> shortages.remove(site);
			case PLENTY -> plenties.put(site, new Plenty(site, Ware.valueOf(f.get("ware")), seasons + f.getInt("seasons")));
			case MARKETS_OFF -> {
				shortages.clear();
				plenties.clear();
			}
			case WALLED -> walled.add(site);
			case MARCHED -> campaigns.put(event.id(), new Campaign(event.id(), f.getInt("attacker_civ_id"), f.getInt("defender_civ_id"), f.getInt(ORIGIN), site,
				f.getInt("attacker_general_hfid"), f.getInt("size"), f.getInt("size"), f.getInt("field_size"), f.getInt("defender_general_hfid"), Campaign.USUAL_EDGE));
			case REPORT -> campaigns.computeIfPresent(f.getInt(CAMPAIGN), (id, c) -> c.after(new Campaign.Report(id, f.getInt("size"), f.getInt("field_size"), f.getInt("edge"))));
			case BATTLE -> {
				lose(f.getInt(ORIGIN), f.getInt("attackers_lost"));
				lose(site, f.getInt("defenders_lost"));
				if (f.get("won").equals("true")) campaigns.computeIfPresent(f.getInt(CAMPAIGN), (id, c) -> c.after(new Campaign.Report(id, f.getInt("size"), 0, c.edge())));
				else campaigns.remove(f.getInt(CAMPAIGN));
			}
			case TURNED_BACK -> campaigns.remove(f.getInt(CAMPAIGN));
			case DESTROYED, BEAST_DESTROYED, ABANDONED -> {
				own(site, -1);
				int refuge = f.getInt("refuge_site_id"), fled = people.getOrDefault(site, 0) / 2;
				people.remove(site);
				extraRoom.remove(site);
				troubles.remove(site);
				walled.remove(site);
				shortages.remove(site);
				plenties.remove(site);
				gain(refuge, fled);
				for (int figure : List.copyOf(livingAt(site))) settle(figure, refuge);
			}
			case RECLAIMED -> {
				own(site, f.getInt("civ_id"));
				people.put(site, SETTLERS);
				if (f.has(PLAYER)) playersOwn.add(site);
			}
			case FOUNDED -> {
				found(event);
				people.put(site, SETTLERS);
				if (f.has(PLAYER)) {
					playersOwn.add(site);
				} else {
					villages.put(site, new Village(f.getInt("civ_id"), seasons));
					lose(f.getInt(ORIGIN), SETTLERS);
				}
			}
			case CLAIMED, RECOVERED -> give(f.getInt("artifact_id"), f.getInt("hist_figure_id"), -1);
			case STORED -> give(f.getInt("artifact_id"), -1, site);
			case GIVEN -> give(f.getInt("artifact_id"), -1, -1);
			case UNMASKED, FLED -> unmask(f.getInt(MASK), event.year());
			case OPENED -> {
				breaches.put(f.getInt("hfid"), new Breach(f.getInt("hfid"), site));
				lords.add(f.getInt("hfid"));
			}
			case CLOSED -> breaches.remove(f.getInt("hfid"));
			case PLOT -> {
				int villain = f.getInt("hfid");
				schemed.add(villain);
				plots.put(villain, new Plot(villain, Plan.valueOf(f.get("plan")), f.getInt("target"), f.getInt("reason"), List.of(), 0));
			}
			case AGENT -> plots.computeIfPresent(f.getInt("villain_hfid"), (id, plot) -> plot.with(new Agent(f.getInt("hfid"),
				Agent.Rank.valueOf(f.get("rank")), Agent.Hold.valueOf(f.get("hold")))));
			case AGENT_LOST -> plots.computeIfPresent(f.getInt("villain_hfid"), (id, plot) -> plot.without(f.getInt("hfid")));
			case PLOT_OVER, EXPOSED -> plots.remove(f.getInt("hfid"));
			case ABDUCTED -> hide(f.getInt("target_hfid"), f.has(Crime.VILLAIN) ? f.getInt(Crime.VILLAIN) : f.getInt("snatcher_hfid"));
			case CHANGED -> change(f.getInt("changee_hfid"), f.getInt("changer_hfid"), f.all("new_race"));
			case FREED -> free(f.getInt("hfid"), site);
			case STOLEN -> give(f.getInt("artifact_id"), f.getInt("hist_figure_id"), -1);
			case LAND_CLAIMED -> Wilderness.tilesOf(event).forEach(tile -> {
				hunts.computeIfAbsent(f.getInt("hfid"), k -> new LinkedHashSet<>()).add(tile);
				hunters.put(tile, f.getInt("hfid"));
			});
			case LAND_BLIGHTED -> Wilderness.tilesOf(event).forEach(tile -> {
				blights.computeIfAbsent(f.getInt("hfid"), k -> new Blight(site, new LinkedHashSet<>())).tiles().add(tile);
				turn(tile, EVIL);
			});
			case LAND_HEALED -> Wilderness.tilesOf(event).forEach(tile -> {
				blights.values().forEach(b -> b.tiles().remove(tile));
				blights.values().removeIf(b -> b.tiles().isEmpty());
				turn(tile, HEALED);
			});
			// Faiths are counted even while they are secret.
			case CULT -> nextEntity = Math.max(nextEntity, f.getInt(CREED) + 1);
			case RULER_TURNED -> convert(f.getInt("hfid"), f.getInt(CREED));
			case WENT_MAD -> mad.put(f.getInt("hfid"), Madness.valueOf(f.get("madness")));
			default -> { }
		}
		crowns.apply(event);
		beliefs.apply(event);
		guilds.apply(event);
		menace.apply(event, seasons);
		if (Crime.of(event).isPresent()) plots.computeIfPresent(f.getInt(Crime.VILLAIN), (id, plot) -> plot.afterCrime());
	}

	/** Makes a tile evil or not. It is as exported again if that is what it was. */
	private void turn(Coord tile, int to) {
		boolean wasEvil = export.tile(tile.x(), tile.y()).isEvil();
		if (wasEvil == (to == EVIL)) evilness.remove(tile);
		else evilness.put(tile, to);
	}

	/** Nobody can find them, although they are alive and will come home one day. */
	private void hide(int id, int villain) {
		HistoricalFigure figure = figures.get(id);
		if (figure == null || !figure.isAlive()) return;
		captives.put(id, new Captive(villain, homes.getOrDefault(id, -1), seasons));
		settle(id, -1);
		figures.put(id, withFields(figures.get(id), figure.fields().with(History.CAPTIVE, String.valueOf(villain))));
	}

	/** Dwarf Fortress writes down who is held in a lair at the end of the export. Only trolls matter, because everyone else holds people in the open. */
	private void imprison() {
		for (HistoricalFigure figure : List.copyOf(figures.values())) {
			if (!figure.isAlive()) continue;
			figure.figureLinks().stream().filter(l -> l.type().equals("imprisoner")).map(l -> figures.get(l.figureId()))
				.filter(f -> f != null && f.isAlive() && Nightfolk.isTroll(export, f) && homes.containsKey(f.id())).findFirst().ifPresent(troll -> hide(figure.id(), troll.id()));
		}
	}

	/** They forget who they were, and live with whoever made them so. */
	private void change(int id, int maker, List<String> race) {
		HistoricalFigure figure = figures.get(id);
		if (figure == null || !figure.isAlive() || race.isEmpty()) return;
		captives.remove(id);
		for (HistoricalFigure.EntityLink link : figure.entityLinks()) vacate(link.entityId(), id);
		Fields fields = figure.fields().without(History.CAPTIVE).without("race").with("race", race.getFirst()).with("race", race.getLast());
		figures.put(id, new HistoricalFigure(id, figure.name(), race.getFirst(), figure.caste(), figure.sex(), figure.birthYear(), figure.deathYear(), "standard", false, false, figure.spheres(),
			List.of(), figure.siteLinks(), figure.figureLinks(), figure.skills(), List.of(), figure.heldArtifactIds(), fields));
		marry(maker, id);
		settle(id, homes.getOrDefault(maker, -1));
	}

	private void free(int id, int site) {
		HistoricalFigure figure = figures.get(id);
		if (captives.remove(id) == null || figure == null) return;
		figures.put(id, withFields(figure, figure.fields().without(History.CAPTIVE)));
		settle(id, site);
	}

	private void found(HistoricalEvent event) {
		Fields f = event.fields();
		int id = f.getInt("site_id"), civ = f.getInt("civ_id");
		nextSite = Math.max(nextSite, id + 1);
		WorldScale scale = scale();
		boolean own = f.has(PLAYER);
		int reach = own ? STRONGHOLD_REACH : VILLAGE_REACH;
		int x = Math.floorDiv(f.getInt("x") - scale.blockX(0), 16), y = Math.floorDiv(f.getInt("z") - scale.blockZ(0), 16);
		sites.put(id, new Site(id, own ? STRONGHOLD : f.get("kind"), f.get("name"), scale.tileAt(f.getInt("x"), f.getInt("z")), new Site.Bounds(x - reach,
			y - reach, x + reach, y + reach), civ, civ, List.of(), f));
	}

	private void addFigure(HistoricalEvent event) {
		Fields f = event.fields();
		int id = f.getInt("hfid");
		nextFigure = Math.max(nextFigure, id + 1);
		int sex = f.getInt("sex");
		List<HistoricalFigure.FigureLink> family = new ArrayList<>();
		for (String key : List.of("parent_hfid", OTHER_PARENT)) {
			HistoricalFigure parent = figures.get(f.getInt(key));
			if (parent == null) continue;
			family.add(new HistoricalFigure.FigureLink(parent.sex() == HistoricalFigure.FEMALE ? "mother" : "father", parent.id(), 100));
			link(parent, "child", id);
		}
		List<HistoricalFigure.Relationship> feelings = new ArrayList<>();
		if (f.getInt("rival_hfid") >= 0) feelings.add(new HistoricalFigure.Relationship("jealous_relationship_grudge", f.getInt("rival_hfid")));
		ids(f, FRIENDS).forEach(other -> feelings.add(new HistoricalFigure.Relationship("friend", other)));
		ids(f, FOES).forEach(other -> feelings.add(new HistoricalFigure.Relationship("grudge", other)));
		int civ = f.getInt("civ_id");
		figures.put(id, new HistoricalFigure(id, f.get("name"), f.get("race"), sex == HistoricalFigure.FEMALE ? "FEMALE" : sex == HistoricalFigure.MALE ? "MALE" : "DEFAULT",
			sex, f.getInt("birth_year"), -1, f.get("job"), false, false, List.of(),
			civ < 0 ? List.of() : List.of(new HistoricalFigure.EntityLink("member", civ, 100)), List.of(), family, List.of(),
			List.copyOf(feelings), List.of(), secrets(f)));
		settle(id, f.getInt("site_id"));
		if (f.has(Legend.HERO)) {
			claimKills(f.get(Legend.HERO), id);
			// Whoever founded a faith leads it for the rest of their life.
			beliefs.creeds().stream().filter(c -> c.hero().equals(f.get(Legend.HERO)) && entities.containsKey(c.id())).forEach(c -> appoint(c.id(), 0, id));
		}
	}

	private static List<Integer> ids(Fields f, String key) {
		String text = f.has(key) ? f.get(key) : "";
		return text.isEmpty() ? List.of() : Arrays.stream(text.split(",")).map(Integer::valueOf).toList();
	}

	/** While someone is played, history knows only their name. Now it has a person to hold to account for those they slew. */
	private void claimKills(String hero, int id) {
		told.replaceAll(e -> e.type().equals(DIED) && hero.equals(e.fields().get(PLAYER)) && e.fields().getInt("slayer_hfid") < 0 && !"drained".equals(e.fields().get("cause"))
			? new HistoricalEvent(e.id(), e.type(), e.plusType(), e.year(), e.seconds72(), e.fields().without("slayer_hfid").with("slayer_hfid", String.valueOf(id))) : e);
	}

	/** What only the game knows about a newcomer. */
	private static Fields secrets(Fields of) {
		List<String> keys = Stream.of(Curses.MASK_OF, Curses.INTERACTION, Curses.HIDDEN, Legend.HERO).filter(of::has).toList();
		Fields known = keys.isEmpty() ? Fields.EMPTY : new Fields(keys, keys.stream().map(of::get).toList());
		return of.has(RACE_NAME) ? known.with("race", of.get("race")).with("race", of.get(RACE_NAME)) : known;
	}

	/** Nobody by that name lives there any more. */
	private void unmask(int mask, int year) {
		HistoricalFigure figure = figures.get(mask);
		if (figure == null || !figure.isAlive()) return;
		settle(mask, -1);
		replace(figure, year, figure.siteLinks(), figure.entityLinks(), figure.figureLinks(), figure.heldArtifactIds());
	}

	private void marry(int a, int b) {
		HistoricalFigure first = figures.get(a), second = figures.get(b);
		if (first == null || second == null) return;
		link(first, "spouse", b);
		link(second, "spouse", a);
	}

	/** Someone takes up a trade, and knows it as well as whoever taught them. */
	private void learn(int id, String job, int teacher) {
		HistoricalFigure figure = figures.get(id), master = figures.get(teacher);
		if (figure == null) return;
		List<HistoricalFigure.Skill> skills = new ArrayList<>(figure.skills());
		if (master != null) {
			for (HistoricalFigure.Skill skill : master.skills()) {
				if (!Families.isCraft(skill)) continue;
				int own = skills.stream().filter(s -> s.name().equals(skill.name())).mapToInt(HistoricalFigure.Skill::totalXp).max().orElse(0);
				if (own >= skill.totalXp()) continue;
				skills.removeIf(s -> s.name().equals(skill.name()));
				skills.add(skill);
			}
		}
		figures.put(id, figure.with(job, List.copyOf(skills)));
	}

	private void link(HistoricalFigure figure, String type, int other) {
		List<HistoricalFigure.FigureLink> links = new ArrayList<>(figure.figureLinks());
		links.add(new HistoricalFigure.FigureLink(type, other, 100));
		replace(figure, figure.deathYear(), figure.siteLinks(), figure.entityLinks(), links, figure.heldArtifactIds());
	}

	private void die(int id, int slayer, int year, int site) {
		HistoricalFigure figure = figures.get(id);
		if (figure == null || !figure.isAlive()) return;
		int home = homes.getOrDefault(id, -1);
		abandonLand(id);
		mad.remove(id);
		captives.remove(id);
		plots.remove(id);
		plots.replaceAll((villain, plot) -> plot.involves(id) ? plot.without(id) : plot);
		settle(id, -1);
		figure = figures.get(id);
		replace(figure, year, figure.siteLinks(), figure.entityLinks(), figure.figureLinks(), figure.heldArtifactIds());
		HistoricalFigure killer = figures.get(slayer);
		for (int artifact : List.copyOf(figure.heldArtifactIds())) {
			give(artifact, killer != null && killer.isAlive() ? slayer : -1, site >= 0 ? site : home);
		}
		for (HistoricalFigure.EntityLink link : figure.entityLinks()) vacate(link.entityId(), id);
	}

	private void abandonLand(int beast) {
		Set<Coord> land = hunts.remove(beast);
		if (land != null) land.forEach(hunters::remove);
	}

	private void vacate(int entityId, int figureId) {
		Entity entity = entities.get(entityId);
		if (entity == null || entity.assignments().stream().noneMatch(a -> a.figureId() == figureId)) return;
		for (Entity.Assignment office : entity.assignments()) {
			if (office.figureId() == figureId) vacancies.add(new Vacancy(entityId, office.id(), figureId));
		}
		hold(entity, a -> a.figureId() == figureId, -1);
	}

	private void appoint(int entityId, int assignmentId, int figureId) {
		Entity entity = entities.get(entityId);
		HistoricalFigure figure = figures.get(figureId);
		if (entity == null || figure == null) return;
		hold(entity, a -> a.id() == assignmentId, figureId);
		vacancies.removeIf(v -> v.entityId() == entityId && v.assignmentId() == assignmentId);
		if (figure.entityLinks().stream().noneMatch(l -> l.entityId() == entityId)) {
			List<HistoricalFigure.EntityLink> links = new ArrayList<>(figure.entityLinks());
			links.add(new HistoricalFigure.EntityLink("member", entityId, 100));
			replace(figure, figure.deathYear(), figure.siteLinks(), links, figure.figureLinks(), figure.heldArtifactIds());
		}
	}

	private void hold(Entity e, java.util.function.Predicate<Entity.Assignment> which, int figureId) {
		List<Entity.Assignment> offices = e.assignments().stream()
			.map(a -> which.test(a) ? new Entity.Assignment(a.id(), a.positionId(), figureId, a.squadId()) : a).toList();
		entities.put(e.id(), new Entity(e.id(), e.name(), e.race(), e.type(), e.links(), e.positions(), offices, e.childIds(), e.memberIds(),
			e.worshipIds(), e.fields()));
	}

	/** A player takes the highest office of a people. Gives whoever held it, or held it last, or -1. */
	int crown(int civ, String hero) {
		Entity realm = entities.get(civ);
		Office throne = new Office(civ, realm.assignments().getFirst().id());
		int before = realm.assignments().getFirst().figureId();
		for (Vacancy v : vacancies) {
			if (before < 0 && v.entityId() == civ && v.assignmentId() == throne.assignmentId()) before = v.before();
		}
		vacancies.removeIf(v -> v.entityId() == civ && v.assignmentId() == throne.assignmentId());
		claims.remove(throne);
		hold(realm, a -> a.id() == throne.assignmentId(), -1);
		entities.computeIfPresent(civ, (id, e) -> withFields(e, e.fields().without(CROWN).with(CROWN, hero)));
		return before;
	}

	/** The office is free again, for the kin of whoever held it before. */
	void uncrown(int civ, int before) {
		entities.computeIfPresent(civ, (id, e) -> withFields(e, e.fields().without(CROWN)));
		if (figures.containsKey(before)) vacancies.add(new Vacancy(civ, entities.get(civ).assignments().getFirst().id(), before));
	}

	private static Entity withFields(Entity e, Fields fields) {
		return new Entity(e.id(), e.name(), e.race(), e.type(), e.links(), e.positions(), e.assignments(), e.childIds(), e.memberIds(), e.worshipIds(), fields);
	}

	/** Gives an artifact to a person or a place, and takes it from whoever had it. */
	private void give(int artifactId, int holder, int site) {
		Artifact a = artifacts.get(artifactId);
		if (a == null) return;
		carry(a.holderId(), artifactId, false);
		carry(holder, artifactId, true);
		artifacts.put(a.id(), new Artifact(a.id(), a.name(), a.itemType(), a.itemSubtype(), a.material(), a.description(),
			holder >= 0 ? -1 : site, holder, a.writingIds(), a.fields()));
	}

	private void carry(int figureId, int artifactId, boolean has) {
		HistoricalFigure figure = figures.get(figureId);
		if (figure == null) return;
		List<Integer> held = new ArrayList<>(figure.heldArtifactIds());
		held.remove((Integer) artifactId);
		if (has) held.add(artifactId);
		replace(figure, figure.deathYear(), figure.siteLinks(), figure.entityLinks(), figure.figureLinks(), held);
	}

	/** Moves a figure to a new home, or to none. */
	private void settle(int figureId, int siteId) {
		HistoricalFigure figure = figures.get(figureId);
		if (figure == null) return;
		if (hunts.containsKey(figureId) && homeOf(figureId) != siteId) abandonLand(figureId);
		Integer before = siteId >= 0 ? homes.put(figureId, siteId) : homes.remove(figureId);
		if (before != null && livingAt.containsKey(before)) livingAt.get(before).remove(figureId);
		if (siteId >= 0) livingAt.computeIfAbsent(siteId, k -> new LinkedHashSet<>()).add(figureId);
		// The first link is the home, so the export's own links only matter until someone moves.
		if (siteId >= 0 && (figure.siteLinks().isEmpty() || figure.siteLinks().getFirst().siteId() != siteId)) {
			replace(figure, figure.deathYear(), List.of(new HistoricalFigure.SiteLink("home site building", siteId, -1, -1)),
				figure.entityLinks(), figure.figureLinks(), figure.heldArtifactIds());
		}
	}

	private void replace(HistoricalFigure f, int death, List<HistoricalFigure.SiteLink> siteLinks, List<HistoricalFigure.EntityLink> entityLinks,
			List<HistoricalFigure.FigureLink> figureLinks, List<Integer> held) {
		figures.put(f.id(), new HistoricalFigure(f.id(), f.name(), f.race(), f.caste(), f.sex(), f.birthYear(), death, f.associatedType(),
			f.deity(), f.force(), f.spheres(), List.copyOf(entityLinks), List.copyOf(siteLinks), List.copyOf(figureLinks), f.skills(),
			f.relationships(), List.copyOf(held), f.fields()));
	}

	/** A faith gets a name, someone to lead it, and a place among the groups of the world. */
	void addFaith(Creed creed, String name, String race) {
		nextEntity = Math.max(nextEntity, creed.id() + 1);
		List<Entity.Link> links = creed.civ() < 0 ? List.of() : List.of(new Entity.Link("PARENT", creed.civ(), 100));
		entities.put(creed.id(), new Entity(creed.id(), name, race, "religion", links, List.of(new Entity.Position(0, "high priest", "high priest", "high priestess")),
			List.of(new Entity.Assignment(0, 0, creed.founder(), -1)), List.of(), List.of(), List.of(creed.god()), fields(Creed.TENET, creed.tenet().name())));
		HistoricalFigure founder = figures.get(creed.founder());
		if (founder == null) return;
		List<HistoricalFigure.EntityLink> groups = new ArrayList<>(founder.entityLinks());
		groups.add(new HistoricalFigure.EntityLink("member", creed.id(), 100));
		replace(founder, founder.deathYear(), founder.siteLinks(), groups, founder.figureLinks(), founder.heldArtifactIds());
		convert(founder.id(), creed.id());
	}

	/** An id for a faith. A cult has one long before anybody hears of it. */
	int nextEntity() { return nextEntity; }

	private void convert(int figure, int creed) {
		figures.computeIfPresent(figure, (id, who) -> who.with(who.fields().without(Creed.TAKEN).with(Creed.TAKEN, String.valueOf(creed))));
	}

	/** Nobody can hold on to a faith that is gone. They believe what others in their town do. */
	void renounce(int creed) {
		String gone = String.valueOf(creed);
		figures.replaceAll((id, who) -> gone.equals(who.fields().get(Creed.TAKEN)) ? who.with(who.fields().without(Creed.TAKEN)) : who);
	}

	private Site withBeliefs(Site s) {
		String now = beliefs.written(s.id());
		return now == null ? s : new Site(s.id(), s.type(), s.name(), s.coord(), s.bounds(), s.civId(), s.ownerId(), s.structures(), s.fields().without(Creed.BELIEFS).with(Creed.BELIEFS, now));
	}

	private static HistoricalFigure withFields(HistoricalFigure f, Fields fields) {
		return new HistoricalFigure(f.id(), f.name(), f.race(), f.caste(), f.sex(), f.birthYear(), f.deathYear(), f.associatedType(), f.deity(), f.force(),
			f.spheres(), f.entityLinks(), f.siteLinks(), f.figureLinks(), f.skills(), f.relationships(), f.heldArtifactIds(), fields);
	}

	private void own(int siteId, int owner) {
		Site s = sites.get(siteId);
		if (s != null) sites.put(siteId, new Site(s.id(), s.type(), s.name(), s.coord(), s.bounds(), s.civId(), owner, s.structures(), s.fields()));
	}

	private void lose(int siteId, int lost) {
		if (lost > 0) people.computeIfPresent(siteId, (id, count) -> Math.max(1, count - lost));
	}

	/** Newcomers find a bed even where it is full, but not in a player's own place and not in a ruin. */
	private void gain(int siteId, int count) {
		if (count > 0 && !playersOwn.contains(siteId)) people.computeIfPresent(siteId, (id, now) -> Math.max(now, Math.min(now + count, roomIn(id) * 5 / 4)));
	}

	private void trouble(int siteId, String cause, int culprit) { troubles.put(siteId, new Trouble(seasons, cause, culprit)); }

	/** Roughly how many people such a place can feed. The export does not say how many live there. */
	public static int capacity(Site site) {
		return switch (site.type().toLowerCase(Locale.ROOT)) {
			case "town", "city", "dark fortress" -> 400;
			case "fortress", "mountain halls", "forest retreat", STRONGHOLD -> 200;
			case "hamlet", "hillocks", "dark pits" -> 80;
			default -> 40;
		};
	}

	/** The world as it is now, ready to share. */
	public DfWorld toWorld() {
		DfWorld.Builder w = new DfWorld.Builder();
		w.name = export.name();
		w.englishName = export.englishName();
		w.width = export.width();
		w.height = export.height();
		w.currentYear = year();
		w.tiles = tiles();
		w.regions = List.copyOf(export.regions());
		w.undergroundRegions = export.undergroundRegions();
		w.landmasses = export.landmasses();
		w.mountainPeaks = export.mountainPeaks();
		w.rivers = export.rivers();
		w.constructions = List.copyOf(export.constructions());
		w.creatures = List.copyOf(export.creatures());
		w.sites = sites.values().stream().map(this::withBeliefs).toList();
		w.entities = List.copyOf(entities.values());
		w.figures = List.copyOf(figures.values());
		w.artifacts = List.copyOf(artifacts.values());
		List<HistoricalEvent> events = new ArrayList<>(export.events());
		events.addAll(told);
		w.events = events;
		w.eventCollections = List.copyOf(collections.values());
		w.eras = export.eras();
		w.writtenContents = List.copyOf(export.writtenContents());
		return w.build();
	}

	private List<WorldTile> tiles() {
		if (evilness.isEmpty()) return export.tiles();
		return export.tiles().stream().map(t -> tile(new Coord(t.x(), t.y()))).toList();
	}

	/** A tile of the map as it is now. */
	WorldTile tile(Coord at) {
		WorldTile t = export.tile(at.x(), at.y());
		Integer now = evilness.get(at);
		return now == null ? t : new WorldTile(t.x(), t.y(), t.biome(), now, t.savagery(), t.elevation(), t.lake(), t.river(), t.road(), t.volcanism(), t.peak(), t.riverDirs());
	}

	/** The beast that hunts on a tile, or null. */
	public HistoricalFigure claimOf(Coord tile) { return figures.get(hunters.getOrDefault(tile, -1)); }
	Set<Coord> landOf(int beast) { return Collections.unmodifiableSet(hunts.getOrDefault(beast, Set.of())); }
	/** Whoever made land evil that still is. */
	List<Integer> blighters() { return List.copyOf(blights.keySet()); }
	Set<Coord> blightOf(int figure) { return blights.containsKey(figure) ? Collections.unmodifiableSet(blights.get(figure).tiles()) : Set.of(); }
	boolean isBlighted(Coord tile) { return blights.values().stream().anyMatch(b -> b.tiles().contains(tile)); }
	int blightedFrom(int figure) { return blights.get(figure).site(); }

	/** What became of the land since the export. */
	public Wilderness wilderness() {
		Map<Coord, Wilderness.Claim> held = new HashMap<>();
		hunters.forEach((tile, beast) -> held.put(tile, new Wilderness.Claim(beast, homeOf(beast))));
		Map<Coord, Boolean> evil = new HashMap<>();
		evilness.forEach((tile, now) -> evil.put(tile, now == EVIL));
		return new Wilderness(held, evil);
	}

	/** Seasons since the export. */
	/** The great threat of this world, or the last one it had. Null if there never was any. */
	public Doom doom() { return menace.doom(); }
	/** The season in which the last one ended. */
	int doomOver() { return menace.over(); }
	/** True for whoever is a threat to the world now. */
	boolean isDoom(int figure) { return menace.is(figure); }
	boolean wasDoom(int figure) { return menace.wasEver(figure); }

	public int seasons() { return seasons; }
	public int year() { return export.currentYear() + seasons / 4; }
	/** 0 is spring. */
	public int season() { return seasons % 4; }

	/** Everything told since the export, oldest first. */
	public List<HistoricalEvent> told() { return Collections.unmodifiableList(told); }

	/** Those who lost their mind to a strange mood and are still alive. */
	public Map<Integer, Madness> mad() { return Collections.unmodifiableMap(mad); }

	/** Schemes that nobody has found out yet. */
	public Collection<Plot> plots() { return Collections.unmodifiableCollection(plots.values()); }
	Optional<Plot> plotOf(int villain) { return Optional.ofNullable(plots.get(villain)); }
	boolean hasSchemed(int figure) { return schemed.contains(figure); }
	Map<Integer, Captive> captives() { return Collections.unmodifiableMap(captives); }

	/** Ways to the underworld that nobody has sealed. */
	public Collection<Breach> breaches() { return Collections.unmodifiableCollection(breaches.values()); }
	boolean isLord(int figure) { return lords.contains(figure); }

	Crowns crowns() { return crowns; }
	Beliefs beliefs() { return beliefs; }
	Chapters guilds() { return guilds; }
	/** Who believes what, all over the world. */
	public Faiths faiths() { return beliefs.share(); }
	/** Players who serve a people, hold land or rule. */
	public Collection<Reign> reigns() { return crowns.all(); }
	/** Peoples whose throne a player may take because they slew who sat on it, with that player. */
	public Map<Integer, String> claims() { return crowns.claims(); }

	/** Armies that are on their way to a town. */
	public Collection<Campaign> campaigns() { return Collections.unmodifiableCollection(campaigns.values()); }
	Campaign campaign(int id) { return campaigns.get(id); }

	int nextFigure() { return nextFigure; }
	int nextSite() { return nextSite; }

	/** The highest number that a site has. */
	public int lastSite() { return nextSite - 1; }
	int nextArtifact() { return nextArtifact; }
	Collection<Site> sites() { return sites.values(); }
	Collection<Artifact> artifacts() { return artifacts.values(); }
	Collection<Entity> entities() { return entities.values(); }
	Set<Vacancy> vacancies() { return vacancies; }
	/** The child for whom this office is kept, if any. */
	Optional<Claim> claimOn(int entityId, int assignmentId) { return Optional.ofNullable(claims.get(new Office(entityId, assignmentId))); }
	/** Offices kept for this child, as pairs of an entity's id and its assignment. */
	List<Vacancy> claimsOf(int child) {
		return claims.entrySet().stream().filter(c -> c.getValue().child() == child)
			.map(c -> new Vacancy(c.getKey().entityId(), c.getKey().assignmentId(), c.getValue().before())).toList();
	}
	Site site(int id) { return sites.get(id); }
	Entity entity(int id) { return entities.get(id); }
	public HistoricalFigure figure(int id) { return figures.get(id); }
	Artifact artifact(int id) { return artifacts.get(id); }
	int homeOf(int figureId) { return homes.getOrDefault(figureId, -1); }
	/** Sites that have anyone named living in them. */
	Set<Integer> inhabited() { return livingAt.keySet(); }
	Set<Integer> livingAt(int siteId) { return livingAt.getOrDefault(siteId, Set.of()); }

	List<HistoricalFigure> residents(int siteId) {
		return livingAt(siteId).stream().map(figures::get).filter(f -> !Beasts.isBeast(f)).toList();
	}

	/** How many live in a settlement, named or not. 0 for ruins and the wilds. */
	public int people(int siteId) {
		int count = people.getOrDefault(siteId, 0);
		return count > 0 && playersOwn.contains(siteId) ? Math.max(1, residents(siteId).size()) : count;
	}

	/** How many can live in a settlement as it is now. */
	int roomIn(int siteId) { return capacity(sites.get(siteId)) + extraRoom.getOrDefault(siteId, 0); }

	/** Everywhere people live, and how many of them. */
	public Map<Integer, Integer> population() {
		Map<Integer, Integer> all = new HashMap<>();
		people.keySet().forEach(site -> all.put(site, people(site)));
		return all;
	}

	/** The last attack on a town. Empty if there was none since the export, or since it was resettled. */
	Optional<Trouble> troubleOf(int siteId) { return Optional.ofNullable(troubles.get(siteId)); }

	/** True if a town built a wall since the export, and still stands behind it. */
	public boolean isWalled(int siteId) { return walled.contains(siteId); }
	public Set<Integer> walled() { return Collections.unmodifiableSet(walled); }

	/** What towns run short of now, by site. */
	public Map<Integer, Shortage> shortages() { return Collections.unmodifiableMap(shortages); }
	/** Towns that have more of something than they can use. */
	public Map<Integer, Plenty> plenties() { return Collections.unmodifiableMap(plenties); }

	/** Villages founded since the export, by site. A ruined one still counts. */
	Map<Integer, Village> villages() { return Collections.unmodifiableMap(villages); }

	WorldScale scale() { return new WorldScale(export.width(), export.height(), WorldScale.DEFAULT_BLOCKS_PER_TILE); }

	/** True for a place that a player founded or brought back, where nobody turns up by chance. */
	boolean isPlayersOwn(int siteId) { return playersOwn.contains(siteId); }

	/** The civilization that a group such as a town's government belongs to, or -1. */
	int civilizationOf(int entityId) {
		return civilizations.computeIfAbsent(entityId, id -> {
			Entity current = entities.get(id);
			for (int steps = 0; current != null && steps < 8; steps++) {
				if (current.type().equals("civilization")) return current.id();
				current = current.links().stream().filter(l -> l.type().equals("PARENT")).findFirst().map(l -> entities.get(l.targetId())).orElse(null);
			}
			return -1;
		});
	}

	/** The civilization that holds a settlement, or -1. */
	int holderOf(Site site) { return people(site.id()) > 0 ? civilizationOf(site.ownerId()) : -1; }

	private static boolean isWar(EventCollection war, int a, int b) {
		return war.type().equals("war") && war.endYear() == -1
			&& (war.aggressorId() == a && war.defenderId() == b || war.aggressorId() == b && war.defenderId() == a);
	}

	List<EventCollection> wars() {
		return collections.values().stream().filter(c -> c.type().equals("war") && c.endYear() == -1).toList();
	}
}
