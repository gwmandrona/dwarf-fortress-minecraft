package io.github.gwmandrona.dfworlds.alchemy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * What one player knows about the alchemy of their world. Nothing is in here that they could not know: they saw it, read it,
 * were told, or it is the only thing that fits what they saw. Everything known is true.
 */
public final class Notes {
	/** Older trials that were like many others are dropped. */
	public static final int MOST_TRIALS = 120;
	/** Beyond this many possibilities, a trial does not say enough yet. */
	private static final int TOO_MANY = 40_000;

	/** What there is to know. For a substance and a family it is which essence, for the rest what an essence does. */
	public enum Kind { SUBSTANCE, FAMILY, VIRTUE, TEMPER, OPPOSITE, HEAT }

	/** @param of an item id, the name of a family, or the number of an essence */
	public record Fact(Kind kind, String of) {
		public static Fact of(Substance substance) { return new Fact(Kind.SUBSTANCE, substance.item()); }
		public static Fact of(Family family) { return new Fact(Kind.FAMILY, family.name()); }
		public static Fact of(Kind kind, int essence) { return new Fact(kind, String.valueOf(essence)); }

		public String write() { return kind + ":" + of; }

		/** Null for what this version does not know. */
		public static Fact read(String text) {
			int colon = text.indexOf(':');
			for (Kind kind : Kind.values()) {
				if (colon > 0 && kind.name().equals(text.substring(0, colon))) return new Fact(kind, text.substring(colon + 1));
			}
			return null;
		}
	}

	private final Set<Fact> known;
	/** What the player supposes, by item. Penciled in, and maybe wrong. */
	private final Map<String, Integer> guesses;
	private final List<Trial> trials;
	/** The last day on which something was tasted, and how many times. */
	private long day;
	private int tasted;

	public Notes() { this(Set.of(), Map.of(), List.of(), 0, 0); }

	public Notes(Collection<Fact> known, Map<String, Integer> guesses, List<Trial> trials, long day, int tasted) {
		this.known = new HashSet<>(known);
		this.guesses = new HashMap<>(guesses);
		this.trials = new ArrayList<>(trials);
		this.day = day;
		this.tasted = tasted;
	}

	public Notes copy() { return new Notes(known, guesses, trials, day, tasted); }

	public Set<Fact> known() { return Set.copyOf(known); }
	public Map<String, Integer> guesses() { return Map.copyOf(guesses); }
	public List<Trial> trials() { return List.copyOf(trials); }
	public long day() { return day; }
	public int tasted() { return tasted; }

	public boolean knows(Fact fact) { return known.contains(fact); }
	public boolean knows(Kind kind, int essence) { return knows(Fact.of(kind, essence)); }

	/** @param essence -1 to rub it out */
	public void guess(String item, int essence) {
		if (essence < 0 || essence >= Rules.ESSENCES) guesses.remove(item);
		else if (Substance.of(item) != null) guesses.put(item, essence);
	}

	/** @return true if this is new. Whatever follows from it is known from now on, too. */
	public boolean learn(Rules rules, Fact fact) {
		boolean isNew = write(rules, fact);
		if (isNew) conclude(rules);
		return isNew;
	}

	private boolean write(Rules rules, Fact fact) {
		if (!known.add(fact)) return false;
		if (fact.kind == Kind.OPPOSITE) known.add(Fact.of(Kind.OPPOSITE, rules.opposite(Integer.parseInt(fact.of))));
		if (fact.kind == Kind.SUBSTANCE) guesses.remove(fact.of);
		return true;
	}

	/** Whether somebody's tongue still can tell anything today. @param most times a day */
	public boolean canTaste(long today, int most) { return today != day || tasted < most; }

	public void taste(long today) {
		tasted = today == day ? tasted + 1 : 1;
		day = today;
	}

	/**
	 * Writes down a trial, and everything that it shows.
	 *
	 * @return true if nobody had tried this before
	 */
	public boolean observe(Rules rules, Trial trial) {
		boolean isNew = trials.stream().noneMatch(trial::isLike);
		if (isNew) {
			trials.add(trial);
			if (trials.size() > MOST_TRIALS) trials.removeFirst();
		}
		Outcome seen = trial.outcome();
		if (seen.kind() == Outcome.Kind.BREW) {
			write(rules, Fact.of(Kind.VIRTUE, seen.first()));
			write(rules, Fact.of(Kind.HEAT, seen.first()));
			if (seen.second() >= 0) {
				write(rules, Fact.of(Kind.TEMPER, seen.second()));
				if (rules.temper(seen.second()) == Temper.TWOFOLD) write(rules, Fact.of(Kind.VIRTUE, seen.second()));
			}
		}
		seen.quenched().forEach(e -> write(rules, Fact.of(Kind.OPPOSITE, e)));
		conclude(rules);
		return isNew;
	}

	/** Looks through all trials for what can only be one way, until nothing more follows. */
	private void conclude(Rules rules) {
		for (boolean more = true; more;) {
			more = false;
			for (Trial trial : trials) {
				for (Fact fact : follows(rules, trial)) more |= write(rules, fact);
			}
			// Each family has a nature of its own, so the last one is no secret.
			List<Family> open = Arrays.stream(Family.values()).filter(f -> !knows(Fact.of(f))).toList();
			if (open.size() == 1) more |= write(rules, Fact.of(open.getFirst()));
		}
	}

