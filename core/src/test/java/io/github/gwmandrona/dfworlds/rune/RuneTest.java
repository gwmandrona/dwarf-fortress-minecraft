package io.github.gwmandrona.dfworlds.rune;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The runes of many worlds: they differ, they keep their rules, and somebody who reads enough stones can read them all. */
class RuneTest {
	private static final List<Script> WORLDS = IntStream.range(0, 80).mapToObj(i -> new Script("The World of Number " + i)).toList();

	private static Reading read(Script script, Sense... senses) { return Reading.of(script, script.signs(senses)); }

	@Test
	void worldsDifferButKeepTheRules() {
		Set<Integer> fires = new HashSet<>();
		Set<Boolean> directions = new HashSet<>();
		Set<Sense> foesOfFire = new HashSet<>();
		for (Script script : WORLDS) {
			fires.add(script.sign(Sense.FIRE));
			directions.add(script.outwardFirst());
			foesOfFire.add(script.foe(Sense.FIRE));
			Set<Integer> signs = new HashSet<>();
			for (Sense sense : Sense.values()) {
				assertEquals(sense, script.sense(script.sign(sense)));
				assertTrue(signs.add(script.sign(sense)));
				assertEquals(Script.staveOf(script.sign(Sense.of(sense.kind()).getFirst())), Script.staveOf(script.sign(sense)), "one stave for each kind");
			}
			for (Sense power : Sense.of(Sense.Kind.POWER)) {
				assertNotEquals(power, script.foe(power));
				assertEquals(power, script.foe(script.foe(power)));
				assertEquals(Sense.Kind.PRICE, script.toll(power).kind());
			}
			assertEquals(Script.SIGNS, IntStream.range(0, Script.SIGNS).mapToObj(script::name).distinct().count());
		}
		assertTrue(fires.size() > 18 && directions.size() == 2 && foesOfFire.size() == 7);
	}

	/** Saves count on this. If it fails, everything that players carved has changed its meaning. */
	@Test
	void aWorldNeverChanges() {
		Script script = new Script("The Realms of Soul");
		assertEquals("[14, 12, 10, 13, 11, 15, 9, 8, 19, 23, 21, 18, 16, 22, 2, 3, 5, 0, 4, 7] true Vel SHADOW HUNGER", script.signs(Sense.values()) + " " + script.outwardFirst() + " " + script.name(0) + " " + script.foe(Sense.FIRE) + " " + script.toll(Sense.FIRE));
	}

	@Test
	void orderDecides() {
		for (Script script : WORLDS) {
			Reading before = read(script, Sense.LIFE, Sense.STRIKE, Sense.BLOOD), after = read(script, Sense.STRIKE, Sense.LIFE, Sense.BLOOD);
			assertEquals(script.outwardFirst(), !before.phrases().getFirst().out().isEmpty());
			assertEquals(script.outwardFirst(), !after.phrases().getFirst().in().isEmpty());
			// A price does not come between a power and its moment.
			assertEquals(before, read(script, Sense.LIFE, Sense.BLOOD, Sense.STRIKE));
			Reading both = read(script, Sense.LIFE, Sense.STRIKE, script.foe(Sense.LIFE));
			assertFalse(both.bursts(), "a moment stands between them");
			assertEquals(1, both.phrases().getFirst().out().size());
			assertEquals(1, both.phrases().getFirst().in().size());
			assertTrue(read(script, Sense.LIFE, script.foe(Sense.LIFE), Sense.STRIKE).bursts());
			assertTrue(read(script, Sense.LIFE, Sense.BLOOD).isSilent() && read(script, Sense.STRIKE, Sense.BLOOD).isSilent());
		}
	}

	@Test
	void pricesMakeItStronger() {
		Script script = WORLDS.getFirst();
		Reading free = read(script, Sense.FIRE, Sense.STRIKE), paid = read(script, Sense.FIRE, Sense.STRIKE, Sense.BLOOD), dear = read(script, Sense.FIRE, Sense.STRIKE, Sense.BLOOD, Sense.PATIENCE), twice = read(script, Sense.FIRE, Sense.FIRE, Sense.STRIKE);
		assertEquals(List.of(script.toll(Sense.FIRE)), free.prices());
		assertFalse(free.offered());
		double one = force(free), two = force(paid), three = force(dear);
		assertTrue(one == 1 && two == 1.5 && three == 2.25 && force(twice) == 1.5, one + " " + two + " " + three);
		assertEquals(18, dear.rest(dear.phrases().getFirst()));
	}

	private static double force(Reading reading) {
		Reading.Phrase phrase = reading.phrases().getFirst();
		return phrase.out().isEmpty() ? phrase.in().getFirst().force() : phrase.out().getFirst().force();
	}

