package io.github.gwmandrona.dfworlds.sound;

import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * How one people makes music. The race decides on the kind of music, and each civilization has its own way with it,
 * so its songs and horns can be told from those of others.
 *
 * @param key  the pitch its tunes come home to
 * @param beat seconds for an eighth note
 * @param lead who plays the tune. The second one joins in later.
 */
public record Tradition(People people, Mode mode, Meter meter, int key, double beat, List<Voice> lead, Voice chords, Voice drum, boolean hums, long seed) {
	public enum People {
		DWARF, HUMAN, ELF, GOBLIN;

		/** @param race as in the export, such as "DWARF". Peoples without music of their own play like humans. */
		public static People of(String race) {
			String name = race == null ? "" : race.toUpperCase(Locale.ROOT);
			for (People people : values()) if (name.startsWith(people.name())) return people;
			return HUMAN;
		}
	}

	/** Which half steps a tune uses, and chords that go well with them: one for each measure, by the step they stand on. */
	public enum Mode {
		DORIAN(new int[] {0, 2, 3, 5, 7, 9, 10}, new int[][] {{0, 0, 6, 6, 0, 0, 6, 0}, {0, 6, 0, 3, 0, 6, 6, 0}, {0, 0, 3, 3, 0, 0, 6, 0}},
			new int[][] {{2, 6, 0, 0, 2, 6, 6, 0}, {3, 3, 0, 0, 3, 6, 6, 0}, {2, 2, 6, 6, 0, 3, 6, 0}}),
		AEOLIAN(new int[] {0, 2, 3, 5, 7, 8, 10}, new int[][] {{0, 5, 6, 0, 0, 5, 6, 0}, {0, 0, 5, 6, 0, 0, 6, 0}, {0, 3, 0, 6, 0, 3, 6, 0}},
			new int[][] {{2, 6, 5, 6, 2, 6, 6, 0}, {5, 6, 0, 0, 5, 6, 6, 0}, {3, 0, 5, 6, 3, 0, 6, 0}}),
		MIXOLYDIAN(new int[] {0, 2, 4, 5, 7, 9, 10}, new int[][] {{0, 0, 6, 6, 0, 0, 6, 0}, {0, 3, 0, 6, 0, 3, 6, 0}, {0, 6, 3, 0, 0, 6, 3, 0}},
			new int[][] {{3, 3, 0, 0, 6, 6, 3, 0}, {6, 3, 0, 0, 6, 3, 6, 0}, {0, 6, 0, 3, 0, 6, 6, 0}}),
		IONIAN(new int[] {0, 2, 4, 5, 7, 9, 11}, new int[][] {{0, 0, 3, 4, 0, 0, 4, 0}, {0, 3, 0, 4, 0, 3, 4, 0}, {0, 5, 3, 4, 0, 5, 4, 0}},
			new int[][] {{3, 0, 3, 4, 3, 0, 4, 0}, {4, 4, 0, 0, 3, 0, 4, 0}, {5, 3, 0, 4, 5, 3, 4, 0}}),
		PHRYGIAN(new int[] {0, 1, 3, 5, 7, 8, 10}, new int[][] {{0, 0, 1, 0, 0, 0, 1, 0}, {0, 1, 0, 6, 0, 1, 6, 0}},
			new int[][] {{5, 5, 1, 1, 0, 0, 1, 0}, {3, 3, 0, 0, 1, 1, 6, 0}});

		final int[] steps;
		final int[][] first, second;

		Mode(int[] steps, int[][] first, int[][] second) {
			this.steps = steps;
			this.first = first;
			this.second = second;
		}

		/** Half steps above the key, for any step below or above it. */
		public int at(int step) {
			return steps[Math.floorMod(step, 7)] + 12 * Math.floorDiv(step, 7);
		}
	}

	/** How many eighths a measure has, and which of them carry it. */
	public enum Meter {
		REEL(8, new int[] {0, 4}, new int[][] {{2, 2, 2, 2}, {3, 1, 2, 2}, {2, 1, 1, 2, 2}, {2, 2, 2, 1, 1}, {3, 1, 4}, {2, 2, 4}, {2, 1, 1, 4}}),
		JIG(6, new int[] {0, 3}, new int[][] {{2, 1, 2, 1}, {3, 2, 1}, {1, 1, 1, 2, 1}, {2, 1, 1, 1, 1}, {2, 1, 3}, {1, 1, 1, 3}}),
		WALTZ(6, new int[] {0, 2, 4}, new int[][] {{4, 2}, {2, 2, 2}, {3, 1, 2}, {2, 1, 1, 2}, {4, 1, 1}, {2, 4}});

		final int eighths;
		final int[] strong;
		final int[][] rhythms;

		Meter(int eighths, int[] strong, int[][] rhythms) {
			this.eighths = eighths;
			this.strong = strong;
			this.rhythms = rhythms;
		}
	}

	/** @param civilization any number that tells this civilization from others */
	public static Tradition of(String race, long civilization) {
		People people = People.of(race);
		long seed = civilization * 0x9E3779B97F4A7C15L + people.ordinal() * 0xD1342543DE82EF95L;
		Random random = new Random(seed);
		double quick = random.nextDouble();
		return switch (people) {
			case DWARF -> new Tradition(people, pick(random, Mode.DORIAN, Mode.AEOLIAN), pick(random, Meter.REEL, Meter.REEL, Meter.JIG), 48 + random.nextInt(5), 0.21 - 0.03 * quick,
				List.of(Voice.LUTE, Voice.CHOIR), Voice.LUTE, Voice.WAR_DRUM, true, seed);
			case HUMAN -> new Tradition(people, pick(random, Mode.MIXOLYDIAN, Mode.IONIAN, Mode.DORIAN), pick(random, Meter.JIG, Meter.REEL), 57 + random.nextInt(5), 0.175 - 0.025 * quick,
				List.of(Voice.LUTE, Voice.FLUTE), Voice.LUTE, Voice.TABOR, false, seed);
			case ELF -> new Tradition(people, pick(random, Mode.IONIAN, Mode.MIXOLYDIAN), Meter.WALTZ, 55 + random.nextInt(6), 0.27 - 0.03 * quick,
				List.of(Voice.FLUTE, Voice.HARP), Voice.HARP, Voice.CHIME, false, seed);
			case GOBLIN -> new Tradition(people, Mode.PHRYGIAN, pick(random, Meter.REEL, Meter.JIG), 50 + random.nextInt(4), 0.18 - 0.03 * quick,
				List.of(Voice.HORN, Voice.WAR_HORN), Voice.DRONE, Voice.WAR_DRUM, true, seed);
		};
	}

	@SafeVarargs
	private static <T> T pick(Random random, T... choices) {
		return choices[random.nextInt(choices.length)];
	}
}