	private List<Fact> follows(Rules rules, Trial trial) {
		List<Substance> parts = trial.parts().stream().map(Substance::of).toList();
		if (parts.contains(null)) return List.of();
		List<Fact> open = new ArrayList<>();
		for (Substance part : parts) {
			if (!knows(Fact.of(part))) open.add(Fact.of(part));
			if (!knows(Fact.of(part.family())) && !open.contains(Fact.of(part.family()))) open.add(Fact.of(part.family()));
		}
		if (open.isEmpty() || Math.pow(Rules.ESSENCES, open.size()) > TOO_MANY) return List.of();
		Set<Integer> taken = new TreeSet<>();
		for (Family family : Family.values()) {
			if (knows(Fact.of(family))) taken.add(rules.nature(family));
		}
		int count = parts.size(), all = (int) Math.pow(Rules.ESSENCES, open.size());
		int[] mains = new int[count], kin = new int[count], strengths = parts.stream().mapToInt(Substance::strength).toArray(), mainAt = new int[count], kinAt = new int[count];
		for (int i = 0; i < count; i++) {
			mainAt[i] = open.indexOf(Fact.of(parts.get(i)));
			kinAt[i] = open.indexOf(Fact.of(parts.get(i).family()));
			mains[i] = rules.essence(parts.get(i));
			kin[i] = rules.nature(parts.get(i).family());
		}
		int[] only = new int[open.size()], now = new int[open.size()];
		Arrays.fill(only, -1);
		for (int code = 0; code < all; code++) {
			for (int i = 0, rest = code; i < now.length; i++, rest /= Rules.ESSENCES) now[i] = rest % Rules.ESSENCES;
			if (!isPossible(rules, open, now, taken)) continue;
			boolean fits = true;
			for (int i = 0; i < count && fits; i++) {
				if (mainAt[i] >= 0) mains[i] = now[mainAt[i]];
				if (kinAt[i] >= 0) kin[i] = now[kinAt[i]];
				fits = mains[i] != kin[i] && mains[i] != rules.opposite(kin[i]);
			}
			if (!fits || !rules.mix(mains, kin, strengths).equals(trial.outcome())) continue;
			for (int i = 0; i < now.length; i++) only[i] = only[i] == -1 || only[i] == now[i] ? now[i] : -2;
		}
		List<Fact> sure = new ArrayList<>();
		for (int i = 0; i < only.length; i++) {
			if (only[i] >= 0) sure.add(open.get(i));
		}
		return sure;
	}

	/** No two families have the same nature. */
	private static boolean isPossible(Rules rules, List<Fact> open, int[] now, Set<Integer> taken) {
		for (int i = 0; i < now.length; i++) {
			if (open.get(i).kind != Kind.FAMILY) continue;
			if (taken.contains(now[i])) return false;
			for (int j = 0; j < i; j++) {
				if (open.get(j).kind == Kind.FAMILY && now[j] == now[i]) return false;
			}
		}
		return true;
	}

	/**
	 * What the player can expect of a mixture.
	 *
	 * @param sure    false if it rests on something they only suppose, or on a nature they do not know
	 * @param unknown what they know nothing about, not even a guess. Nothing can be said then.
	 */
	public record Hunch(Outcome outcome, boolean sure, List<Substance> unknown) {}

	public Hunch expect(Rules rules, List<Substance> parts) {
		List<Substance> unknown = parts.stream().filter(p -> !knows(Fact.of(p)) && !guesses.containsKey(p.item())).toList();
		if (!unknown.isEmpty() || parts.size() < Rules.LEAST) return new Hunch(null, false, unknown);
		boolean sure = true;
		int[] mains = new int[parts.size()], kin = new int[parts.size()];
		for (int i = 0; i < mains.length; i++) {
			Substance part = parts.get(i);
			boolean known = knows(Fact.of(part)), knownKin = knows(Fact.of(part.family()));
			mains[i] = known ? rules.essence(part) : guesses.get(part.item());
			kin[i] = knownKin ? rules.nature(part.family()) : -1;
			sure &= known && knownKin;
		}
		Outcome outcome = rules.mix(mains, kin, parts.stream().mapToInt(Substance::strength).toArray());
		// It would give away that two essences are opposites.
		if (!outcome.quenched().stream().allMatch(e -> knows(Kind.OPPOSITE, e))) return new Hunch(null, false, List.of());
		return new Hunch(outcome, sure, List.of());
	}

	/** Something this player does not know yet, for a teacher to tell. Null if there is nothing left. */
	public Fact unknown(Random random) {
		Map<Fact, Integer> open = new LinkedHashMap<>();
		for (Family family : Family.values()) open.put(Fact.of(family), 6);
		for (int e = 0; e < Rules.ESSENCES; e++) {
			for (Kind kind : List.of(Kind.VIRTUE, Kind.TEMPER, Kind.OPPOSITE)) open.put(Fact.of(kind, e), 4);
		}
		for (Substance substance : Substance.ALL) open.put(Fact.of(substance), substance.place() < 6 ? 2 : 1);
		open.keySet().removeAll(known);
		int all = open.values().stream().mapToInt(Integer::intValue).sum(), at = all == 0 ? 0 : random.nextInt(all);
		for (Map.Entry<Fact, Integer> each : open.entrySet()) {
			at -= each.getValue();
			if (at < 0) return each.getKey();
		}
		return null;
	}
}
