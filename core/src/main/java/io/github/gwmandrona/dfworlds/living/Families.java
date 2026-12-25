package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import java.util.*;

/**
 * What passes from parents to children: work, quarrels, and with {@link Chronicler}'s help offices. Ages are real, so
 * someone born today is grown up in {@link Ages#ADULT} years. The export has children of every age, who are first.
 */
public final class Families {
	/** What the export says that children do for a living. */
	public static final String CHILD = "child";
	/** What those do who handed on their work. */
	public static final String ELDER = "elder";
	/** The kind of {@link HistoricalFigure.Relationship} that an inherited quarrel is. */
	public static final String FEUD_TIE = "inherited_grudge";

	/** Chance of a birth in each town and season, as long as it has room. */
	private static final double BIRTHS = 0.12;
	private static final int MOST_CHILDREN = 6;
	private static final int BETWEEN_CHILDREN = 2;
	/** How many take up the work of a parent who still does it. */
	private static final double FOLLOWS = 0.6;
	/** Chance in each season that someone old hands on their work to a child who could do it. */
	private static final double HANDS_ON = 0.08;
	/** Chance that a child gives up work of their own to go on with a parent's. */
	private static final double GIVES_UP = 0.3;
	/** Chance that a grown child makes a parent's quarrel their own when they come of age, and when the parent dies. */
	private static final double TAKES_SIDES = 0.25, KEEPS_FEUD = 0.5;
	/** Nobody carries on more quarrels than this. */
	private static final int MOST_FEUDS = 2;

	/** How close someone is to whoever they might inherit from, closest first. */
	enum Kinship { CHILD, GRANDCHILD, SIBLING, NONE }

	private final Chronicler writer;
	private final Present present;
	private final Map<Integer, HistoricalEvent> deathsAtExport = new HashMap<>();

	Families(Chronicler writer, Present present, DfWorld export) {
		this.writer = writer;
		export.events().stream().filter(e -> e.isType(DIED)).forEach(e -> deathsAtExport.put(History.id(e, "hfid", "victim_hf"), e));
		this.present = present;
	}

	/** True for work that someone can learn from a parent, which fighting is not. */
	static boolean isTrade(String job) {
		return job != null && !Goods.tradeOf(job).isEmpty() && (job.toLowerCase(Locale.ROOT).contains("smith")
			|| !job.toLowerCase(Locale.ROOT).matches(".*(sword|axe|hammer|mace|spear|pike|lasher|bowman|wrestler|recruit|guard|lord|hunter|ranger).*"));
	}

	static boolean isCraft(HistoricalFigure.Skill skill) {
		Skill known = Skill.fromDwarfFortress(skill.name());
		return known != null && known.group() == Skill.Group.EVERYDAY;
	}

	private static boolean isChildsJob(HistoricalFigure figure) {
		return CHILD.equalsIgnoreCase(figure.associatedType()) || "baby".equalsIgnoreCase(figure.associatedType());
	}

	private boolean isGrown(HistoricalFigure figure) { return Ages.isGrown(figure, present.year()); }

	private List<HistoricalFigure> kin(HistoricalFigure of, String... types) {
		return of.figureLinks().stream().filter(l -> List.of(types).contains(l.type())).map(l -> present.figure(l.figureId())).filter(Objects::nonNull).toList();
	}

	private List<HistoricalFigure> parents(HistoricalFigure of) { return kin(of, "mother", "father"); }

	private List<HistoricalFigure> grownChildren(HistoricalFigure of) {
		return kin(of, "child").stream().filter(c -> c.isAlive() && isGrown(c) && !writer.isHeldBack(c))
			.sorted(Comparator.comparingInt(HistoricalFigure::birthYear).thenComparingInt(HistoricalFigure::id)).toList();
	}

	Kinship kinship(HistoricalFigure heir, HistoricalFigure before) {
		List<HistoricalFigure> parents = parents(heir);
		if (parents.contains(before)) return Kinship.CHILD;
		if (parents.stream().anyMatch(p -> parents(p).contains(before))) return Kinship.GRANDCHILD;
		return heir.id() != before.id() && !Collections.disjoint(parents, parents(before)) ? Kinship.SIBLING : Kinship.NONE;
	}

	// --- Births ------------------------------------------------------------------------------------------------------

	void births() {
		for (Site town : List.copyOf(present.sites())) {
			if (present.people(town.id()) == 0 || Outlaws.isCamp(town) || !writer.chance(BIRTHS)) continue;
			List<HistoricalFigure> here = present.residents(town.id());
			int wanted = writer.wanted(town);
			// In a player's own place, families decide for themselves.
			if (!present.isPlayersOwn(town.id()) && here.size() >= wanted + Math.max(2, wanted / 4)) continue;
			writer.any(here.stream().filter(this::mayBearAChild).toList()).ifPresent(mother -> bear(town, mother));
		}
	}

