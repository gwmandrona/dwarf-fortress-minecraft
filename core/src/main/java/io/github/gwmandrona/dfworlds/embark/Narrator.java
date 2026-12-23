package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Teller;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

/** Writes a new character's {@link Introduction} from who they are and how the world stands now. */
public final class Narrator {
	/** Beasts, and thieves who have to be fought. */
	private static final int DANGEROUS = 50;

	/**
	 * What the game knows about the player.
	 *
	 * @param home the hometown, or -1 for an outsider
	 * @param x where the player stands, in blocks
	 * @param visited ids of the sites they have been to
	 * @param promises keys of the quests they took on, finished or not
	 * @param standing the score a civilization gives them, by its id
	 * @param gone tells of figures that have died or were killed since the export
	 */
	public record Traveler(int home, String race, SkillSheet skills, int x, int z, Set<Integer> visited, Set<String> promises,
			boolean hasTalked, boolean hasCompany, IntUnaryOperator standing, IntPredicate gone) {
	}

	private final History history;
	private final Residents residents;
	private final List<Quest> quests;
	private final Peoples peoples;
	private final WorldLookup lookup;
	private final Traveler traveler;

	/** @param quests open ones, in the order in which people bring them up */
	public Narrator(History history, Residents residents, List<Quest> quests, Traveler traveler) {
		this.history = history;
		this.residents = residents;
		this.quests = quests;
		this.traveler = traveler;
		peoples = new Peoples(history, residents);
		lookup = new WorldLookup(history.world());
	}

	public Introduction tell() {
		List<Site> welcoming = history.world().sites().stream().filter(this::isWelcoming)
			.sorted(Comparator.comparingDouble(this::distance).thenComparingInt(Site::id)).toList();
		Site home = history.site(traveler.home()).orElse(null);
		// Where to begin: at home, or where a stranger may find a welcome.
		Site base = home != null && welcoming.contains(home) ? home : welcoming.stream().findFirst().orElse(null);

		List<Introduction.Step> steps = new ArrayList<>();
		if (home == null && base != null) {
			steps.add(findATown(base, welcoming));
		}
		if (base != null) {
			steps.add(talk(base));
		}
		promise(base).ifPresent(steps::add);
		// Goblins fight for their own people only.
		if (base != null && peoples.homeland(base).filter(civ -> Peoples.raceOf(civ).equals("GOBLIN")).isEmpty()) {
			steps.add(company(base));
		}
		if (home != null) {
			welcoming.stream().filter(s -> s.id() != home.id()).findFirst().ifPresent(next -> steps.add(explore(home, next)));
		}
		return new Introduction(past(home), steps);
	}

	private List<String> past(Site home) {
		List<String> past = new ArrayList<>();
		String year = " It is the year " + history.world().currentYear() + ".";
		if (home == null) {
			past.add("You come from far away, and nobody here knows your name." + year);
		} else {
			past.add("You are " + Names.withArticle(Names.race(traveler.race())) + " of " + history.siteName(home.id()) + "." + year);
			SiteFate fate = SiteFate.of(history, home);
			if (fate.kind().ruined()) {
				past.add("Your home is no more. " + Names.sentences(fate.describe(history)));
			}
		}
		Arrays.stream(Skill.values()).max(Comparator.comparingInt(traveler.skills()::experience)).filter(s -> traveler.skills().level(s) > 0)
			.ifPresent(s -> past.add("You know yourself to be "
				+ Names.withArticle((SkillLevels.nameOf(traveler.skills().level(s)) + " " + s.title()).toLowerCase(Locale.ROOT)) + "."));
		if (home != null) {
			// The embark screen told the latest of the two greatest moments. This is another one, if there is any.
			Teller teller = new Teller(history);
			List<String> known = teller.storyOf(home, 2);
			teller.storyOf(home, 3).stream().filter(s -> known.size() < 2 || !s.equals(known.getLast())).reduce((first, later) -> later)
				.ifPresent(story -> past.add("They still tell it at home. " + story));
			enemies(home).ifPresent(past::add);
		}
		return past;
	}

	private Optional<String> enemies(Site home) {
		Set<Integer> alive = new HashSet<>();
		history.world().sites().forEach(s -> peoples.homeland(s).ifPresent(civ -> alive.add(civ.id())));
		List<String> names = peoples.homeland(home).stream().flatMap(civ -> peoples.enemiesOf(civ).stream())
			.filter(civ -> alive.contains(civ.id())).map(civ -> history.entityName(civ.id())).toList();
		if (names.isEmpty()) {
			return Optional.empty();
		}
		String others = names.size() == 1 ? "" : names.size() == 2 ? " and " + names.get(1) : " and " + (names.size() - 1) + " other peoples";
		return Optional.of("Your people are at war with " + names.getFirst() + others + ". Keep away from their towns.");
	}

