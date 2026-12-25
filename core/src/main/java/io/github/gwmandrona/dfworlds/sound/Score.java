package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Quiet music that nobody in the world plays, for the player alone. Every seed gives another piece. */
public enum Score {
	/** Under the open sky: a lute, played for nobody in particular. */
	WANDERING,
	/** In towns after dark, and by the fire: slower, with a flute far away. */
	EVENING,
	/** In the halls below the mountains: voices, a drum, and a few strings. */
	HALLS,
	/** In the caverns: mostly silence. */
	CAVERNS,
	/** In the underworld, where nothing means well. */
	UNDERWORLD;

	public Piece of(long number) {
		Random random = new Random(number * 0x9E3779B97F4A7C15L + ordinal());
		return switch (this) {
			case WANDERING -> strings(random, false);
			case EVENING -> strings(random, true);
			case HALLS -> halls(random);
			case CAVERNS -> caverns(random);
			case UNDERWORLD -> underworld(random);
		};
	}

	private static final int[][] JOURNEYS = {{0, 0, 5, 5, 2, 2, 6, 6}, {0, 6, 5, 6, 0, 2, 6, 0}, {0, 3, 0, 6, 5, 2, 6, 0}, {0, 0, 3, 3, 5, 6, 0, 0}, {0, 2, 6, 3, 0, 5, 6, 6}};

	private static Piece strings(Random random, boolean evening) {
		List<Note> notes = new ArrayList<>();
		Tradition.Mode mode = random.nextBoolean() ? Tradition.Mode.AEOLIAN : Tradition.Mode.DORIAN;
		int key = 45 + random.nextInt(6);
		double beat = (evening ? 0.34 : 0.27) + 0.03 * random.nextDouble(), time = 0.3;
		int[][] patterns = {{0, 1, 2, 3, 2, 1, 2, 3}, {0, 2, 1, 3, 4, 3, 2, 1}, {0, 1, 3, 2, 4, 2, 3, 1}, {0, 2, 3, 4, 3, 2, 1, 2}};
		int[] pattern = patterns[random.nextInt(patterns.length)];
		int[] first = JOURNEYS[random.nextInt(JOURNEYS.length)], second = JOURNEYS[random.nextInt(JOURNEYS.length)];
		int[] theme = theme(random), answer = theme(random);
		int rounds = evening ? 4 : 5;
		for (int round = 0; round < rounds; round++) {
			boolean other = round == 2 || round == 3 && !evening;
			int[] chords = other ? second : first, sung = other ? answer : theme;
			for (int m = 0; m < chords.length; m++) {
				int chord = chords[m], low = chord >= 4 ? chord - 7 : chord;
				int[] steps = {low, low + 4, low + 7, low + 9, low + 11};
				// It breathes at the end of each round.
				double slow = m == chords.length - 1 ? 1.12 : 1, start = time;
				for (int i = 0; i < 8; i++) {
					if (i > 0 && random.nextInt(evening ? 4 : 9) == 0) {
						time += beat * slow;
						continue;
					}
					double force = (i == 0 ? 0.55 : i == 4 ? 0.4 : 0.32) * (0.85 + 0.3 * random.nextDouble());
					notes.add(new Note(Voice.LUTE, time + 0.02 * random.nextDouble(), beat * 5, key + mode.at(steps[pattern[i]]), force, -0.15 + 0.08 * pattern[i]));
					time += beat * slow;
				}
				if (round > 0 && round < rounds - 1) sing(notes, random, mode, key, start, beat, chord, sung, m, evening);
			}
		}
		for (int i = 0; i < 4; i++) notes.add(new Note(Voice.LUTE, time + i * 0.09, 4, key + mode.at(new int[] {0, 4, 7, 9}[i]), 0.5, 0.1 * i - 0.15));
		return new Piece(notes, time + 5, Piece.Room.HALL, false);
	}

	/** For each measure, how far above its chord the tune is, or -1 where it is silent. Two notes to a measure. */
	private static int[] theme(Random random) {
		int[] theme = new int[16];
		int[] parts = {0, 2, 4, 7};
		for (int i = 0; i < 16; i++) theme[i] = i >= 8 && i < 12 ? theme[i - 8] : i % 2 == 1 && random.nextInt(3) == 0 ? -1 : parts[random.nextInt(parts.length)];
		theme[7] = -1;
		return theme;
	}

	private static void sing(List<Note> notes, Random random, Tradition.Mode mode, int key, double start, double beat, int chord, int[] theme, int m, boolean evening) {
		for (int half = 0; half < 2; half++) {
			int part = theme[m * 2 + half];
			if (part < 0) continue;
			int step = (chord >= 4 ? chord - 7 : chord) + part;
			double at = start + half * 4 * beat;
			Voice voice = evening ? Voice.FLUTE : Voice.HARP;
			double length = beat * (half == 1 || theme[m * 2 + 1] < 0 ? 3.6 : 3.9);
			notes.add(new Note(voice, at, length, key + 24 + mode.at(step), evening ? 0.3 : 0.55, 0.35));
			// A step on the way, now and then.
			if (random.nextInt(3) == 0) notes.add(new Note(voice, at + 3 * beat, beat * 0.9, key + 24 + mode.at(step + 1), evening ? 0.22 : 0.4, 0.35));
		}
	}