	private HistoricalFigure fatherFor(HistoricalFigure mother) {
		return kin(mother, "spouse").stream().filter(f -> f.isAlive() && f.sex() == HistoricalFigure.MALE && isGrown(f) && f.race().equals(mother.race())
			&& present.homeOf(f.id()) == present.homeOf(mother.id())).findFirst().orElse(null);
	}

	private boolean mayBearAChild(HistoricalFigure mother) {
		if (mother.sex() != HistoricalFigure.FEMALE || !isGrown(mother) || Ages.isOld(mother, present.year()) || Curses.isMask(mother) || Curses.isVampire(mother)) return false;
		HistoricalFigure father = fatherFor(mother);
		if (father == null || Curses.isMask(father) || Curses.isVampire(father)) return false;
		List<HistoricalFigure> children = kin(mother, "child");
		return children.size() < MOST_CHILDREN && children.stream().allMatch(c -> c.birthYear() <= present.year() - BETWEEN_CHILDREN);
	}

	private void bear(Site town, HistoricalFigure mother) {
		HistoricalFigure father = fatherFor(mother);
		writer.nameFor(mother.race()).ifPresent(name -> {
			int id = present.nextFigure();
			int civ = mother.entityLinks().stream().filter(l -> l.type().equals("member")).findFirst().map(HistoricalFigure.EntityLink::entityId).orElse(town.ownerId());
			writer.happen(FIGURE, "hfid", id, "name", name, "race", mother.race(), "sex", writer.random().nextInt(2), "birth_year", present.year(), "job", CHILD,
				"site_id", town.id(), "civ_id", civ, "parent_hfid", mother.id(), OTHER_PARENT, father.id(), "rival_hfid", -1);
			for (HistoricalFigure parent : List.of(mother, father)) {
				Entity realm = realmOf(parent);
				if (realm == null) continue;
				writer.happen(HEIR_BORN, "hfid", id, "ruler_hfid", parent.id(), "civ_id", realm.id(), "site_id", town.id());
				break;
			}
		});
	}

	/** The civilization that someone rules, or null. */
	private Entity realmOf(HistoricalFigure figure) {
		return figure.entityLinks().stream().map(l -> present.entity(l.entityId())).filter(e -> e != null && e.type().equals("civilization")
			&& !e.assignments().isEmpty() && e.assignments().getFirst().figureId() == figure.id()).findFirst().orElse(null);
	}

	// --- Growing up --------------------------------------------------------------------------------------------------

	/** Whoever is old enough takes up some work, and what was kept for them. */
	void comingsOfAge() {
		for (int site : List.copyOf(present.inhabited())) {
			for (int id : List.copyOf(present.livingAt(site))) {
				HistoricalFigure figure = present.figure(id);
				// The export writes for some children what they will do one day, so for those only the year counts.
				int late = present.year() - figure.birthYear() - Ages.ADULT;
				boolean due = isChildsJob(figure) ? late > 0 || late == 0 && id % 4 <= present.season() : late == 0 && id % 4 == present.season();
				if (due && figure.birthYear() >= 0 && !Beasts.isBeast(figure) && !Curses.isMask(figure)) comeOfAge(site, figure);
			}
		}
	}

	private void comeOfAge(int site, HistoricalFigure figure) {
		List<HistoricalFigure> masters = parents(figure).stream().filter(p -> isTrade(p.associatedType())).toList();
		// Somebody has to go on where a parent left off.
		HistoricalFigure master = masters.stream().filter(p -> !p.isAlive()).findFirst()
			.or(() -> writer.chance(FOLLOWS) ? writer.any(masters) : Optional.empty()).orElse(null);
		String job = master != null ? master.associatedType() : isChildsJob(figure) || figure.associatedType() == null || figure.associatedType().equalsIgnoreCase("standard")
			? writer.any(Chronicler.JOBS).orElseThrow() : figure.associatedType();
		writer.happen(GREW_UP, "hfid", figure.id(), "site_id", site, "job", job, TEACHER, master == null ? -1 : master.id());
		inheritOffice(figure);
		for (HistoricalFigure parent : parents(figure)) {
			if (!parent.isAlive()) blood(figure, parent);
			else if (writer.chance(TAKES_SIDES)) quarrel(figure, parent);
		}
	}

	/** Whoever held an office for a child gives it back now. */
	private void inheritOffice(HistoricalFigure heir) {
		for (Present.Vacancy office : present.claimsOf(heir.id())) {
			Entity entity = present.entity(office.entityId());
			if (writer.subjects(entity).stream().anyMatch(f -> f.id() == heir.id())) writer.appoint(entity, office.assignmentId(), heir, office.before(), -1);
		}
	}

	// --- What the old and the dead leave behind ----------------------------------------------------------------------

