package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.creature.Allegiance;
import io.github.gwmandrona.dfworlds.creature.CivRelations;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Where new characters can come from, and what that makes others think of them. */
public final class Peoples {
	/** Old worlds have hundreds of hamlets. Nobody reads a list that long. */
	private static final int MOST_HOMES = 40;
	/** Respected: people at home trust the character enough to travel with them. */
	static final int AT_HOME = 25;
	/** Just inside Enemy, so that one good deed is a first step out of it. */
	static final int AT_WAR = -50;
	/** Distrusted, for peoples who would fight each other on sight without a declared war. */
	static final int UNEASY = -15;

	private final History history;
	private final Residents residents;
	private final WorldLookup lookup;
	private final CivRelations relations;

	public Peoples(History history, Residents residents) {
		this.history = history;
		this.residents = residents;
		lookup = new WorldLookup(history.world());
		relations = new CivRelations(history.world(), lookup);
	}

	/** Every civilization that still holds a town, those with the most towns first. */
	public List<People> living() {
		Map<Integer, List<Site>> byCivilization = new HashMap<>();
		for (Site site : history.world().sites()) {
			homeland(site).ifPresent(civ -> byCivilization.computeIfAbsent(civ.id(), k -> new ArrayList<>()).add(site));
		}
		List<People> peoples = new ArrayList<>();
		byCivilization.forEach((civ, sites) -> peoples.add(people(history.world().entity(civ), sites)));
		peoples.sort(Comparator.comparingInt((People p) -> p.homes().size()).reversed().thenComparingInt(People::civId));
		return peoples;
	}

	/** The civilization a character from this place belongs to. Empty if nobody can come from here. */
	public Optional<Entity> homeland(Site site) {
		if (site == null || Outlaws.isCamp(site) || Outlaws.isRefuge(site) || SiteFate.of(history, site).kind() != SiteFate.Kind.STANDING) {
			return Optional.empty();
		}
		return Optional.ofNullable(lookup.civilizationOf(site)).filter(civ -> !civ.race().isBlank() && !civ.name().isBlank());
	}

	private People people(Entity civ, List<Site> sites) {
		List<String> enemies = enemiesOf(civ).stream().map(other -> Names.title(other.name())).toList();
		List<People.Home> homes = sites.stream()
			.sorted(Comparator.comparingInt((Site s) -> residents.of(s.id()).size()).reversed().thenComparingInt(Site::id))
			.limit(MOST_HOMES).map(this::home).toList();
		return new People(civ.id(), Names.title(civ.name()), raceOf(civ), enemies, homes);
	}

	/** The named civilizations it is at war with. */
	List<Entity> enemiesOf(Entity civ) {
		return civilizations().stream()
			.filter(other -> !other.name().isBlank() && relations.between(civ.id(), other.id()) == Allegiance.Relation.WAR).toList();
	}

	/** The world at a glance, for someone who knows nothing about it yet. */
	public Setting setting() {
		DfWorld world = history.world();
		String name = world.englishName().isBlank() ? world.name() : world.englishName();
		int towns = 0, ruins = 0;
		for (Site site : world.sites()) {
			if (homeland(site).isPresent()) {
				towns++;
			} else if (SiteFate.of(history, site).kind().ruined()) {
				ruins++;
			}
		}
		int beasts = (int) world.figures().stream().filter(f -> f.isAlive() && !f.deity() && !f.force() && Beasts.isBeast(f) && !f.fields().has(Beasts.WILD)).count();
		return new Setting(Names.title(name), world.currentYear(), towns, ruins, beasts);
	}

	private People.Home home(Site site) {
		WorldScale.Area area = lookup.scale().areaOf(site);
		int x = (area.minX() + area.maxX() + 1) / 2, z = (area.minZ() + area.maxZ() + 1) / 2;
		return new People.Home(site.id(), Names.title(site.name()), site.type().toLowerCase(Locale.ROOT), residents.of(site.id()).size(),
			x, z, Descriptions.ofSettlement(site.type()) + " " + Descriptions.ofLand(lookup.tileAt(x, z)),
			// Every town was founded once. If anything else is worth telling, it comes later than that.
			new Teller(history).storyOf(site, 2).stream().reduce((founding, later) -> later).orElse(""));
	}

	/** What every civilization thinks of someone from this one before they have done anything. Leaves out those who don't care. */
	public Map<Integer, Integer> firstImpressions(Entity home) {
		Map<Integer, Integer> scores = new HashMap<>();
		for (Entity other : civilizations()) {
			if (other.id() == home.id()) {
				scores.put(other.id(), AT_HOME);
			} else if (relations.between(home.id(), other.id()) == Allegiance.Relation.WAR) {
				scores.put(other.id(), AT_WAR);
			} else if (Allegiance.areEnemies(member(home), member(other), relations)) {
				scores.put(other.id(), UNEASY);
			}
		}
		return scores;
	}

	private List<Entity> civilizations() {
		return history.world().entities().stream().filter(e -> e.type().equals("civilization")).toList();
	}

	private static Allegiance.Member member(Entity civ) {
		return new Allegiance.Member(roleOf(raceOf(civ)), civ.id());
	}

	/** How a player of this race counts when two peoples meet. */
	public static Role roleOf(String race) {
		return race.equals("GOBLIN") ? Role.GOBLIN : Role.CITIZEN;
	}

	public static String raceOf(Entity civ) {
		return civ.race().toUpperCase(Locale.ROOT);
	}
}
