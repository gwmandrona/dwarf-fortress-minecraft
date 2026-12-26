package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Calm music that nobody in the world plays, for the player alone: slow chords that melt into each other, and now and then a few
 * notes above them that fade in echoes. It is meant to be forgotten. Every seed gives another piece.
 */
public enum Score {
	/** Under the open sky: wide and bright. */
	WANDERING(4.8, Piece.Room.SKY, Tradition.Mode.LYDIAN, Tradition.Mode.IONIAN),
	/** In towns after dark, and by the fire: warm and close. */
	EVENING(5.4, Piece.Room.SKY, Tradition.Mode.DORIAN, Tradition.Mode.IONIAN),
	/** In the halls below the mountains: deep and grand. */
	HALLS(6.2, Piece.Room.SKY, Tradition.Mode.AEOLIAN, Tradition.Mode.DORIAN),
	/** In the caverns: mostly air, with drops of glass. */
	CAVERNS(7.6, Piece.Room.CAVERN, Tradition.Mode.DORIAN, Tradition.Mode.AEOLIAN),
	/** In the underworld, where nothing means well. */
	UNDERWORLD(8, Piece.Room.CAVERN, Tradition.Mode.PHRYGIAN);

	/** Chords in one round, and beats for each of them. */
	private static final int ROUND = 4, BEATS = 4;
	/** Echoes of a single note: how many beats later, and how loud. */
	private static final double ECHO = 0.75, FAINTER = 0.42;

	/** Seconds for one chord. */
	private final double pace;
	private final Piece.Room room;
	private final Tradition.Mode[] modes;

	Score(double pace, Piece.Room room, Tradition.Mode... modes) {
		this.pace = pace;
		this.room = room;
		this.modes = modes;
	}

	public Piece of(long number) {
		return new Writer(new Random(number * 0x9E3779B97F4A7C15L + ordinal())).write();
	}

	private boolean isDeep() {
		return this == HALLS || this == UNDERWORLD;
	}

	private final class Writer {
		private final Random random;
		private final Harmony harmony;
		private final double chordLength, beat;
		private final List<Note> notes = new ArrayList<>();

		Writer(Random random) {
			this.random = random;
			harmony = new Harmony(modes[random.nextInt(modes.length)], 60 + random.nextInt(12));
			chordLength = pace * (0.95 + 0.1 * random.nextDouble());
			beat = chordLength / BEATS;
		}

		Piece write() {
			int[] first = harmony.road(random), second = harmony.road(random);
			long tune = Harmony.motif(random), answer = Harmony.motif(random);
			// It grows, turns to something else, comes back and thins out again.
			int rounds = pace > 7 ? 4 : 5;
			int chords = 0;
			for (int round = 0; round < rounds; round++) {
				boolean opening = round == 0, closing = round == rounds - 1;
				int[] road = round == 2 ? second : first;
				for (int i = 0; i < ROUND; i++) {
					double at = 0.1 + (chords + i) * chordLength;
					bed(at, road[i], opening && i < 2);
					if (!opening && !closing) ripple(at, road[i]);
				}
				double at = 0.1 + chords * chordLength;
				if (!opening) sing(at, tune, road[0], road[1]);
				if (!opening && !closing) sing(at + 2 * chordLength, answer, road[2], road[3]);
				chords += ROUND;
			}
			double end = 0.1 + chords * chordLength;
			bed(end, 0, false);
			return new Piece(notes, end + chordLength + 5, room, false);
		}

		/** Chords that overlap, so that none of them begins or ends. */
		private void bed(double at, int chord, boolean thin) {
			int[] pitches = harmony.chord(chord, isDeep() ? 53 : 59);
			for (int i = 0; i < pitches.length; i++) {
				if (thin && i == pitches.length - 1) continue;
				notes.add(new Note(Voice.PAD, at + 0.12 * i, chordLength, pitches[i], 0.42, 0.45 * (i % 2 == 0 ? -1 : 1) * (i < 2 ? 0.6 : 1)));
			}
			int low = harmony.bass(chord);
			notes.add(new Note(Voice.PAD, at, chordLength, low + 12, 0.5, 0));
			if (!thin) notes.add(new Note(Voice.BASS, at, chordLength * 0.92, low, isDeep() ? 0.5 : 0.36, 0));
			if (Score.this == HALLS) notes.add(new Note(Voice.CHOIR, at + 0.2, chordLength * 0.9, low + 12, 0.22, 0.2));
			// Far away, like something that breathes.
			if (Score.this == UNDERWORLD) notes.add(new Note(Voice.THUMP, at + beat, 0.3, 28, 0.5, 0));
		}

		/** Single notes of the chord, here and there. */
		private void ripple(double at, int chord) {
			int[] pitches = harmony.chord(chord, isDeep() ? 60 : 66);
			int slots = BEATS * 2, last = -1;
			for (int i = 0; i < slots; i++) {
				if (random.nextInt(slots) >= (Score.this == EVENING || Score.this == WANDERING ? 4 : 2)) continue;
				int which = random.nextInt(pitches.length);
				if (which == last) which = (which + 1) % pitches.length;
				last = which;
				double force = 0.2 + 0.1 * random.nextDouble();
				notes.add(new Note(Voice.KEYS, at + i * beat / 2 + 0.03 * random.nextDouble(), beat * 1.6, pitches[which], force, 0.8 * random.nextDouble() - 0.4));
			}
		}

		/** A few notes above everything else, and their echoes on both sides. */
		private void sing(double at, long motif, int first, int second) {
			boolean glass = Score.this == CAVERNS || Score.this == UNDERWORLD;
			for (Harmony.Tone tone : harmony.phrase(motif, first, second, isDeep() ? 60 : 67)) {
				double start = at + tone.start() * beat + 0.03 * random.nextDouble(), force = 0.32 + 0.08 * random.nextDouble();
				for (int echo = 0; echo < 4; echo++, force *= FAINTER) {
					notes.add(new Note(glass ? Voice.GLASS : Voice.PIANO, start + echo * ECHO * beat, tone.length() * beat, tone.pitch(), force, echo == 0 ? 0 : echo % 2 == 0 ? 0.6 : -0.6));
				}
			}
		}
	}
}
