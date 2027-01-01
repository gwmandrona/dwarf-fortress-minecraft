package io.github.gwmandrona.dfworlds.society;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NatureTest {
	private static final Nature BRAVE = new Nature(90, 50, 50, 50, 50), TIMID = new Nature(5, 50, 50, 50, 50), GRUFF = new Nature(50, 10, 50, 50, 50);

	@Test
	void peopleDifferButStayThemselves() {
		Map<String, Integer> first = new HashMap<>();
		int brave = 0;
		for (int id = 0; id < 1000; id++) {
			Nature nature = Nature.of(id, "HUMAN", "");
			assertEquals(nature, Nature.of(id, "HUMAN", ""));
			first.merge(nature.traits().getFirst(), 1, Integer::sum);
			if (nature.isBrave()) brave++;
			assertTrue(nature.traits().size() <= 2);
			assertFalse(nature.words().isBlank());
		}
		assertEquals(10, first.size(), first.toString());
		assertTrue(first.values().stream().allMatch(n -> n > 30), first.toString());
		assertTrue(brave > 80 && brave < 350, "brave: " + brave);
	}

	@Test
	void liveliesAndTheYoungWalkFaster() {
		Nature slow = new Nature(50, 50, 50, 0, 50), fast = new Nature(50, 50, 50, 100, 50);
		assertTrue(slow.pace(false, false) < fast.pace(false, false));
		assertTrue(fast.pace(true, false) > fast.pace(false, false));
		assertTrue(fast.pace(false, true) < fast.pace(false, false));
	}

	@Test
	void onlyTheBraveStand() {
		assertEquals(Fright.STAND, Fright.of(BRAVE, false, 1, false, 1, true, false));
		assertEquals(Fright.CALL, Fright.of(BRAVE, false, 1, true, 1, true, false));
		assertEquals(Fright.CALL, Fright.of(BRAVE, false, 0.3, false, 1, true, false));
		assertEquals(Fright.HIDE, Fright.of(BRAVE, false, 1, false, 5, false, false));
		assertEquals(Fright.HIDE, Fright.of(TIMID, false, 1, false, 1, true, false));
		assertEquals(Fright.PARENT, Fright.of(BRAVE, true, 1, false, 1, true, true));
		assertEquals(Fright.HIDE, Fright.of(BRAVE, true, 1, false, 1, true, false));
	}

	@Test
	void everythingHasItsTime() {
		Nature nature = new Nature(50, 50, 50, 50, 50);
		Set<Pastime> all = EnumSet.allOf(Pastime.class), day = new HashSet<>(), wet = new HashSet<>();
		for (int luck = 0; luck < 500; luck++) {
			day.add(Pastime.pick(nature, all, 4000, false, luck));
			wet.add(Pastime.pick(nature, all, 4000, true, luck));
			assertEquals(Pastime.INDOORS, Pastime.pick(nature, all, 15_000, false, luck));
			assertEquals(Pastime.INDOORS, Pastime.pick(nature, Set.of(), 4000, false, luck));
		}
		assertEquals(all, day);
		assertTrue(wet.stream().noneMatch(Pastime::isOutside), wet.toString());
	}

	@Test
	void greetingsFollowOpinion() {
		assertEquals(Greeting.Manner.AFRAID, Greeting.manner(BRAVE, 0, -60));
		assertEquals(Greeting.Manner.AFRAID, Greeting.manner(BRAVE, -50, 80));
		assertEquals(Greeting.Manner.FRIEND, Greeting.manner(GRUFF, 40, 0));
		assertEquals(Greeting.Manner.COOL, Greeting.manner(GRUFF, 0, 0));
		assertEquals(Greeting.Manner.POLITE, Greeting.manner(BRAVE, 0, 0));
		assertEquals(Greeting.Manner.WELCOME, Greeting.manner(BRAVE, 0, 70));
		for (Greeting.Manner manner : Greeting.Manner.values()) {
			for (int luck = 0; luck < 12; luck++) assertFalse(Greeting.line(manner, "ELF", BRAVE, "Urist", 3000, luck).contains("%"));
		}
		assertNotEquals(Greeting.line(Greeting.Manner.POLITE, "DWARF", BRAVE, "Urist", 3000, 0), Greeting.line(Greeting.Manner.POLITE, "ELF", BRAVE, "Urist", 3000, 0));
		assertTrue(Greeting.alarm(Fright.CALL, "goblin", 0).contains("Goblin"));
	}
}
