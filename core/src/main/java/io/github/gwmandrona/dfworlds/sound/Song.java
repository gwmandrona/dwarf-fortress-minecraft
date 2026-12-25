package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes the slow songs that are played in taverns and camps: soft chords, a round bass, a beat that is hardly there and a tune
 * with much room in it. Nobody ever wrote any of them down, but the same people play the same song the same way every time.
 */
public final class Song {
	/** Beats in a measure. Each has one chord. */
	private static final int BEATS = 4;
	private static final int INTRO = 2;
	/** Off the beat, a note comes this much of a beat late. */
	private static final double LILT = 0.08;

	private final Tradition people;
	private final Random random;
	private final Harmony harmony;
	private final List<Note> notes = new ArrayList<>();

	private Song(Tradition people, Random random) {
		this.people = people;
		this.random = random;
		harmony = new Harmony(people.mode(), people.key());
	}

	/** @param number each one gives another song */
	public static Piece of(Tradition people, long number) {
		return new Song(people, new Random(people.seed() ^ number * 0xBF58476D1CE4E5B9L)).write();
	}

	private Piece write() {
		int[] first = harmony.road(random), second = harmony.road(random);
		long tune = Harmony.motif(random), answer = Harmony.motif(random), other = Harmony.motif(random);
		int measure = 0;
		for (; measure < INTRO; measure++) accompany(measure, first[measure], false);
		// The tune, something else, and the tune again.
		for (int part = 0; part < 4; part++) {
			int[] road = part == 2 ? second : first;
			for (int m = 0; m < road.length; m++) accompany(measure + m, road[m], true);
			lead(measure, part == 2 ? other : tune, road[0], road[1]);
			lead(measure + 2, answer, road[2], road[3]);
			measure += road.length;
		}
		double end = time(measure * BEATS);
		for (int pitch : harmony.chord(0, 60)) add(Voice.PAD, end, 2.5, pitch, 0.3, 0);
		add(Voice.KEYS, end, 3, harmony.chord(0, 60)[0], 0.4, 0);
		add(Voice.BASS, end, 3, harmony.bass(0), 0.6, 0);
		return new Piece(notes, end + 5.5, Piece.Room.HALL, false);
	}

	private void lead(int measure, long motif, int first, int second) {
		for (Harmony.Tone tone : harmony.phrase(motif, first, second, people.people() == Tradition.People.ELF ? 69 : 64)) {
			add(people.lead(), time(measure * BEATS + tone.start()), tone.length() * people.beat(), tone.pitch(), 0.4 + 0.08 * random.nextDouble(), 0.15);
		}
	}

	private void accompany(int measure, int chord, boolean full) {
		int at = measure * BEATS;
		double length = BEATS * people.beat();
		int[] pitches = harmony.chord(chord, 58);
		for (int i = 0; i < pitches.length; i++) {
			double side = 0.2 * i - 0.3;
			add(Voice.PAD, time(at), length, pitches[i], 0.22, side);
			// Rolled a little, from the lowest note up.
			add(Voice.KEYS, time(at) + 0.025 * i, 2.2 * people.beat(), pitches[i], 0.3, side);
			if (full && i > 0) add(Voice.KEYS, time(at + 2.5) + 0.02 * i, 1.3 * people.beat(), pitches[i], 0.19, side);
		}
		if (people.people() == Tradition.People.DWARF && full && measure % 2 == 0) add(Voice.CHOIR, time(at), length * 0.95, harmony.bass(chord) + 12, 0.22, -0.2);
		add(Voice.BASS, time(at), 2.3 * people.beat(), harmony.bass(chord), 0.6, 0);
		if (!full) return;
		add(Voice.BASS, time(at + 2.5), 1.3 * people.beat(), harmony.bass(chord), 0.42, 0);
		if (people.people() == Tradition.People.ELF) return;
		boolean goblin = people.people() == Tradition.People.GOBLIN;
		add(Voice.THUMP, time(at), 0.2, 33, goblin ? 0.55 : 0.42, 0);
		add(Voice.THUMP, time(at + 2.5), 0.2, 33, goblin ? 0.4 : 0.28, 0);
		for (int beat = 1; beat < BEATS; beat += 2) add(Voice.BRUSH, time(at + beat), 0.2, 60, 0.4, 0.2);
	}

	private double time(double beat) {
		return 0.05 + (beat + (beat % 1 == 0 ? 0 : LILT)) * people.beat();
	}

	/** Nobody is exactly on time. */
	private void add(Voice voice, double start, double length, double pitch, double force, double pan) {
		notes.add(new Note(voice, Math.max(0, start + (random.nextDouble() - 0.5) * 0.014), length, pitch, force, pan));
	}
}
