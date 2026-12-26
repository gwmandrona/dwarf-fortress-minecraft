package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Soft chords of four notes and slow tunes over them, for songs and background music alike.
 * Every chord moves as little as it can from the one before it.
 */
final class Harmony {
	/** When the notes of a phrase begin, in beats. A phrase has eight, and most of them are silent. */
	private static final double[][] RHYTHMS = {{0, 1.5, 2, 4}, {0.5, 1.5, 3, 5}, {1, 2, 2.5, 4}, {0, 3, 3.5, 5}, {0, 1, 2.5, 4.5}, {1.5, 2, 4}, {0, 2, 3}};
	/** How long the last note of a phrase is held, in beats. */
	private static final double HELD = 3;

	/** @param start in beats from the beginning of the phrase */
	record Tone(double start, double length, int pitch) {}

	private final Tradition.Mode mode;
	private final int key;

	Harmony(Tradition.Mode mode, int key) {
		this.mode = mode;
		this.key = key;
	}

	/** Four chords that can go around for a long time. */
	int[] road(Random random) {
		return mode.roads[random.nextInt(mode.roads.length)];
	}

	/** The lowest note of a chord, between F1 and E2. */
	int bass(int chord) {
		return near(key + mode.at(chord), 34);
	}

	/** The rest of the chord around a middle pitch: third, fifth, seventh and ninth. */
	int[] chord(int chord, int middle) {
		int root = mode.at(chord), third = mode.at(chord + 2) - root, fifth = mode.at(chord + 4) - root, seventh = mode.at(chord + 6) - root, ninth = mode.at(chord + 8) - root;
		// These two would pull the ear somewhere else, so the chord floats instead.
		if (seventh - third == 6) third = mode.at(chord + 3) - root;
		// A ninth this low grinds against the root.
		if (ninth == 13) ninth = 12;
		int[] pitches = {near(key + root + third, middle), near(key + root + fifth, middle), near(key + root + seventh, middle), near(key + root + ninth, middle)};
		Arrays.sort(pitches);
		for (int i = 1; i < pitches.length; i++) {
			if (pitches[i] - pitches[i - 1] == 1) pitches[i - 1] += 12;
		}
		Arrays.sort(pitches);
		return pitches;
	}

	/** The same note in the octave that begins six half steps below the middle. */
	private static int near(int pitch, int middle) {
		return middle - 6 + Math.floorMod(pitch - middle + 6, 12);
	}

	/** Something to come back to. Give it to {@link #phrase} with any two chords. */
	static long motif(Random random) {
		return random.nextLong();
	}

	/**
	 * A few notes over two chords of four beats each.
	 *
	 * @param motif phrases from the same one have the same rhythm and go the same way
	 * @param low   the lowest pitch. The phrase stays within an octave and a half above it.
	 */
	List<Tone> phrase(long motif, int first, int second, int low) {
		Random random = new Random(motif);
		double[] starts = RHYTHMS[random.nextInt(RHYTHMS.length)];
		List<Integer> ladder = new ArrayList<>();
		for (int pitch = low; pitch <= low + 18; pitch++) if (isSweet(pitch)) ladder.add(pitch);
		int at = 2 + random.nextInt(ladder.size() - 4);
		List<Tone> tones = new ArrayList<>();
		for (int i = 0; i < starts.length; i++) {
			boolean last = i == starts.length - 1;
			int pitch = ladder.get(at);
			if (last) pitch = nearest(starts[i] < 4 ? first : second, pitch);
			tones.add(new Tone(starts[i], last ? HELD : starts[i + 1] - starts[i], pitch));
			int step = random.nextInt(4) == 0 ? 2 : 1;
			at = Math.clamp(at + (random.nextBoolean() ? step : -step), 0, ladder.size() - 1);
		}
		return tones;
	}

	private boolean isSweet(int pitch) {
		for (int step : mode.sweet) if (Math.floorMod(pitch - key - mode.at(step), 12) == 0) return true;
		return false;
	}

	/** The note of the chord that is closest. A phrase that ends on one sounds finished. */
	private int nearest(int chord, int pitch) {
		int best = pitch, distance = 99;
		for (int part : new int[] {0, 2, 4}) {
			int there = near(key + mode.at(chord + part), pitch);
			if (Math.abs(there - pitch) < distance) {
				distance = Math.abs(there - pitch);
				best = there;
			}
		}
		return best;
	}
}
