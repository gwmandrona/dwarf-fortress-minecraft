package io.github.gwmandrona.dfworlds.fighting;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** What a player has learned about fighting: their masters, moves and stances, and which ones they use. */
public final class Training {
	/** So often a move has to work before its master teaches more. */
	public static final int PRACTICE = 12;
	/** How often a move has to work until it is second nature, and until nobody does it better. */
	public static final int FAMILIAR = 20, MASTERED = 60;
	/** Whoever has read an enemy's move this often can do it, too. */
	public static final int SEEN_THROUGH = 8;
	/** Until then, a sign comes with advice. */
	private static final int NEW_SIGN = 3;

	/**
	 * How far a player is with one master.
	 *
	 * @param lessons  how many they had
	 * @param accepted true if they said they would do what comes before the next one
	 * @param done     how often they have done it
	 */
	public record Pupil(int lessons, boolean accepted, int done) {
		public static final Pupil NONE = new Pupil(0, false, 0);
	}

	/** What the player uses with a weapon. Each can be null. */
	public record Choice(Move first, Move second, Stance stance) {
		public static final Choice NONE = new Choice(null, null, null);

		public Move move(boolean other) {
			return other ? second : first;
		}
	}

	private final Map<Integer, Pupil> schools = new LinkedHashMap<>();
	private final Set<Integer> heard = new LinkedHashSet<>();
	private final Set<Move> moves = EnumSet.noneOf(Move.class);
	private final Set<Stance> stances = EnumSet.noneOf(Stance.class);
	private final Map<Move, Integer> uses = new EnumMap<>(Move.class);
	private final Map<Move, Integer> reads = new EnumMap<>(Move.class);
	private final Map<Weapon, Choice> choices = new EnumMap<>(Weapon.class);

	public Training() {
	}

	public Training(Map<Integer, Pupil> schools, Set<Integer> heard, Set<Move> moves, Set<Stance> stances, Map<Move, Integer> uses, Map<Move, Integer> reads, Map<Weapon, Choice> choices) {
		this.schools.putAll(schools);
		this.heard.addAll(heard);
		this.moves.addAll(moves);
		this.stances.addAll(stances);
		this.uses.putAll(uses);
		this.reads.putAll(reads);
		this.choices.putAll(choices);
	}

	public Training copy() {
		return new Training(schools, heard, moves, stances, uses, reads, choices);
	}

	public Map<Integer, Pupil> schools() {
		return Collections.unmodifiableMap(schools);
	}

	public Set<Integer> heard() {
		return Collections.unmodifiableSet(heard);
	}

	public Set<Move> moves() {
		return Collections.unmodifiableSet(moves);
	}

	public Set<Stance> stances() {
		return Collections.unmodifiableSet(stances);
	}

	public Map<Move, Integer> uses() {
		return Collections.unmodifiableMap(uses);
	}

	public Map<Move, Integer> reads() {
		return Collections.unmodifiableMap(reads);
	}

	public Map<Weapon, Choice> choices() {
		return Collections.unmodifiableMap(choices);
	}

	public Pupil pupil(int school) {
		return schools.getOrDefault(school, Pupil.NONE);
	}

	public Choice choice(Weapon weapon) {
		return choices.getOrDefault(weapon, Choice.NONE);
	}

	// --- Masters -------------------------------------------------------------------------------------------------------

	/** True if it is news. */
	public boolean hear(int school) {
		return heard.add(school);
	}

	public void accept(School school) {
		heard.add(school.founder());
		schools.put(school.founder(), new Pupil(pupil(school.founder()).lessons(), true, 0));
	}

	/** Something that a master asked for has happened. True if that was the last of it. */
	public boolean progress(School school, Demand demand) {
		Pupil now = pupil(school.founder());
		if (!now.accepted() || school.before(now.lessons()) != demand || now.done() >= demand.count()) {
			return false;
		}
		schools.put(school.founder(), new Pupil(now.lessons(), true, now.done() + 1));
		return now.done() + 1 == demand.count();
	}

	/** Uses of the first move that are still missing before the master goes on. */
	public int practiceLeft(School school) {
		return pupil(school.founder()).lessons() == 0 ? 0 : Math.max(0, PRACTICE * pupil(school.founder()).lessons() - uses.getOrDefault(school.first(), 0));
	}

