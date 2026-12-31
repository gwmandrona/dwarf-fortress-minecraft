package io.github.gwmandrona.dfworlds.rune;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The runes of one world: which sign means what, in which direction they are read, which powers hate each other, and what a
 * power takes if nobody offers it a price. It all follows from the world's name, so nothing about it is saved: never change
 * the order in which the dice fall here.
 *
 * <p>A sign is a stave with a mark. All runes on the same stave are of one {@link Sense.Kind}, in every world. Four signs mean nothing, and nobody ever
 * writes them.
 */
public final class Script {
	public static final int STAVES = 3, MARKS = 8, SIGNS = STAVES * MARKS;
	/** The first letter of the runes' own font. */
	private static final char FIRST = '\uE000';
	private static final List<String> NAMES = List.of("Urd", "Kol", "Asen", "Thur", "Mist", "Gar", "Ebal", "Nid", "Orr", "Sigun", "Vel", "Dak", "Hrim", "Ost", "Zan", "Lok",
		"Rith", "Bem", "Isk", "Ung", "Tal", "Ader", "Fen", "Kadol", "Shem", "Nar", "Ilt", "Gost", "Em", "Vabok");

	private final long seed;
	private final Sense[] senses = new Sense[SIGNS];
	private final int[] signs = new int[Sense.values().length];
	private final List<String> names;
	private final Sense[] foes = new Sense[Sense.values().length], tolls = new Sense[Sense.values().length];
	private final boolean outwardFirst;

	public Script(String world) {
		long spread = (world.hashCode() + 77L) * 0x9E3779B97F4A7C15L;
		seed = spread ^ spread >>> 32;
		names = shuffled(NAMES, "names");
		List<Integer> staves = shuffled(List.of(0, 1, 2), "staves");
		for (Sense.Kind kind : Sense.Kind.values()) {
			List<Integer> marks = shuffled(List.of(0, 1, 2, 3, 4, 5, 6, 7), "marks " + kind);
			for (Sense sense : Sense.of(kind)) {
				int sign = staves.get(kind.ordinal()) * MARKS + marks.get(sense.ordinal() - Sense.of(kind).getFirst().ordinal());
				senses[sign] = sense;
				signs[sense.ordinal()] = sign;
			}
		}
		List<Sense> pairs = shuffled(Sense.of(Sense.Kind.POWER), "feuds"), prices = shuffled(Sense.of(Sense.Kind.PRICE), "tolls");
		for (int i = 0; i < pairs.size(); i++) {
			foes[pairs.get(i).ordinal()] = pairs.get(i ^ 1);
			tolls[pairs.get(i).ordinal()] = prices.get(i % prices.size());
		}
		outwardFirst = dice("direction").nextBoolean();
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

	/** Null for the four that mean nothing. */
	public Sense sense(int sign) { return sign < 0 || sign >= SIGNS ? null : senses[sign]; }

	public int sign(Sense sense) { return signs[sense.ordinal()]; }

	public List<Integer> signs(Sense... of) { return Arrays.stream(of).map(this::sign).toList(); }

	/** What people call a rune, whatever it means. */
	public String name(int sign) { return names.get(sign); }

	/** The power that this one cannot stand beside it. */
	public Sense foe(Sense power) { return foes[power.ordinal()]; }

	/** What a power takes for itself if no price is offered. */
	public Sense toll(Sense power) { return tolls[power.ordinal()]; }

	/** True if a power before the moment goes out to others, and one after it comes to the bearer. False if it is the other way around. */
	public boolean outwardFirst() { return outwardFirst; }

	public static int staveOf(int sign) { return sign / MARKS; }

	/** To be written in the font dfworlds:runes. */
	public static String letters(List<Integer> signs) {
		StringBuilder all = new StringBuilder();
		for (int sign : signs) all.append((char) (FIRST + sign));
		return all.toString();
	}
}
