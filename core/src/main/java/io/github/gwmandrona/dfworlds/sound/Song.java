package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes songs the way people always have: a first tune of eight measures and a second one that answers it, each said again.
 * Nobody ever wrote any of them down, but the same people sing the same song the same way every time.
 */
public final class Song {
	private static final int MEASURES = 8;
	private static final int INTRO = 2;
	/** A tune stays within these steps of its key. */
	private static final int LOWEST = -3, HIGHEST = 9;
	/** Tunes in a key from here on are sung high. The others belong to deep voices. */
	private static final int HIGH = 54;

	/** @param at in eighths from the start of the tune */
	private record Tone(int at, int length, int step, boolean strong) {}

	private final Tradition people;
	private final Random random;
	private final List<Note> notes = new ArrayList<>();

	private Song(Tradition people, Random random) {
		this.people = people;
		this.random = random;
	}

	/** @param number each one gives another song */
	public static Piece of(Tradition people, long number) {
		return new Song(people, new Random(people.seed() ^ number * 0xBF58476D1CE4E5B9L)).write();
	}

	private Piece write() {
		Tradition.Mode mode = people.mode();
		int[] firstChords = mode.first[random.nextInt(mode.first.length)], secondChords = mode.second[random.nextInt(mode.second.length)];
		List<Tone> first = tune(firstChords, 1), second = tune(secondChords, 5);
		int eighths = people.meter().eighths;
		accompany(new int[INTRO], 0, 0.8, false);
		int at = INTRO * eighths;
		// The first tune alone, then together, then its answer, and home again.
		int[] order = people.meter() == Tradition.Meter.WALTZ ? new int[] {0, 1, 0} : new int[] {0, 0, 1, 1, 0};
		for (int part = 0; part < order.length; part++) {
			boolean answer = order[part] == 1, last = part == order.length - 1, full = part > 0;
			List<Tone> tones = answer ? second : first;
			accompany(answer ? secondChords : firstChords, at, full ? 1 : 0.85, full);
			lead(people.lead().getFirst(), tones, at, full && !last ? 0.72 : 0.85, -0.25, part > 1);
			if (full && (part != 2 || order.length == 3)) lead(people.lead().getLast(), tones, at, 0.62, 0.35, false);
			at += MEASURES * eighths;
		}
		double end = time(at);
		for (int i = 0; i < 4; i++) add(people.chords() == Voice.DRONE ? Voice.WAR_DRUM : people.chords(), end + i * 0.045, 2.2, chordPitch(0, i), 0.75, 0.1 * i - 0.2);
		add(people.lead().getFirst(), end, 1.6, people.key() + 12 * octave(people.lead().getFirst()), 0.7, 0);
		return new Piece(notes, end + 3.4, Piece.Room.TAVERN, false);
	}

	// --- The tune ----------------------------------------------------------------------------------------------------

	/** @param middle the step it moves around. An answer lies higher. */
	private List<Tone> tune(int[] chords, int middle) {
		Tradition.Meter meter = people.meter();
		int[] opening = rhythm(), moving = rhythm(), turning = rhythm();
		List<Tone> tones = new ArrayList<>();
		int[][] shapes = new int[MEASURES][];
		int before = middle;
		for (int m = 0; m < MEASURES; m++) {
			boolean close = m == MEASURES - 1, rest = m == MEASURES / 2 - 1;
			int[] rhythm = close ? new int[] {meter.eighths} : rest ? ending() : switch (m % 4) {
				case 0 -> opening;
				case 1 -> moving;
				default -> m > 4 ? turning : opening;
			};
			// The second half begins like the first, so that the ear has something to hold on to.
			boolean again = m == 4 || m == 5 && chords[5] == chords[1];
			int[] steps = again ? shapes[m - 4] : close ? new int[] {before > 4 ? 7 : 0} : steps(rhythm, chords[m], middle + rise(m), before, rest);
			shapes[m] = steps;
			for (int i = 0, at = m * meter.eighths; i < rhythm.length; at += rhythm[i++]) tones.add(new Tone(at, rhythm[i], steps[i], isStrong(at)));
			before = steps[steps.length - 1];
		}
		// The last step home is a small one.
		for (int i = tones.size() - 2; i >= 0 && tones.get(i).at >= (MEASURES - 1) * meter.eighths - 1; i--) {
			Tone t = tones.get(i);
			int home = tones.getLast().step;
			tones.set(i, new Tone(t.at, t.length, t.step > home ? home + 1 : home - 1, t.strong));
		}
		return tones;
	}

