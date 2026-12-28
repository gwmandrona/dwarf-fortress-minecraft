package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What the living say about battles, beasts and murders that they or their families went through, and what can be read on the graves. */
public final class Remembrance {
	/**
	 * Something that someone tells of their own life.
	 *
	 * @param event the event it is about, or -1
	 * @param scar  where it can be seen, or null
	 */
	public record Testimony(String words, int event, Scar scar) {}

	private record Loss(Battle.Fallen fallen, Battle battle, Scar scar) {}

	private final History history;
	private final DfWorld world;
	private final List<Scar> scars;
	private final Map<Integer, Loss> losses = new HashMap<>();
	private final Map<Integer, HistoricalEvent> murders = new HashMap<>();

	public Remembrance(History history, List<Scar> scars) {
		this.history = history;
		this.scars = scars;
		world = history.world();
		for (Scar scar : scars) {
			scar.battles().forEach(b -> b.fallen().forEach(f -> losses.put(f.figure(), new Loss(f, b, scar))));
			scar.victims().forEach(f -> losses.put(f.figure(), new Loss(f, null, scar)));
		}
		for (HistoricalEvent e : world.events()) {
			if (e.isType("hf died") && History.text(e, "cause").equals("murdered")) murders.put(History.id(e, "hfid", "victim_hf"), e);
		}
	}

	private String name(int figure) { return history.figureName(figure); }

	private static String ago(int years) { return years <= 0 ? "this year" : years == 1 ? "last year" : years + " years ago"; }

	private int since(int year) { return world.currentYear() - year; }

	/** Such as "goblins", for those who fought on one side. */
	private String host(int people) {
		return history.entity(people).map(Entity::race).filter(r -> r != null && !r.isBlank()).map(r -> switch (Names.race(r)) {
			case "dwarf" -> "dwarves";
			case "elf" -> "elves";
			case "human" -> "humans";
			default -> Names.race(r) + "s";
		}).orElse("raiders");
	}

	private String place(Battle battle) { return battle.site() < 0 ? "in the open" : "before " + history.siteName(battle.site()); }

	/** Everything this person has to tell, what touches them most first. */
	public List<Testimony> of(HistoricalFigure person) {
		List<Testimony> all = new ArrayList<>();
		for (Scar scar : scars) for (Battle battle : scar.battles()) if (battle.foughtIn(person.id())) all.add(veteran(person, scar, battle));
		for (HistoricalFigure dead : Mourning.closeTo(world, person)) {
			if (dead.isAlive()) continue;
			Loss loss = losses.get(dead.id());
			HistoricalEvent murder = murders.get(dead.id());
			if (loss != null) all.add(bereaved(person, dead, loss));
			else if (murder != null) all.add(new Testimony(mine(person, dead) + " was murdered " + ago(since(murder.year())) + place(murder) + "." + age(person, murder.year()), murder.id(), null));
		}
		forebear(person).ifPresent(all::add);
		history.homeOf(person).flatMap(home -> witness(person, home.id())).ifPresent(all::add);
		return List.copyOf(all);
	}

	private String place(HistoricalEvent event) {
		int site = History.id(event, History.SITE);
		return site < 0 ? "" : " in " + history.siteName(site);
	}

	private Testimony veteran(HistoricalFigure person, Scar scar, Battle battle) {
		boolean attacker = battle.attackers().contains(person.id()), won = attacker == battle.won();
		int lost = attacker ? battle.attackersLost() : battle.defendersLost();
		StringBuilder words = new StringBuilder("I fought in ").append(battle.title()).append(", ").append(ago(since(battle.year()))).append(", ").append(place(battle)).append(". ");
		int way = Math.floorMod(person.id(), 3);
		words.append(won ? new String[] {"We won, if that is the word for it.", "We won.", "They ran in the end, and we let them."}[way] : new String[] {"We lost.", "We ran, and I am not ashamed of it.", "We never had a chance."}[way]);
		if (lost > 0) words.append(lost == 1 ? " One of us did not come home." : " " + lost + " of us did not come home.");
		battle.duels().stream().filter(d -> d.one() == person.id() || d.other() == person.id()).findFirst()
			.ifPresent(d -> words.append(" In the middle of it I met ").append(name(d.one() == person.id() ? d.other() : d.one())).append(" alone, and everyone else stood back."));
		List<Integer> slain = battle.fallen().stream().filter(f -> f.slayer() == person.id()).map(Battle.Fallen::figure).toList();
		if (slain.size() == 1) words.append(" I killed ").append(name(slain.getFirst())).append(" there.");
		else if (slain.size() > 1) words.append(" I killed ").append(slain.size()).append(" of them, and I remember one name: ").append(name(slain.getFirst())).append(".");
		return new Testimony(Names.sentences(words.toString()), battle.id(), scar);
	}

