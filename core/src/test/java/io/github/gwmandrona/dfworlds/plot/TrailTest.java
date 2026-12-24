package io.github.gwmandrona.dfworlds.plot;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class TrailTest {
	private static List<Trail.Suspect> town(int people, Random random) {
		List<Trail.Suspect> town = new ArrayList<>();
		for (int i = 0; i < people; i++) {
			Set<Clue> traits = new HashSet<>();
			if (random.nextBoolean()) traits.add(new Clue(Clue.Kind.WORK, "trade" + random.nextInt(4)));
			traits.add(new Clue(Clue.Kind.GOD, "god" + random.nextInt(2)));
			traits.add(new Clue(Clue.Kind.TASTE, "food" + random.nextInt(5)));
			for (int t = random.nextInt(3); t > 0; t--) traits.add(new Clue(Clue.Kind.TIE, "friend" + random.nextInt(people)));
			traits.add(new Clue(Clue.Kind.INITIAL, "" + (char) ('A' + random.nextInt(6))));
			town.add(new Trail.Suspect(100 + i, "Person" + i, traits));
		}
		return town;
	}

	@Test
	void everyTrailLeadsToExactlyOnePerson() {
		for (int seed = 0; seed < 3000; seed++) {
			Random random = new Random(seed);
			List<Trail.Suspect> town = town(2 + random.nextInt(20), random);
			int culprit = town.get(random.nextInt(town.size())).id();
			List<Trail.Witness> trail = Trail.lay(seed, culprit, town);
			List<Clue> clues = trail.stream().map(Trail.Witness::clue).toList();
			assertEquals(List.of(culprit), Trail.fitting(town, clues).stream().map(Trail.Suspect::id).toList(), "Seed " + seed + ": " + clues);
			assertTrue(clues.size() >= 2 && clues.size() <= 6, clues.toString());
			assertTrue(trail.stream().noneMatch(w -> w.id() == culprit), "The culprit gives themselves away");
			assertEquals(clues.size(), clues.stream().map(Clue::kind).distinct().count(), "The same kind twice: " + clues);
			assertEquals(trail, Trail.lay(seed, culprit, town.reversed()));
		}
	}

	@Test
	void nobodySpeaksOfThemselvesAsOfAStranger() {
		Clue tie = new Clue(Clue.Kind.TIE, "Urist");
		assertTrue(tie.words("Kadol").contains("Urist must never know"));
		assertFalse(tie.words("Urist").contains("Urist"));
	}

	@Test
	void peopleWhoAreAllAlikeAreToldApartByFace() {
		Set<Clue> same = Set.of(new Clue(Clue.Kind.GOD, "Armok"));
		List<Trail.Suspect> town = List.of(new Trail.Suspect(1, "Urist", same), new Trail.Suspect(2, "Kadol", same), new Trail.Suspect(3, "Domas", same));
		List<Trail.Witness> trail = Trail.lay(1, 2, town);
		assertEquals("Kadol", trail.getLast().clue().value());
		assertEquals(Clue.Kind.FACE, trail.getLast().clue().kind());
		assertTrue(Trail.lay(1, 2, List.of(town.get(1))).isEmpty());
	}
}