	void legacies() {
		List<HistoricalEvent> told = present.told(), deaths = new ArrayList<>();
		for (HistoricalEvent event : told.reversed()) {
			// Old curses come to light long after they were spoken.
			if (event.isType(CURSED)) continue;
			if (event.year() != present.year() || event.seconds72() / Chronicler.SEASON_LENGTH != present.season()) break;
			if (event.isType(DIED)) deaths.add(event);
		}
		for (HistoricalEvent death : deaths.reversed()) {
			HistoricalFigure dead = present.figure(death.fields().getInt("hfid"));
			if (dead == null || dead.isAlive() || Beasts.isBeast(dead) || Curses.isMask(dead)) continue;
			if (isTrade(dead.associatedType())) {
				// A dead person lives nowhere, so the children tell where it was.
				grownChildren(dead).stream().filter(c -> isFree(c, dead)).findFirst().ifPresent(heir -> handOn(dead, heir, true));
			}
			List<HistoricalFigure> children = grownChildren(dead);
			children.stream().limit(2).forEach(child -> blood(child, dead));
			if (!children.isEmpty() && writer.chance(KEEPS_FEUD)) quarrel(children.getFirst(), dead);
		}
		for (int site : List.copyOf(present.inhabited())) {
			for (HistoricalFigure old : present.residents(site)) {
				if (writer.isHeldBack(old) || !isTrade(old.associatedType()) || !Ages.isOld(old, present.year()) || writer.holdsOffice(old) || !writer.chance(HANDS_ON)) continue;
				grownChildren(old).stream().filter(c -> present.homeOf(c.id()) == site && isFree(c, old)).findFirst().ifPresent(heir -> handOn(old, heir, false));
			}
		}
	}

	/** Most of those who have a trade of their own keep to it. */
	private boolean isFree(HistoricalFigure heir, HistoricalFigure before) {
		return present.homeOf(heir.id()) >= 0 && !writer.holdsOffice(heir) && !ELDER.equals(heir.associatedType())
			&& (!isTrade(heir.associatedType()) || heir.associatedType().equalsIgnoreCase(before.associatedType()) || writer.chance(GIVES_UP));
	}

	private void handOn(HistoricalFigure before, HistoricalFigure heir, boolean died) {
		writer.happen(HANDED_ON, "hfid", heir.id(), "site_id", present.homeOf(heir.id()), "job", before.associatedType(), TEACHER, before.id(), "died", died);
	}

	/** Children do not forgive whoever killed a parent, unless that was in a war far away. */
	private void blood(HistoricalFigure child, HistoricalFigure dead) {
		HistoricalEvent death = present.told().reversed().stream().filter(e -> e.isType(DIED) && e.fields().getInt("hfid") == dead.id()).findFirst()
			.orElse(deathsAtExport.get(dead.id()));
		if (death == null) return;
		HistoricalFigure slayer = present.figure(History.id(death, "slayer_hfid", "slayer_hf"));
		if (slayer == null || Beasts.isBeast(slayer) || present.homeOf(slayer.id()) < 0 && slayer.isAlive()) return;
		boolean murder = History.text(death, "cause").equals("murdered");
		if (murder || present.homeOf(slayer.id()) == present.homeOf(child.id())) resent(child, slayer, dead, true);
	}

	/** What a parent had against someone in their town. */
	private void quarrel(HistoricalFigure child, HistoricalFigure parent) {
		parent.relationships().stream().filter(r -> r.type().contains("grudge")).map(r -> present.figure(r.figureId()))
			.filter(f -> f != null && !Beasts.isBeast(f)).findFirst().ifPresent(rival -> resent(child, rival, parent, false));
	}

	/** If the enemy is dead, their eldest child has to answer for it. */
	private void resent(HistoricalFigure child, HistoricalFigure enemy, HistoricalFigure because, boolean slain) {
		HistoricalFigure target = enemy.isAlive() ? enemy : grownChildren(enemy).stream().findFirst().orElse(null);
		if (target == null || target.id() == child.id() || Curses.isMask(target)) return;
		boolean family = child.figureLinks().stream().anyMatch(l -> l.figureId() == target.id()) || kinship(child, target) != Kinship.NONE || kinship(target, child) != Kinship.NONE;
		List<HistoricalFigure.Relationship> feuds = child.relationships().stream().filter(r -> r.type().contains("grudge")).toList();
		if (family || feuds.size() >= MOST_FEUDS || feuds.stream().anyMatch(r -> r.figureId() == target.id())) return;
		// Quarrels between places that never meet are soon forgotten.
		if (!slain && present.homeOf(target.id()) != present.homeOf(child.id())) return;
		writer.happen(FEUD, "hfid", child.id(), "target_hfid", target.id(), TEACHER, because.id(), "slain", slain && target == enemy, "site_id", present.homeOf(child.id()));
	}
}