	private String mine(HistoricalFigure person, HistoricalFigure dead) { return "My " + Mourning.relation(world, person, dead) + ", " + Names.within(dead.name()) + ","; }

	/** How old they were, if they were a child. */
	private static String age(HistoricalFigure person, int year) {
		int age = year - person.birthYear();
		return age < 0 ? " That was before I was born." : age < Ages.ADULT ? " I was " + (age == 0 ? "not a year old." : age == 1 ? "one year old." : age + " years old.") : "";
	}

	private Testimony bereaved(HistoricalFigure person, HistoricalFigure dead, Loss loss) {
		StringBuilder words = new StringBuilder(mine(person, dead));
		String slayer = world.figure(loss.fallen.slayer()) == null ? "" : name(loss.fallen.slayer()), them = Kin.word(dead, "her", "him", "them");
		if (loss.battle == null) {
			words.append(" was killed by ").append(slayer.isEmpty() ? "a beast" : slayer).append(" before ").append(history.siteName(loss.scar.site())).append(", ").append(ago(since(loss.scar.year()))).append(".");
		} else {
			words.append(" fell in ").append(loss.battle.title()).append(", ").append(ago(since(loss.battle.year()))).append(".");
			if (!slayer.isEmpty()) words.append(" It was ").append(slayer).append(" who killed ").append(them).append(".");
			String done = loss.battle.outrageOn(dead.id()).map(o -> switch (o.kind()) {
				case IMPALED -> " Then they put " + them + " on a stake for everyone to see.";
				case HUNG -> " Then they hung " + them + " from a tree.";
				case PILED -> " Then they threw " + them + " on a heap with the others.";
				case MUTILATED -> " I will not tell you what they did to the body.";
			}).orElse("");
			words.append(done);
			// Those who lost could not go back for their dead.
			if (done.isEmpty() && loss.fallen.attacker() != loss.battle.won()) words.append(" Nobody could go back for ").append(them).append(".");
		}
		return new Testimony(Names.sentences(words + age(person, loss.battle == null ? loss.scar.year() : loss.battle.year())), loss.fallen.event(), loss.scar);
	}

	/** A parent or grandparent who came home from a battle. */
	private Optional<Testimony> forebear(HistoricalFigure person) {
		List<HistoricalFigure> parents = Kin.parents(world, person), elders = new ArrayList<>(parents);
		parents.forEach(p -> elders.addAll(Kin.parents(world, p)));
		for (HistoricalFigure elder : elders) {
			if (losses.containsKey(elder.id())) continue;
			for (Scar scar : scars) for (Battle battle : scar.battles()) {
				if (!battle.foughtIn(elder.id())) continue;
				boolean won = battle.attackers().contains(elder.id()) == battle.won();
				return Optional.of(new Testimony(mine(person, elder) + " fought in " + battle.title() + ", " + ago(since(battle.year())) + ", and came home. "
					+ Names.sentences(Kin.word(elder, "she", "he", "they")) + (elder.isAlive() ? Kin.word(elder, " never speaks", " never speaks", " never speak") : " never spoke") + " of it" + (won ? ", though they won." : "."), battle.id(), scar));
			}
		}
		return Optional.empty();
	}

	/** Whoever lived through an attack on the town they live in. The export does not say where they were, so they only say that they remember it. */
	private Optional<Testimony> witness(HistoricalFigure person, int home) {
		for (Scar scar : scars) {
			if (scar.site() != home || scar.year() < person.birthYear() + 4) continue;
			int age = scar.year() - person.birthYear();
			String then = age < Ages.ADULT ? "I was " + age + " when " : "I remember when ";
			if (!scar.isBattle()) {
				return Optional.of(new Testimony(then + name(scar.beast()) + " came to " + history.siteName(home) + ". Its tracks are still in the ground outside.", -1, scar));
			}
			Battle battle = scar.battles().getLast();
			return Optional.of(new Testimony(then + "the " + host(battle.attacker()) + " came to " + history.siteName(home) + ". " + battle.dead() + (battle.dead() == 1 ? " person" : " people") + " died in " + battle.title() + ". You can still see where.", battle.id(), scar));
		}
		return Optional.empty();
	}

	// --- What the land itself says -----------------------------------------------------------------------------------

	private static String title(Battle battle) { return Names.sentences(battle.title()); }

	private String people(int entity) { return history.entity(entity).isEmpty() ? "nobody remembers whom" : history.entityName(entity); }

	private static String some(int number) { return number == 0 ? "none" : "" + number; }

	private String who(HistoricalFigure person) {
		return Names.title(person.name()) + ", " + Names.race(person);
	}