	private Introduction.Step findATown(Site nearest, List<Site> welcoming) {
		return new Introduction.Step("Find a town", Names.sentences(history.siteName(nearest.id())) + " may take you in. It is "
			+ direction(nearest) + ". Be under a roof by dark.", welcoming.stream().anyMatch(s -> traveler.visited().contains(s.id())));
	}

	private Introduction.Step talk(Site base) {
		String who = residents.of(base.id()).stream().filter(f -> !f.name().isBlank() && !traveler.gone().test(f.id())).findFirst()
			.map(f -> "Start with " + history.figureName(f.id()) + ", or anyone else with a name.").orElse("Look for people with a name.");
		String inside = TownPlan.isUnderground(base) ? " They live inside the mountain, down the stairs behind the gate." : "";
		return new Introduction.Step("Talk to someone", who + " Right-click them, and ask what they have heard." + inside, traveler.hasTalked());
	}

	/** Someone who needs help, at home if possible, with the least dangerous wish. */
	private Optional<Introduction.Step> promise(Site base) {
		Set<Integer> givers = new HashSet<>();
		Optional<Quest> easiest = quests.stream().filter(q -> q.targetSiteId() >= 0 && !traveler.gone().test(q.giverId()))
			// People only bring up their first wish.
			.filter(q -> givers.add(q.giverId()))
			.filter(q -> history.site(q.giverSiteId()).filter(this::isWelcoming).isPresent())
			.min(Comparator.comparing((Quest q) -> base == null || q.giverSiteId() != base.id())
				.thenComparingDouble(q -> base != null && q.giverSiteId() == base.id() ? 0 : distance(history.site(q.giverSiteId()).orElseThrow()))
				.thenComparingInt(Quest::renown));
		boolean done = !traveler.promises().isEmpty();
		if (easiest.isEmpty()) {
			return done ? Optional.of(new Introduction.Step("Make a promise", "You gave your word. A gold mark shows the way.", true)) : Optional.empty();
		}
		Quest quest = easiest.get();
		Site town = history.site(quest.giverSiteId()).orElseThrow();
		String where = base != null && town.id() == base.id() ? "" : " " + Names.sentences(history.siteName(town.id())) + " is " + direction(town) + ".";
		return Optional.of(new Introduction.Step("Make a promise", Names.sentences(history.figureName(quest.giverId())) + " of "
			+ history.siteName(town.id()) + " needs help: \"" + quest.title() + "\"." + where
			+ " Give your word, and a gold mark shows the way. "
			+ (quest.renown() >= DANGEROUS ? "It is dangerous, but there is no hurry." : "There is no hurry."), done));
	}

	private Introduction.Step company(Site base) {
		boolean trusted = peoples.homeland(base).filter(civ -> traveler.standing().applyAsInt(civ.id()) >= Fellowship.TRUSTED).isPresent();
		return new Introduction.Step("Find company", (trusted
			? "Ask someone in town to come with you. They trust you, but their leaders have to stay."
			: "People only travel with those they trust. Keep a promise to their town first, then ask.")
			+ " Together you are safer, most of all at night.", traveler.hasCompany());
	}

	private Introduction.Step explore(Site home, Site next) {
		return new Introduction.Step("See another town", Names.sentences(history.siteName(next.id())) + " is " + direction(next)
			+ ". Leave in the morning, and be under a roof by dark.", traveler.visited().stream().anyMatch(id -> id != home.id()));
	}

	/** Somewhere people live who have a name for their town and no quarrel with the player. */
	private boolean isWelcoming(Site site) {
		if (site.name().isBlank() || residents.of(site.id()).isEmpty()) {
			return false;
		}
		Entity civ = peoples.homeland(site).orElse(null);
		if (civ == null || !Peoples.raceOf(civ).equals(traveler.race()) && Peoples.raceOf(civ).equals("GOBLIN")) {
			return false;
		}
		return new Reputation(Map.of(0, traveler.standing().applyAsInt(civ.id()))).rank(0) != Reputation.Rank.ENEMY;
	}

	private String direction(Site site) {
		return Compass.describe(centerX(site) - traveler.x(), centerZ(site) - traveler.z());
	}

	private double distance(Site site) {
		return Math.hypot(centerX(site) - traveler.x(), centerZ(site) - traveler.z());
	}

	private int centerX(Site site) {
		WorldScale.Area area = lookup.scale().areaOf(site);
		return (area.minX() + area.maxX() + 1) / 2;
	}

	private int centerZ(Site site) {
		WorldScale.Area area = lookup.scale().areaOf(site);
		return (area.minZ() + area.maxZ() + 1) / 2;
	}
}