	private static Piece halls(Random random) {
		List<Note> notes = new ArrayList<>();
		Tradition.Mode mode = random.nextBoolean() ? Tradition.Mode.AEOLIAN : Tradition.Mode.DORIAN;
		int key = 38 + random.nextInt(5);
		double measure = 4.2 + 0.5 * random.nextDouble(), time = 0.4;
		int[] chords = JOURNEYS[random.nextInt(JOURNEYS.length)];
		for (int round = 0; round < 2; round++) {
			for (int m = 0; m < chords.length; m++, time += measure) {
				int chord = chords[m] >= 4 ? chords[m] - 7 : chords[m];
				notes.add(new Note(Voice.CHOIR, time, measure * 0.96, key + mode.at(chord), 0.6, -0.2));
				notes.add(new Note(Voice.CHOIR, time + 0.1, measure * 0.92, key + mode.at(chord + 4), 0.42, 0.3));
				if (round == 1 || m >= 4) {
					int up = key + 12 + mode.at(chord + new int[] {2, 4, 7}[random.nextInt(3)]);
					notes.add(new Note(Voice.CHOIR, time + 0.2, measure * 0.5, up, 0.4, 0));
					notes.add(new Note(Voice.CHOIR, time + 0.2 + measure * 0.5, measure * 0.42, up + (random.nextBoolean() ? 2 : 0) - (mode.at(chord) - mode.at(chord)), 0.36, 0));
				}
				notes.add(new Note(Voice.WAR_DRUM, time, 0.4, 31, 0.55, 0));
				if (m % 2 == 1) notes.add(new Note(Voice.WAR_DRUM, time + measure * 0.75, 0.4, 36, 0.3, 0.2));
				for (int i = 0; i < 4; i++) {
					if (random.nextInt(4) == 0) continue;
					notes.add(new Note(Voice.LUTE, time + measure * (0.25 * i + 0.125), 3, key + 12 + mode.at(chord + new int[] {0, 4, 7, 9}[random.nextInt(4)]), 0.4, 0.4 - 0.2 * i));
				}
			}
		}
		return new Piece(notes, time + 4, Piece.Room.CAVERN, false);
	}

	private static Piece caverns(Random random) {
		List<Note> notes = new ArrayList<>();
		int key = 38 + random.nextInt(5);
		int[] pitches = {0, 3, 5, 7, 10, 12, 15};
		double time = 0.5;
		for (int phrase = 0; phrase < 9; phrase++) {
			double length = 7 + 3 * random.nextDouble();
			notes.add(new Note(Voice.DRONE, time, length, key + (phrase % 3 == 2 ? -2 : 0), 0.4, -0.3));
			notes.add(new Note(Voice.DRONE, time + 0.8, length - 1.6, key + 7 + (phrase % 3 == 2 ? -2 : 0), 0.25, 0.3));
			int count = 2 + random.nextInt(3), at = random.nextInt(pitches.length);
			double when = time + 1 + random.nextDouble();
			for (int i = 0; i < count; i++) {
				Voice voice = random.nextInt(3) == 0 ? Voice.CHIME : Voice.HARP;
				notes.add(new Note(voice, when, 5, key + (voice == Voice.CHIME ? 36 : 24) + pitches[at], voice == Voice.CHIME ? 0.2 : 0.5, random.nextDouble() * 1.2 - 0.6));
				at = Math.clamp(at + random.nextInt(5) - 2, 0, pitches.length - 1);
				when += 0.7 + 1.1 * random.nextDouble();
			}
			time += length - 0.6;
		}
		return new Piece(notes, time + 5, Piece.Room.CAVERN, false);
	}

	private static Piece underworld(Random random) {
		List<Note> notes = new ArrayList<>();
		int key = 31 + random.nextInt(4);
		int[] pitches = {0, 1, 0, 6, 0, -2, 1, 0};
		double time = 0.3;
		for (int phrase = 0; phrase < 8; phrase++) {
			double length = 8.5 + 2 * random.nextDouble();
			int up = pitches[phrase];
			notes.add(new Note(Voice.DRONE, time, length, key + up, 0.6, -0.2));
			// Two notes so close that they grind against each other.
			notes.add(new Note(Voice.DRONE, time + 1.5, length - 2, key + up + 12.35, 0.3, 0.4));
			notes.add(new Note(Voice.CHOIR, time + 2, length - 3.5, key + 12 + up + (random.nextBoolean() ? 1 : 6), 0.4, 0));
			if (phrase % 3 == 1) notes.add(new Note(Voice.WAR_HORN, time + 3, 2.8, key + 12 + up, 0.4, 0.6 - 1.2 * random.nextInt(2)));
			for (double beat = 0; beat < length - 1; beat += 2.4) {
				notes.add(new Note(Voice.WAR_DRUM, time + beat, 0.4, 28, 0.5, 0));
				notes.add(new Note(Voice.WAR_DRUM, time + beat + 0.34, 0.4, 27, 0.32, 0));
			}
			time += length - 0.8;
		}
		return new Piece(notes, time + 4, Piece.Room.CAVERN, false);
	}
}
