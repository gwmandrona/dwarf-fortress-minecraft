package io.github.gwmandrona.dfworlds.alchemy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * How alchemy works in one world. It all follows from the world's name, so nothing about it is saved: never change the order
 * in which the dice fall here.
 *
 * <p>Every substance has two essences: one of its own, and the nature of its family. A mixture adds them up, the first one
 * put in counts for more, and essences that are opposites destroy each other. The strongest that is left decides what the
 * brew does, the next one how. So a player who finds out what is in things can tell beforehand what they will make.
 */
public final class Rules {
	public static final int ESSENCES = 8;
	/** The fewest and the most substances in a mixture. */
	public static final int LEAST = 2, MOST = 4;
	/** What the first one counts more. */
	private static final int HEART = 1;
	/** From this much of the strongest essence on, a brew has the second and the third strength. */
	private static final int STRONG = 5, STRONGEST = 7;

	private static final List<String> NAMES = List.of("Salt", "Gall", "Dew", "Marrow", "Thorn", "Moth", "Tallow", "Amber", "Quill", "Husk", "Loam", "Brine", "Soot", "Wax", "Reed",
		"Nettle", "Pearl", "Chalk", "Resin", "Lye", "Vinegar", "Copper", "Moss", "Horn");
	private static final int[] COLORS = {0xD9534A, 0xE8963C, 0xE6D44E, 0x7CC457, 0x4FC4B8, 0x5B8DE0, 0xA874DC, 0xD8DCE4};
	/** How hot the fire has to be, from 0 to 100. Two essences share each of these. */
	private static final int[] HEATS = {28, 42, 56, 70};

	private final long seed;
	private final List<Essence> essences = new ArrayList<>();
	private final int[] opposites = new int[ESSENCES], natures = new int[ESSENCES], heats = new int[ESSENCES];
	private final Virtue[] virtues = new Virtue[ESSENCES];
	private final Temper[] tempers = new Temper[ESSENCES];

	public Rules(String world) {
		long spread = world.hashCode() * 0x9E3779B97F4A7C15L;
		seed = spread ^ spread >>> 32;
		List<String> names = shuffled(NAMES, "names");
		List<Integer> colors = shuffled(Arrays.stream(COLORS).boxed().toList(), "colors"), pairs = shuffled(numbers(ESSENCES), "opposites"), kin = shuffled(numbers(ESSENCES), "natures"),
			fires = shuffled(numbers(ESSENCES), "heats");
		List<Temper> moods = shuffled(List.of(Temper.values()), "tempers");
		// Every world can heal. What else it knows differs.
		List<Virtue> known = new ArrayList<>(shuffled(Arrays.stream(Virtue.values()).filter(v -> v != Virtue.MENDING).toList(), "virtues").subList(0, ESSENCES - 1));
		known.add(Virtue.MENDING);
		known = shuffled(known, "powers");
		for (int i = 0; i < ESSENCES; i++) {
			essences.add(new Essence(names.get(i), colors.get(i)));
			opposites[pairs.get(i)] = pairs.get(i ^ 1);
			natures[i] = kin.get(i);
			heats[i] = HEATS[fires.get(i) % HEATS.length];
			virtues[i] = known.get(i);
			tempers[i] = moods.get(i);
		}
	}

	private Random dice(String what) {
		long mixed = (seed + what.hashCode() * 1009L) * 0x9E3779B97F4A7C15L;
		return new Random(mixed ^ mixed >>> 32);
	}

	private <T> List<T> shuffled(List<T> from, String what) {
		List<T> all = new ArrayList<>(from);
		Collections.shuffle(all, dice(what));
		return all;
	}

	private static List<Integer> numbers(int count) {
		List<Integer> all = new ArrayList<>();
		for (int i = 0; i < count; i++) all.add(i);
		return all;
	}

	public Essence essence(int id) { return essences.get(id); }

	/** What brews do in which this is the strongest. */
	public Virtue virtue(int essence) { return virtues[essence]; }

	/** How brews work in which this comes second. */
	public Temper temper(int essence) { return tempers[essence]; }

	public int opposite(int essence) { return opposites[essence]; }

	/** How hot the fire has to be for brews in which this is the strongest. */
	public int heat(int essence) { return heats[essence]; }

	/** What all of a family have in common. */
	public int nature(Family family) { return natures[family.ordinal()]; }

	/** What a substance has the most of. Never its nature, nor the opposite of that. */
	public int essence(Substance substance) {
		int nature = nature(substance.family());
		List<Integer> possible = new ArrayList<>(numbers(ESSENCES));
		possible.removeIf(e -> e == nature || e == opposites[nature]);
		// Dealt in rounds, so that every family has some of everything.
		return shuffled(possible, substance.family() + " " + substance.place() / possible.size()).get(substance.place() % possible.size());
	}

	/** @param parts from {@link #LEAST} to {@link #MOST} different ones. The first one counts for more. */
	public Outcome mix(List<Substance> parts) {
		int[] mains = parts.stream().mapToInt(this::essence).toArray(), kin = parts.stream().mapToInt(p -> nature(p.family())).toArray(), strengths = parts.stream().mapToInt(Substance::strength).toArray();
		return mix(mains, kin, strengths);
	}

	/** The same for things of which somebody only supposes what is in them. A nature of -1 is left out. */
	Outcome mix(int[] mains, int[] kin, int[] strengths) {
		int[] amounts = new int[ESSENCES];
		for (int i = 0; i < mains.length; i++) {
			amounts[mains[i]] += strengths[i] + (i == 0 ? HEART : 0);
			if (kin[i] >= 0) amounts[kin[i]]++;
		}
		List<Integer> quenched = new ArrayList<>();
		for (int e = 0; e < ESSENCES; e++) {
			int other = opposites[e], gone = Math.min(amounts[e], amounts[other]);
			if (e < other && gone > 0) {
				amounts[e] -= gone;
				amounts[other] -= gone;
				quenched.add(e);
			}
		}
		int first = strongest(amounts, -1), most = amounts[first];
		if (most < 2) return new Outcome(Outcome.Kind.INERT, -1, -1, 1, quenched);
		int second = strongest(amounts, first), next = amounts[second];
		if (next == most) return new Outcome(Outcome.Kind.UNSETTLED, first, second, 1, quenched);
		if (next == 0) second = -1;
		for (int e = 0; e < ESSENCES; e++) {
			if (e != second && e != first && amounts[e] == next) {
				second = -1;
				break;
			}
		}
		return new Outcome(Outcome.Kind.BREW, first, second, most >= STRONGEST ? 3 : most >= STRONG ? 2 : 1, quenched);
	}

	private static int strongest(int[] amounts, int except) {
		int best = except == 0 ? 1 : 0;
		for (int e = 0; e < amounts.length; e++) {
			if (e != except && amounts[e] > amounts[best]) best = e;
		}
		return best;
	}

	/** What comes out of the still. @param outcome one that is a brew */
	public Brew brew(Outcome outcome, Form form, Grade grade) {
		Temper temper = outcome.second() < 0 ? null : temper(outcome.second());
		return new Brew(form, virtue(outcome.first()), java.util.Optional.ofNullable(temper), temper == Temper.TWOFOLD ? java.util.Optional.of(virtue(outcome.second())) : java.util.Optional.empty(), outcome.strength(), grade,
			essence(outcome.first()).color());
	}
}