	/** Up towards the middle of each half, and down again. */
	private static int rise(int measure) {
		return new int[] {0, 1, 2, 1, 0, 1, 1, -1}[measure];
	}

	private int[] rhythm() {
		int[][] all = people.meter().rhythms;
		return all[random.nextInt(all.length)];
	}

	private int[] ending() {
		return switch (people.meter()) {
			case REEL -> new int[] {2, 2, 4};
			case JIG -> new int[] {2, 1, 3};
			case WALTZ -> new int[] {2, 4};
		};
	}

	private boolean isStrong(int at) {
		for (int strong : people.meter().strong) if (at % people.meter().eighths == strong) return true;
		return false;
	}

	/** Notes of the chord where the measure leans, and small steps between them. */
	private int[] steps(int[] rhythm, int chord, int around, int before, boolean rest) {
		int[] steps = new int[rhythm.length];
		boolean[] fixed = new boolean[rhythm.length];
		int last = before;
		for (int i = 0, at = 0; i < rhythm.length; at += rhythm[i++]) {
			if (!isStrong(at) && !(rest && i == rhythm.length - 1)) continue;
			// Leaps are rare, but a tune without any goes nowhere.
			int wish = (int) Math.round(last * 0.45 + around * 0.55 + (random.nextDouble() - 0.5) * 4);
			steps[i] = nearest(chord, wish, last);
			fixed[i] = true;
			last = steps[i];
		}
		for (int i = 0; i < steps.length; i++) {
			if (fixed[i]) continue;
			int next = i + 1;
			while (next < steps.length && !fixed[next]) next++;
			int from = i == 0 ? before : steps[i - 1], to = next < steps.length ? steps[next] : from + (random.nextBoolean() ? 1 : -1) * (next - i);
			int way = to - from, left = next - i + 1;
			steps[i] = way == 0 ? from + (random.nextInt(3) == 0 ? -1 : 1) : from + (Math.abs(way) < left ? Integer.signum(way) * (i % 2 == 0 ? 1 : 2) : Math.round((float) way / left));
		}
		for (int i = 0; i < steps.length; i++) steps[i] = Math.clamp(sweet(steps[i]), LOWEST, HIGHEST);
		return steps;
	}

	private static int nearest(int chord, int wish, int last) {
		int best = wish, distance = 99;
		for (int step = LOWEST; step <= HIGHEST; step++) {
			int part = Math.floorMod(step - chord, 7);
			if (part != 0 && part != 2 && part != 4) continue;
			int far = 2 * Math.abs(step - wish) + (step == last ? 1 : 0);
			if (far < distance) {
				distance = far;
				best = step;
			}
		}
		return best;
	}

	/** Elves leave out the two steps that pull the hardest. */
	private int sweet(int step) {
		int part = Math.floorMod(step, 7);
		return people.people() == Tradition.People.ELF && (part == 3 || part == 6) ? step - 1 : step;
	}

	// --- Those who play it -------------------------------------------------------------------------------------------

	private int octave(Voice voice) {
		return switch (voice) {
			case CHOIR, WAR_HORN -> 0;
			case FLUTE -> people.key() >= HIGH ? 1 : 2;
			case HARP -> 0;
			default -> people.key() >= HIGH ? 0 : 1;
		};
	}

	private void lead(Voice voice, List<Tone> tones, int from, double force, double pan, boolean ornaments) {
		boolean held = voice != Voice.LUTE && voice != Voice.HARP;
		int up = people.key() + 12 * octave(voice);
		for (Tone tone : tones) {
			double start = time(from + tone.at), length = tone.length * people.beat();
			double loud = force * (tone.strong ? 1 : 0.8) * (0.92 + 0.16 * random.nextDouble());
			int pitch = up + people.mode().at(tone.step);
			if (ornaments && tone.length >= 2 && random.nextInt(4) == 0) {
				add(voice, start - 0.05, 0.06, up + people.mode().at(tone.step + 1), loud * 0.6, pan);
			}
			add(voice, start, held ? length * 0.88 : length + 0.25, pitch, loud, pan);
		}
	}