	@Test
	void greatWords() {
		for (Great word : Great.values()) {
			int worlds = 0;
			for (Script script : WORLDS) {
				for (Sense a : Sense.of(Sense.Kind.POWER)) for (Sense b : Sense.of(Sense.Kind.POWER)) {
					if (Great.of(a, b) != word || a.ordinal() > b.ordinal()) continue;
					Reading reading = read(script, a, b, Sense.STILLNESS, Sense.HUNGER);
					if (reading.bursts()) continue;
					worlds++;
					assertEquals(word, reading.phrases().getFirst().word().orElseThrow());
					assertEquals(1.5, reading.phrases().getFirst().force(), 1e-9);
				}
			}
			assertTrue(worlds > 40 && worlds < 80, word + " in " + worlds);
		}
	}

	/** What the notes say has to be true at every moment, and in the end nothing may be left open. */
	@Test
	void stonesCanBeDeciphered() {
		int most = 0, all = 0;
		for (Script script : WORLDS) {
			Random random = new Random(script.name(1).hashCode());
			Cipher cipher = new Cipher(script);
			int stones = 0;
			while (cipher.count() < Sense.values().length) {
				assertTrue(++stones < 200, "nobody can solve this");
				cipher.add(Inscriptions.lonely(script, random));
				for (Sense sense : Sense.values()) assertTrue(cipher.candidates(script.sign(sense)).contains(sense), "the notes lie about " + sense);
			}
			all += stones;
			most = Math.max(most, stones);
		}
		assertTrue(all / WORLDS.size() > 8 && most < 80, all / WORLDS.size() + " on average, " + most + " at most");
	}

	@Test
	void readingAloudProvesAGuess() {
		Script script = WORLDS.get(3);
		Cipher cipher = new Cipher(script);
		List<Integer> signs = script.signs(Sense.FROST, Sense.WOUND, Sense.RUST);
		cipher.add(new Clue("A stone", signs, List.of(Sense.WOUND), ""));
		assertEquals(Cipher.Answer.UNFINISHED, cipher.readAloud(signs));
		cipher.pencil(signs.get(0), Sense.FROST);
		cipher.pencil(signs.get(1), Sense.WOUND);
		cipher.pencil(signs.get(2), Sense.HUNGER);
		assertEquals(Cipher.Answer.WRONG, cipher.readAloud(signs));
		assertNull(cipher.known(signs.getFirst()));
		cipher.pencil(signs.get(2), Sense.RUST);
		assertEquals(Cipher.Answer.RIGHT, cipher.readAloud(signs));
		assertTrue(cipher.knowsAll(signs));
		// Now it is clear what kind of rune stands on each stave.
		assertTrue(cipher.see(script.signs(Sense.LIFE)));
		assertTrue(cipher.candidates(script.sign(Sense.LIFE)).stream().allMatch(s -> s.kind() == Sense.Kind.POWER));
	}

	@Test
	void watchingTeaches() {
		for (Script script : WORLDS) {
			Cipher cipher = new Cipher(script);
			assertTrue(cipher.watch("Mine", script.signs(Sense.STONE, Sense.LANDING)));
			assertTrue(cipher.knowsDirection() && cipher.knowsToll(Sense.STONE));
			assertEquals(2, cipher.candidates(script.sign(Sense.STONE)).size(), "one of two");
			assertFalse(cipher.watch("Mine", script.signs(Sense.STONE, Sense.LANDING)), "twice the same");
			cipher.watch("Oh", script.signs(Sense.FIRE, script.foe(Sense.FIRE), Sense.STRIKE));
			assertTrue(cipher.knowsFeud(Sense.FIRE) && cipher.knowsFeud(script.foe(Sense.FIRE)));
			assertEquals(cipher.write(), Cipher.read(script, cipher.write()).write(), "saved as something else");
			assertEquals(Sense.STONE, cipher.known(script.sign(Sense.STONE)), "the burst showed which stave carries powers");
		}
	}

	@Test
	void gearIsOfUse() {
		Random random = new Random(5);
		for (Script script : WORLDS) for (int i = 0; i < 20; i++) {
			Reading reading = Reading.of(script, Inscriptions.forGear(script, i % 2 == 0, i % 3 == 0, random));
			assertFalse(reading.bursts() || reading.isSilent());
			assertFalse(reading.describe().isEmpty());
			Clue gate = Inscriptions.gate(script, "Somewhere", random);
			assertTrue(!gate.isWhole() && !Reading.of(script, gate.signs()).isSilent());
		}
	}
}
