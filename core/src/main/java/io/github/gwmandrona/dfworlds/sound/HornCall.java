package io.github.gwmandrona.dfworlds.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** What an army blows. Every civilization has its own call, so you can learn to hear who is coming. */
public enum HornCall {
	/** They attack. */
	ATTACK,
	/** Their army is on the road, or makes ready to leave. */
	MARCH,
	/** They have won. */
	VICTORY;

	/** A horn without valves can only blow these, counted from its key note. */
	private static final double[] NATURAL = {0, 12, 19.02, 24, 27.86, 31.02, 36};

	public Piece of(Tradition people) {
		Random random = new Random(people.seed() ^ 0x5851F42D4C957F2DL);
		boolean goblin = people.people() == Tradition.People.GOBLIN;
		Voice voice = goblin ? Voice.WAR_HORN : Voice.HORN;
		double root = switch (people.people()) {
			case DWARF -> 33 + random.nextInt(3);
			case GOBLIN -> 34 + random.nextInt(4);
			case HUMAN -> 41 + random.nextInt(4);
			case ELF -> 48 + random.nextInt(4);
		};
		// The signature: three to five notes that go up and down the horn.
		int count = 3 + random.nextInt(3), at = 1 + random.nextInt(2);
		int[] steps = new int[count];
		for (int i = 0; i < count; i++) {
			steps[i] = at;
			int next = at + (random.nextInt(3) == 0 ? -1 : 1) * (1 + random.nextInt(2));
			at = Math.clamp(next == at ? at + 1 : next, 1, 5);
			if (at == steps[i]) at = at == 5 ? 3 : at + 1;
		}
		boolean dotted = random.nextBoolean();
		List<Note> notes = new ArrayList<>();
		double time = 0.05;
		int rounds = this == VICTORY ? 2 : 1;
		for (int round = 0; round < rounds; round++) {
			for (int i = 0; i < count; i++) {
				boolean last = i == count - 1;
				double length = switch (this) {
					case ATTACK -> last ? 1.7 : i % 2 == 0 == dotted ? 0.34 : 0.17;
					case MARCH -> last ? 2.2 : 0.62;
					case VICTORY -> last ? round == 1 ? 2 : 0.5 : 0.21;
				};
				int step = steps[i] + (this == VICTORY && round == 1 && last ? 1 : 0);
				double pitch = root + NATURAL[Math.min(step, NATURAL.length - 1)], force = last ? 0.95 : 0.8;
				notes.add(new Note(voice, time, length * 0.95, pitch, force, -0.2));
				// Others join in, never quite together.
				if (people.people() != Tradition.People.ELF) notes.add(new Note(voice, time + 0.03, length * 0.93, pitch + 0.07, force * 0.7, 0.3));
				if (last) notes.add(new Note(voice, time + 0.05, length * 0.9, root + NATURAL[Math.max(1, step - 1)], 0.6, 0.1));
				time += length;
			}
			time += 0.12;
		}
		if (goblin || this == ATTACK && people.people() == Tradition.People.DWARF) {
			notes.add(new Note(Voice.WAR_DRUM, 0.05, 0.3, 33, 0.9, 0));
			notes.add(new Note(Voice.WAR_DRUM, time - (this == VICTORY ? 2 : 1.7) - 0.12, 0.3, 31, 1, 0));
		}
		return new Piece(notes, time + 1.6, Piece.Room.HALL, false);
	}

	/** Drums for as long as a fight goes on. Its end leads back to its beginning. */
	public static Piece drums(Tradition people) {
		Random random = new Random(people.seed() ^ 0x14057B7EF767814FL);
		double beat = 0.2 - 0.02 * random.nextDouble();
		int steps = people.people() == Tradition.People.HUMAN || people.people() == Tradition.People.ELF ? 16 : 12;
		boolean[] low = new boolean[steps], high = new boolean[steps];
		for (int i = 0; i < steps; i++) {
			low[i] = i % (steps / 2) == 0 || random.nextInt(5) == 0;
			high[i] = !low[i] && (i % 2 == 0 ? random.nextInt(3) > 0 : random.nextInt(3) == 0);
		}
		List<Note> notes = new ArrayList<>();
		int measures = 8;
		for (int m = 0; m < measures; m++) {
			boolean turn = m % 4 == 3;
			for (int i = 0; i < steps; i++) {
				double time = (m * steps + i) * beat + 0.012 * random.nextDouble(), force = 0.85 + 0.15 * random.nextDouble();
				if (low[i]) notes.add(new Note(Voice.WAR_DRUM, time, 0.3, 33, (i == 0 ? 1 : 0.8) * force, -0.1));
				if (high[i] || turn && i >= steps - 4) notes.add(new Note(Voice.WAR_DRUM, time, 0.3, turn && i >= steps - 4 ? 43 : 41, 0.5 * force, 0.25));
				if (i % 4 == 2) notes.add(new Note(Voice.TABOR, time, 0.2, 50, 0.3 * force, 0.4));
			}
		}
		return new Piece(notes, measures * steps * beat, Piece.Room.HALL, true);
	}
}