	/** True if the player can have the next lesson. */
	public boolean isReady(School school) {
		Pupil now = pupil(school.founder());
		if (now.lessons() >= School.LESSONS || practiceLeft(school) > 0) {
			return false;
		}
		Demand demand = school.before(now.lessons());
		return demand == null || now.accepted() && now.done() >= demand.count();
	}

	/** Gives the next lesson, whoever or whatever teaches it. Returns what it was about, or an empty string if there is none left. */
	public String teach(School school) {
		Pupil now = pupil(school.founder());
		if (now.lessons() >= School.LESSONS) {
			return "";
		}
		heard.add(school.founder());
		switch (now.lessons()) {
			case 0 -> learn(school.first(), school.weapon());
			case 1 -> learn(school.stance(), school.weapon());
			default -> learn(school.second(), school.weapon());
		}
		schools.put(school.founder(), new Pupil(now.lessons() + 1, false, 0));
		return school.subject(now.lessons());
	}

	/** Learns a move, and puts it where there is room for it. */
	public void learn(Move move, Weapon weapon) {
		moves.add(move);
		Choice now = choice(weapon);
		if (now.first() == null && now.second() != move) {
			choices.put(weapon, new Choice(move, now.second(), now.stance()));
		} else if (now.second() == null && now.first() != move) {
			choices.put(weapon, new Choice(now.first(), move, now.stance()));
		}
	}

	private void learn(Stance stance, Weapon weapon) {
		stances.add(stance);
		Choice now = choice(weapon);
		if (now.stance() == null) {
			choices.put(weapon, new Choice(now.first(), now.second(), stance));
		}
	}

	// --- What to use -----------------------------------------------------------------------------------------------------

	/** Puts a move on one of the two places for a weapon, or clears it with null. The same move is never on both. */
	public void choose(Weapon weapon, boolean other, Move move) {
		if (move != null && (!moves.contains(move) || !move.fits(weapon))) {
			return;
		}
		Choice now = choice(weapon);
		Move left = now.move(!other);
		if (move != null && left == move) {
			left = now.move(other);
		}
		choices.put(weapon, other ? new Choice(left, move, now.stance()) : new Choice(move, left, now.stance()));
	}

	public void choose(Weapon weapon, Stance stance) {
		if (stance == null || stances.contains(stance) && stance.fits(weapon)) {
			Choice now = choice(weapon);
			choices.put(weapon, new Choice(now.first(), now.second(), stance));
		}
	}

	/** True if everything the player uses with this weapon comes from one style, as its founder wanted it. */
	public boolean isTrueTo(School school) {
		Choice now = choice(school.weapon());
		return now.stance() == school.stance() && now.first() != null && now.second() != null && school.moves().contains(now.first()) && school.moves().contains(now.second());
	}

	// --- Practice ------------------------------------------------------------------------------------------------------

	/** A move worked against somebody who fights back. */
	public void used(Move move) {
		uses.merge(move, 1, Integer::sum);
	}

	/** 0 at first, 1 once it is familiar, 2 once it is mastered. */
	public int rank(Move move) {
		int times = uses.getOrDefault(move, 0);
		return times >= MASTERED ? 2 : times >= FAMILIAR ? 1 : 0;
	}

	public static String nameOf(int rank) {
		return rank == 2 ? "Mastered" : rank == 1 ? "Familiar" : "New";
	}

	/** What the damage of a move is multiplied with. */
	public double power(Move move) {
		return 1 + 0.1 * rank(move);
	}

	/** The player got out of the way of an enemy's move, or blocked it. True if they can do it themselves now. */
	public boolean read(Move move) {
		return reads.merge(move, 1, Integer::sum) >= SEEN_THROUGH && !moves.contains(move) && move.sign() != null;
	}

	/** True while the player still has to learn what this sign means. */
	public boolean needsAdvice(Sign sign) {
		return reads.entrySet().stream().filter(entry -> entry.getKey().sign() == sign).mapToInt(Map.Entry::getValue).sum() < NEW_SIGN;
	}
}
