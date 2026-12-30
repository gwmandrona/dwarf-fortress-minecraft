package io.github.gwmandrona.dfworlds.smithing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * How metals behave in one world. Each of the eight additions gives a trait of its own, and they stand in a ring: neighbors
 * belong together, and those that face each other do not mix. Everything follows from the world's name, so nothing of it is
 * saved. Never change the order of the dice in here, or the alloys of every world change.
 */
public final class Ring {
	public static final int SIZE = Addition.values().length;
	/** Those that stand opposite each other are this far apart. */
	public static final int OPPOSITE = SIZE / 2;
	/** Bars of the hard metal that one bar of an addition is enough for. */
	public static final int PER_ADDITION = 4;
	/** What a rich or a strained alloy keeps of the durability. */
	private static final double WORN = 0.75;
	private static final List<String> WORDS = List.of("Dusk", "Thorn", "Gloam", "Raven", "Ember", "Moon", "Storm", "Ash", "Dawn", "Wyrm", "Frost", "Oath", "Star", "Blood", "Mist", "Sun", "Deep", "Bone", "Sky", "Tide");

	private final Trait[] traits = new Trait[SIZE];
	/** The place of each addition in the ring. */
	private final int[] places = new int[SIZE];
	private final String[] words = new String[SIZE];
	private final int[] hues = new int[SIZE];

	public Ring(String world) {
		Random dice = new Random(world.hashCode() * 0x9E3779B97F4A7C15L ^ 0x6D6574616CL);
		List<Trait> all = new ArrayList<>(Arrays.asList(Trait.values()).subList(0, 13));
		Collections.shuffle(all, dice);
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < SIZE; i++) {
			order.add(i);
		}
		Collections.shuffle(order, dice);
		List<String> names = new ArrayList<>(WORDS);
		Collections.shuffle(names, dice);
		int hue = dice.nextInt(360);
		for (int i = 0; i < SIZE; i++) {
			traits[i] = all.get(i);
			places[i] = order.get(i);
			words[i] = names.get(i);
			hues[i] = (hue + i * 135) % 360;
		}
	}

	/** What this metal gives to others in this world. */
	public Trait trait(Addition addition) {
		return traits[addition.ordinal()];
	}

	/** Steps from one to the other on the shorter way round, from 0 to {@link #OPPOSITE}. */
	public int distance(Addition a, Addition b) {
		return apart(places[a.ordinal()], places[b.ordinal()]);
	}

	static int apart(int a, int b) {
		int steps = Math.abs(a - b);
		return Math.min(steps, SIZE - steps);
	}

	/** Those next to it, always two. */
	public List<Addition> neighbors(Addition addition) {
		return Arrays.stream(Addition.values()).filter(other -> distance(addition, other) == 1).toList();
	}

	/**
	 * @param base   a metal that can be alloyed
	 * @param second null or the same as the first for only one addition
	 */
	public Alloy melt(Metal base, Addition first, Addition second) {
		if (!base.takesAdditions()) {
			throw new IllegalArgumentException(base + " cannot be alloyed");
		}
		String metal = base.title();
		if (second == null) {
			return new Alloy(base, first, null, capital(first.title()) + "-tempered " + metal, mix(base.color(), first.color(), 0.45), List.of(grant(first, 1)), 1, 0);
		}
		if (first == second) {
			return new Alloy(base, first, first, capital(first.title()) + "-rich " + metal, mix(base.color(), first.color(), 0.7), List.of(grant(first, 2)), base.isForgiving() ? 1 : WORN, 0);
		}
		if (first.compareTo(second) > 0) {
			return melt(base, second, first);
		}
		int distance = distance(first, second);
		// Bronze brings together what would not mix in anything else.
		int felt = base.isForgiving() && distance > 2 ? distance - 1 : distance;
		if (felt == OPPOSITE) {
			return new Alloy(base, first, second, capital(metal), base.color(), List.of(), 1, distance);
		}
		if (distance == 1) {
			int pair = pair(first, second);
			return new Alloy(base, first, second, words[pair] + "wrought " + metal, mix(base.color(), vivid(hues[pair]), 0.7), List.of(grant(first, 2), grant(second, 2)), 1, distance);
		}
		return new Alloy(base, first, second, capital(first.title()) + "-" + second.title() + " " + metal, mix(base.color(), mix(first.color(), second.color(), 0.5), 0.55),
			List.of(grant(first, 1), grant(second, 1)), felt == 3 && !base.isForgiving() ? WORN : 1, distance);
	}

	private Grant grant(Addition addition, int level) {
		return new Grant(trait(addition), level, Grant.ALLOY);
	}

	/** A number for each of the eight pairs of neighbors. */
	private int pair(Addition a, Addition b) {
		int low = Math.min(places[a.ordinal()], places[b.ordinal()]), high = Math.max(places[a.ordinal()], places[b.ordinal()]);
		return high - low == 1 ? low : high;
	}

	private static String capital(String word) {
		return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
	}

	/** @param share of the second color */
	static int mix(int a, int b, double share) {
		int color = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			color |= (int) Math.round((a >> shift & 255) * (1 - share) + (b >> shift & 255) * share) << shift;
		}
		return color;
	}

	/** A bright color of this hue, from 0 to 359. */
	private static int vivid(int hue) {
		int color = 0;
		for (int n : new int[] {5, 3, 1}) {
			double k = (n + hue / 60.0) % 6;
			color = color << 8 | (int) Math.round(255 * (0.95 - 0.7 * Math.clamp(Math.min(k, 4 - k), 0, 1)));
		}
		return color;
	}
}
