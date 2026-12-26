package io.github.gwmandrona.dfworlds.sound;

import java.util.Locale;
import java.util.Random;

/**
 * How one people makes music. The race decides on the kind of music, and each civilization has its own way with it,
 * so its songs and horns can be told from those of others.
 *
 * @param key  the pitch its songs come home to, in the octave above middle C
 * @param beat seconds for one beat. All of them are slow.
 * @param lead who plays the tune
 */
public record Tradition(People people, Mode mode, int key, double beat, Voice lead, long seed) {
	public enum People {
		DWARF, HUMAN, ELF, GOBLIN;

		/** @param race as in the export, such as "DWARF". Peoples without music of their own play like humans. */
		public static People of(String race) {
			String name = race == null ? "" : race.toUpperCase(Locale.ROOT);
			for (People people : values()) if (name.startsWith(people.name())) return people;
			return HUMAN;
		}
	}

	/** Which half steps music uses, the five steps that are good for any tune, and chords that lead into each other. */
	public enum Mode {
		IONIAN(new int[] {0, 2, 4, 5, 7, 9, 11}, new int[] {0, 1, 2, 4, 5}, new int[][] {{0, 5, 3, 4}, {3, 0, 5, 4}, {0, 2, 3, 3}, {5, 3, 0, 4}, {3, 4, 5, 0}}),
		LYDIAN(new int[] {0, 2, 4, 6, 7, 9, 11}, new int[] {0, 1, 2, 4, 5}, new int[][] {{0, 1, 0, 1}, {0, 4, 1, 5}, {5, 1, 0, 4}, {0, 5, 1, 4}}),
		MIXOLYDIAN(new int[] {0, 2, 4, 5, 7, 9, 10}, new int[] {0, 1, 2, 4, 5}, new int[][] {{0, 6, 3, 0}, {0, 4, 6, 3}, {3, 0, 6, 3}}),
		DORIAN(new int[] {0, 2, 3, 5, 7, 9, 10}, new int[] {0, 2, 3, 4, 6}, new int[][] {{0, 3, 0, 3}, {0, 6, 3, 0}, {0, 2, 3, 6}, {0, 4, 6, 3}}),
		AEOLIAN(new int[] {0, 2, 3, 5, 7, 8, 10}, new int[] {0, 2, 3, 4, 6}, new int[][] {{0, 5, 2, 6}, {0, 3, 5, 6}, {5, 6, 0, 2}, {0, 2, 5, 3}}),
		PHRYGIAN(new int[] {0, 1, 3, 5, 7, 8, 10}, new int[] {0, 2, 3, 4, 6}, new int[][] {{0, 1, 0, 6}, {0, 5, 1, 0}, {0, 3, 1, 0}});

		final int[] steps, sweet;
		final int[][] roads;

		Mode(int[] steps, int[] sweet, int[][] roads) {
			this.steps = steps;
			this.sweet = sweet;
			this.roads = roads;
		}

		/** Half steps above the key, for any step below or above it. */
		public int at(int step) {
			return steps[Math.floorMod(step, 7)] + 12 * Math.floorDiv(step, 7);
		}
	}

	/** @param civilization any number that tells this civilization from others */
	public static Tradition of(String race, long civilization) {
		People people = People.of(race);
		long seed = civilization * 0x9E3779B97F4A7C15L + people.ordinal() * 0xD1342543DE82EF95L;
		Random random = new Random(seed);
		int key = 60 + random.nextInt(12);
		double slow = random.nextDouble();
		return switch (people) {
			case DWARF -> new Tradition(people, pick(random, Mode.DORIAN, Mode.AEOLIAN), key, 0.78 + 0.08 * slow, Voice.KEYS, seed);
			case HUMAN -> new Tradition(people, pick(random, Mode.IONIAN, Mode.MIXOLYDIAN, Mode.DORIAN), key, 0.7 + 0.08 * slow, Voice.PIANO, seed);
			case ELF -> new Tradition(people, pick(random, Mode.LYDIAN, Mode.IONIAN), key, 0.86 + 0.1 * slow, Voice.GLASS, seed);
			case GOBLIN -> new Tradition(people, pick(random, Mode.PHRYGIAN, Mode.AEOLIAN), key, 0.72 + 0.08 * slow, Voice.KEYS, seed);
		};
	}

	@SafeVarargs
	private static <T> T pick(Random random, T... choices) {
		return choices[random.nextInt(choices.length)];
	}
}