	private int chordPitch(int chord, int part) {
		int base = people.key() >= HIGH ? people.key() - 12 : people.key();
		// Root, fifth, octave and the third above it. A third further down would be mud.
		int[] steps = {chord, chord + 4, chord + 7, chord + 9};
		int low = base + people.mode().at(steps[part]);
		return chord >= 4 ? low - 12 : low;
	}

	private void accompany(int[] chords, int from, double force, boolean full) {
		int eighths = people.meter().eighths;
		for (int m = 0; m < chords.length; m++) {
			int at = from + m * eighths, chord = chords[m];
			if (people.chords() == Voice.DRONE) {
				add(Voice.DRONE, time(at), eighths * people.beat() * 1.02, chordPitch(chord, 0), 0.5 * force, 0);
				add(Voice.DRONE, time(at), eighths * people.beat() * 1.02, chordPitch(chord, 1), 0.35 * force, 0.2);
			} else {
				int[] pattern = switch (people.meter()) {
					case REEL -> new int[] {0, -1, 2, 3, 1, -1, 2, 3};
					case JIG -> new int[] {0, -1, 2, 1, -1, 3};
					case WALTZ -> new int[] {0, 1, 2, 3, 2, 1};
				};
				for (int i = 0; i < eighths; i++) {
					if (pattern[i] >= 0) add(people.chords(), time(at + i), people.beat() * 2.4, chordPitch(chord, pattern[i]), force * (i == 0 ? 0.6 : 0.4), 0.3);
				}
			}
			if (people.hums() && full && people.people() == Tradition.People.DWARF && m % 2 == 0) {
				add(Voice.CHOIR, time(at), eighths * 2 * people.beat() * 0.94, people.key() - 12 + people.mode().at(chord >= 4 ? chord - 7 : chord), 0.45, -0.1);
			}
			beat(at, force, full, m);
		}
	}

	private void beat(int at, double force, boolean full, int measure) {
		int eighths = people.meter().eighths;
		switch (people.people()) {
			case DWARF -> {
				drum(at, 38, 0.6 * force);
				if (full) drum(at + eighths / 2, 43, 0.4 * force);
				if (full && measure % 4 == 3) drum(at + eighths - 1, 43, 0.35 * force);
			}
			case HUMAN -> {
				if (!full) return;
				for (int i = 0; i < eighths; i++) {
					boolean strong = isStrong(at + i);
					if (strong || i % 2 == eighths / 2 % 2 || random.nextInt(3) == 0) drum(at + i, strong ? 47 : 52, (strong ? 0.5 : 0.22) * force);
				}
				add(Voice.JINGLE, time(at + eighths / 2), 0.1, 60, 0.3 * force, 0.4);
			}
			case ELF -> {
				if (measure % 2 == 0) add(Voice.CHIME, time(at), 1, people.key() + 24 + people.mode().at(full ? 4 : 0), 0.16, -0.5);
			}
			case GOBLIN -> {
				drum(at, 36, 0.8 * force);
				drum(at + 3, 41, 0.45 * force);
				drum(at + eighths / 2 + 1, 36, 0.6 * force);
				if (full) drum(at + eighths - 1, 43, 0.4 * force);
			}
		}
	}

	private void drum(int at, double pitch, double force) {
		add(people.drum(), time(at), 0.2, pitch, force, -0.05);
	}

	// --- Time --------------------------------------------------------------------------------------------------------

	/** Between two eighths, the first one lasts a little longer. */
	private double time(int eighth) {
		double lilt = people.meter() == Tradition.Meter.JIG ? 0 : Math.floorMod(eighth, 2) == 1 ? 0.09 : 0;
		return 0.05 + (eighth + lilt) * people.beat();
	}

	/** Nobody is exactly on time. */
	private void add(Voice voice, double start, double length, double pitch, double force, double pan) {
		notes.add(new Note(voice, Math.max(0, start + (random.nextDouble() - 0.5) * 0.012), length, pitch, Math.min(1, force), pan));
	}
}
