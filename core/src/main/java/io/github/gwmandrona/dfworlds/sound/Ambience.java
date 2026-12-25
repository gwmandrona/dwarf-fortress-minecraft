package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * What a place sounds like. Those that go on are loops, long enough that nobody notices. The others are heard once,
 * and then not again for a while.
 */
public enum Ambience {
	/** Many people talking at once, and mugs. */
	TAVERN(1),
	/** Fewer people, further apart. */
	MARKET(1),
	/** A few blows on an anvil. */
	SMITH(5, 30, 75),
	/** The bell of a temple, at dawn and at dusk. */
	BELL(3, 90, 90),
	/** Little bells that hang in the trees. */
	CHIMES(5, 45, 110),
	/** Two people who say something to each other in the street. */
	TALK(5, 40, 100),
	/** The drum of a goblin pit. */
	PIT_DRUM(3, 80, 180),
	/** Drops in the dark. */
	DRIPS(5, 25, 70),
	/** Air that comes from somewhere below. */
	DEEP_WIND(4, 60, 150),
	/** Something under the rock. */
	RUMBLE(3, 180, 420);

	/** How many there are of it, so that it is not the same one every time. */
	public final int variants;
	/** Seconds of silence between two of them, or 0 for a loop. */
	public final int shortestPause, longestPause;

	Ambience(int variants) {
		this(variants, 0, 0);
	}

	Ambience(int variants, int shortestPause, int longestPause) {
		this.variants = variants;
		this.shortestPause = shortestPause;
		this.longestPause = longestPause;
	}

	public boolean loops() {
		return longestPause == 0;
	}

	public Piece of(int variant) {
		Random random = new Random(ordinal() * 1009L + variant * 0x9E3779B97F4A7C15L);
		List<Note> notes = new ArrayList<>();
		return switch (this) {
			case TAVERN -> {
				crowd(notes, random, 52, 7);
				for (int i = 0; i < 22; i++) mug(notes, random, random.nextDouble() * 51);
				yield new Piece(notes, 52, Piece.Room.TAVERN, true);
			}
			case MARKET -> {
				crowd(notes, random, 48, 3);
				for (int i = 0; i < 9; i++) notes.add(new Note(Voice.MUG, random.nextDouble() * 47, 0.1, 78 + random.nextInt(8), 0.12, 0));
				yield new Piece(notes, 48, Piece.Room.OPEN, true);
			}
			case SMITH -> {
				int blows = 4 + random.nextInt(4);
				double time = 0.05, beat = 0.52 + 0.12 * random.nextDouble(), pitch = 84 + random.nextInt(4);
				for (int i = 0; i < blows; i++) {
					notes.add(new Note(Voice.ANVIL, time, 0.4, pitch + 0.3 * random.nextDouble(), 0.75 + 0.25 * random.nextDouble(), 0));
					// The hammer bounces on the bare anvil between two blows.
					if (random.nextInt(3) == 0) notes.add(new Note(Voice.ANVIL, time + beat * 0.42, 0.3, pitch + 2, 0.25, 0));
					time += beat * (0.96 + 0.08 * random.nextDouble());
				}
				yield new Piece(notes, time + 1.2, Piece.Room.OPEN, false);
			}
			case BELL -> {
				double pitch = 55 + 3 * variant;
				for (int i = 0; i < 4; i++) notes.add(new Note(Voice.BELL, 0.05 + 2.6 * i, 2, pitch, i == 0 ? 0.7 : 0.85, 0));
				yield new Piece(notes, 15, Piece.Room.HALL, false);
			}
			case CHIMES -> {
				int[] scale = {0, 2, 4, 7, 9, 12, 14};
				double time = 0.05;
				for (int i = 0; i < 5 + random.nextInt(4); i++) {
					notes.add(new Note(Voice.CHIME, time, 1, 84 + scale[random.nextInt(scale.length)], 0.2 + 0.4 * random.nextDouble(), 0));
					time += 0.12 + 0.6 * random.nextDouble() * random.nextDouble();
				}
				yield new Piece(notes, time + 3, Piece.Room.HALL, false);
			}
			case TALK -> {
				double low = 43 + random.nextInt(5), high = 51 + random.nextInt(6), time = 0.05;
				for (int i = 0; i < 3; i++) {
					double length = 0.8 + 1.3 * random.nextDouble();
					notes.add(new Note(Voice.TALKER, time, length, i % 2 == 0 ? low : high, 0.8, 0));
					time += length + 0.15 + 0.4 * random.nextDouble();
				}
				yield new Piece(notes, time + 0.6, Piece.Room.OPEN, false);
			}
			case PIT_DRUM -> {
				double beat = 0.3;
				boolean[] hits = {true, false, false, variant % 2 == 0, true, false, variant > 0, false};
				for (int i = 0; i < 24; i++) if (hits[i % 8]) notes.add(new Note(Voice.WAR_DRUM, 0.05 + i * beat, 0.3, i % 8 == 0 ? 33 : 38, i % 8 == 0 ? 0.9 : 0.55, 0));
				yield new Piece(notes, 24 * beat + 1.5, Piece.Room.HALL, false);
			}
			case DRIPS -> {
				double time = 0.05, pitch = 76 + random.nextInt(9);
				for (int i = 0; i < 2 + random.nextInt(4); i++) {
					notes.add(new Note(Voice.DRIP, time, 0.1, pitch + random.nextInt(4), 0.4 + 0.5 * random.nextDouble(), 0));
					time += 0.35 + 1.4 * random.nextDouble();
				}
				yield new Piece(notes, time + 2.5, Piece.Room.CAVERN, false);
			}
			case DEEP_WIND -> {
				notes.add(new Note(Voice.WIND, 0, 9, 58 + 3 * variant, 0.8, 0));
				notes.add(new Note(Voice.WIND, 2.5, 7, 65 + 3 * variant, 0.35, 0));
				yield new Piece(notes, 11, Piece.Room.CAVERN, false);
			}
			case RUMBLE -> {
				notes.add(new Note(Voice.DRONE, 0.2, 4.5, 26 + variant, 0.7, 0));
				notes.add(new Note(Voice.DRONE, 0.9, 3.5, 32.4 + variant, 0.4, 0));
				notes.add(new Note(Voice.WAR_DRUM, 0.6, 0.4, 25, 0.5, 0));
				notes.add(new Note(Voice.WIND, 0, 6, 45, 0.6, 0));
				yield new Piece(notes, 8, Piece.Room.CAVERN, false);
			}
		};
	}

	/** @param at once, on average */
	private static void crowd(List<Note> notes, Random random, double seconds, int at) {
		for (int person = 0; person < at * 2; person++) {
			// Everybody has a voice of their own, and is silent half of the time.
			double pitch = random.nextInt(3) == 0 ? 54 + random.nextInt(6) : 42 + random.nextInt(8), far = 0.25 + 0.75 * random.nextDouble() * random.nextDouble();
			for (double time = random.nextDouble() * 3; time < seconds; ) {
				double length = 0.7 + 2.2 * random.nextDouble();
				notes.add(new Note(Voice.TALKER, time, length, pitch + random.nextDouble(), far, 0));
				time += length + 0.5 + 3 * random.nextDouble();
			}
		}
	}

	private static void mug(List<Note> notes, Random random, double time) {
		double pitch = 80 + random.nextInt(10), force = 0.12 + 0.25 * random.nextDouble();
		notes.add(new Note(Voice.MUG, time, 0.1, pitch, force, 0));
		if (random.nextBoolean()) notes.add(new Note(Voice.MUG, time + 0.05, 0.1, pitch + 3, force * 0.8, 0));
	}
}