	/** The first line is a heading. */
	public List<String> read(Scar scar, ScarPlan.Piece piece) {
		Battle battle = piece.battle();
		List<String> lines = new ArrayList<>();
		HistoricalFigure first = piece.figures().isEmpty() ? null : world.figure(piece.figures().getFirst());
		switch (piece.sort()) {
			case GRAVE, REMAINS, IMPALED -> {
				Battle.Fallen fallen = losses.containsKey(first.id()) ? losses.get(first.id()).fallen : null;
				lines.add(who(first));
				int year = battle != null ? battle.year() : first.deathYear() >= 0 ? first.deathYear() : scar.year();
				lines.add((first.birthYear() >= 0 ? "Born in the year " + first.birthYear() + ", fell" : "Fell") + " in the year " + year + (battle == null ? "." : " in " + battle.title() + "."));
				if (fallen != null && world.figure(fallen.slayer()) != null) lines.add("Killed by " + name(fallen.slayer()) + ".");
				if (battle != null) lines.add(piece.sort() == ScarPlan.Sort.IMPALED ? "Put on a stake by " + people(battle.victor()) + "."
					: "Fought for " + people(fallen != null && fallen.attacker() ? battle.attacker() : battle.defender()) + (piece.sort() == ScarPlan.Sort.REMAINS ? ", and was never buried." : "."));
			}
			case HANGED, HEAP -> {
				lines.add(piece.sort() == ScarPlan.Sort.HANGED ? "Hung here by " + people(battle.victor()) : "Thrown on a heap by " + people(battle.victor()));
				lines.add("After " + battle.title() + ", in the year " + battle.year() + ":");
				lines.add(String.join(", ", piece.figures().stream().limit(8).map(this::name).toList()) + (piece.figures().size() > 8 ? " and " + (piece.figures().size() - 8) + " more." : "."));
			}
			case MOUND -> {
				lines.add("A burial mound");
				lines.add(piece.unnamed() + " who fell in " + battle.title() + " lie here. Nobody wrote down their names.");
			}
			case MONUMENT -> {
				lines.add(title(battle));
				lines.add("In the year " + battle.year() + ", " + people(battle.attacker()) + " met " + people(battle.defender()) + " " + place(battle) + ".");
				lines.add(Names.sentences((history.entity(battle.victor()).isEmpty() ? battle.won() ? "the attackers" : "the defenders" : people(battle.victor())) + " won. " + some(battle.attackersLost()) + " of the attackers died, and " + some(battle.defendersLost()) + " of the defenders."));
				int others = scar.battles().size() - 1;
				if (others > 0) lines.add("It was not the only one: " + String.join(", ", scar.battles().stream().filter(b -> b != battle).limit(4).map(b -> b.title() + " in the year " + b.year()).toList()) + (others > 4 ? " and " + (others - 4) + " more." : "."));
			}
			case DUEL -> {
				lines.add("A ring of stones");
				lines.add(Names.sentences(name(piece.figures().getFirst()) + " and " + name(piece.figures().getLast()) + " met here alone in " + battle.title() + ". Only " + name(piece.figures().getLast()) + " left."));
			}
			case BEAST_BONES -> {
				lines.add("The bones of " + name(scar.beast()));
				lines.add(Names.sentences("the " + Names.race(first) + " died here in the year " + (first.deathYear() >= 0 ? first.deathYear() : scar.year()) + ", after it had killed " + history.killsBy(scar.beast()).size() + "."));
			}
			case TRACK -> {
				lines.add("The way of " + name(scar.beast()));
				lines.add(Names.sentences("the " + Names.race(first) + " came through here to " + history.siteName(scar.site()) + " in the year " + scar.year() + "."));
			}
			case CAMP, LINE, WRECK -> {
				lines.add(piece.sort() == ScarPlan.Sort.LINE ? "The defenders' line" : piece.sort() == ScarPlan.Sort.WRECK ? "A stone thrower" : "Left behind");
				lines.add("From " + battle.title() + ", in the year " + battle.year() + ".");
			}
		}
		return lines;
	}

	/** What to call the place, such as "The Clash of Blazing", or "Where Smaug came". */
	public String title(Scar scar) { return scar.isBattle() ? title(scar.greatest()) : "The trail of " + name(scar.beast()); }

	public String subtitle(Scar scar) {
		int dead = scar.dead();
		if (!scar.isBattle()) return "The " + Names.race(world.figure(scar.beast())) + (scar.slain() ? " died before " : " laid waste to ") + history.siteName(scar.site()) + " in the year " + scar.year() + ".";
		return dead + (dead == 1 ? " person" : " people") + " died here" + (scar.battles().size() == 1 ? " in the year " + scar.year() + "." : " in " + scar.battles().size() + " battles, the last in the year " + scar.year() + ".");
	}

	/** Where someone fell whose body can still be found, or empty. */
	public Optional<Scar> restsAt(int dead) { return Optional.ofNullable(losses.get(dead)).map(Loss::scar); }
}
