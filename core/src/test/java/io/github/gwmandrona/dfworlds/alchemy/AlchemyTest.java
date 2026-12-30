package io.github.gwmandrona.dfworlds.alchemy;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The rules of alchemy over many worlds: they differ, they are fair, and somebody who pays attention can work them out. */
class AlchemyTest {
	private static final List<String> WORLDS = IntStream.range(0, 60).mapToObj(i -> "The World of Number " + i).toList();

	@Test
	void theSameWorldAlwaysHasTheSameRules() {
		Rules one = new Rules("The Realms of Soul"), two = new Rules("The Realms of Soul"), other = new Rules("The Dimension of Dawn");
		int same = 0;
		for (Substance s : Substance.ALL) {
			assertEquals(one.essence(s), two.essence(s));
			if (one.essence(one.essence(s)).name().equals(other.essence(other.essence(s)).name())) same++;
		}
		assertTrue(same < Substance.ALL.size() / 2, "Two worlds are much alike: " + same);
		// Saves depend on this. If it fails, the dice fall in another order, and recipes that players found no longer work.
		assertEquals("673014014673753012732645513207261504547263654210 Copper46170 Moss32042 Nettle97528 Marrow73756 Gall101628 Loam14242 Dew60470 Amber05356", pin(one));
	}

	private static String pin(Rules rules) {
		StringBuilder all = new StringBuilder();
		for (Substance s : Substance.ALL) if (s.place() < 6) all.append(rules.essence(s));
		for (int e = 0; e < Rules.ESSENCES; e++) all.append(' ').append(rules.essence(e).name()).append(rules.virtue(e).ordinal()).append(rules.temper(e).ordinal()).append(rules.opposite(e)).append(rules.heat(e));
		return all.toString();
	}

	@Test
	void everyWorldIsFair() {
		for (String name : WORLDS) {
			Rules rules = new Rules(name);
			Set<Integer> natures = new HashSet<>();
			Set<Virtue> virtues = new HashSet<>();
			for (Family family : Family.values()) assertTrue(natures.add(rules.nature(family)));
			int[] common = new int[Rules.ESSENCES];
			for (Substance s : Substance.ALL) {
				assertNotEquals(rules.nature(s.family()), rules.essence(s));
				assertNotEquals(rules.opposite(rules.nature(s.family())), rules.essence(s));
				if (s.place() < 6) common[rules.essence(s)]++;
			}
			for (int e = 0; e < Rules.ESSENCES; e++) {
				assertEquals(e, rules.opposite(rules.opposite(e)));
				assertNotEquals(e, rules.opposite(e));
				assertTrue(virtues.add(rules.virtue(e)));
				assertEquals(6, common[e], "Everything can be found in things that are easy to get");
			}
			assertTrue(virtues.contains(Virtue.MENDING));
			assertEquals(8, Arrays.stream(IntStream.range(0, 8).mapToObj(rules::temper).toArray()).distinct().count());
		}
	}

	@Test
	void mostMixturesDoSomething() {
		Random random = new Random(1);
		for (int count = Rules.LEAST; count <= Rules.MOST; count++) {
			Map<Outcome.Kind, Integer> kinds = new EnumMap<>(Outcome.Kind.class);
			int[] strengths = new int[4];
			int tempers = 0;
			for (int i = 0; i < 6000; i++) {
				Outcome outcome = new Rules(WORLDS.get(i % WORLDS.size())).mix(some(random, count));
				kinds.merge(outcome.kind(), 1, Integer::sum);
				if (outcome.kind() == Outcome.Kind.BREW) {
					strengths[outcome.strength()]++;
					if (outcome.second() >= 0) tempers++;
				}
			}
			System.out.println(count + " substances: " + kinds + ", strengths " + Arrays.toString(strengths) + ", with a temper " + tempers);
			assertTrue(kinds.get(Outcome.Kind.BREW) > 3600, "Too much goes wrong: " + kinds);
			assertTrue(strengths[3] < 300, "Strong ones should take some thought");
		}
	}

	private static List<Substance> some(Random random, int count) {
		List<Substance> all = new ArrayList<>(Substance.ALL.stream().filter(s -> !s.potent()).toList());
		Collections.shuffle(all, random);
		return all.subList(0, count);
	}

	@Test
	void whatFollowsFromTrialsIsTrue() {
		Random random = new Random(2);
		int[] after = new int[3];
		for (String name : WORLDS.subList(0, 20)) {
			Rules rules = new Rules(name);
			Notes notes = new Notes();
			for (int i = 1; i <= 45; i++) {
				List<Substance> parts = some(random, 2 + random.nextInt(2));
				// The solver works with what is true, so whatever it is sure of must be what a full search would leave.
				notes.observe(rules, new Trial(parts.stream().map(Substance::item).toList(), Form.DRAUGHT, rules.mix(parts), false));
				if (i % 15 == 0) after[i / 15 - 1] += notes.known().size();
			}
			for (int i = 0; i < 200; i++) {
				List<Substance> parts = some(random, 3);
				Notes.Hunch hunch = notes.expect(rules, parts);
				if (hunch.sure()) assertEquals(rules.mix(parts), hunch.outcome(), "The notes promise something wrong");
			}
		}
		System.out.println("Known after 15, 30 and 45 random trials: " + Arrays.stream(after).map(a -> a / 20).boxed().toList() + " of " + (Substance.ALL.size() + 8 + 32));
		assertTrue(after[0] > 20 * 15 && after[2] > after[0], "Trials should teach something");
	}

	@Test
	void notesKeepWhatWasLearned() {
		Rules rules = new Rules("Somewhere");
		Notes notes = new Notes();
		Notes.Fact fact = Notes.Fact.of(Substance.of("poppy"));
		notes.guess("poppy", 3);
		assertEquals(3, notes.guesses().get("poppy"));
		assertTrue(notes.learn(rules, fact));
		assertFalse(notes.learn(rules, fact));
		assertTrue(notes.guesses().isEmpty(), "No need to guess any more");
		assertEquals(fact, Notes.Fact.read(fact.write()));
		assertNull(Notes.Fact.read("SOMETHING:new"));
		Trial trial = new Trial(List.of("poppy", "dfworlds:pig_tail"), Form.SALVE, rules.mix(List.of(Substance.of("poppy"), Substance.of("dfworlds:pig_tail"))), true);
		assertEquals(Optional.of(trial), Trial.read(trial.write()));
		assertEquals(Optional.empty(), Trial.read("poppy|SOUP"));
		assertTrue(notes.canTaste(5, 1));
		notes.taste(5);
		assertFalse(notes.canTaste(5, 1));
		assertTrue(notes.canTaste(6, 1));
		Random random = new Random(3);
		for (Notes.Fact next; (next = notes.unknown(random)) != null;) assertTrue(notes.learn(rules, next));
		assertTrue(notes.known().size() >= Substance.ALL.size() + 8 + 24);
	}

	@Test
	void oldMastersKnewWhatTheyDid() {
		for (String name : WORLDS) {
			Rules rules = new Rules(name);
			for (int i = 0; i < 10; i++) {
				Recipes.Recipe recipe = Recipes.of(rules, new Random(i));
				assertEquals(recipe.outcome(), rules.mix(recipe.parts()));
				assertTrue(recipe.outcome().strength() >= 2 && recipe.outcome().second() >= 0, recipe.toString());
				assertEquals(recipe, Recipes.of(rules, new Random(i)));
			}
		}
	}

	/** Keeps the fire as somebody would who looks at it twice a second. */
	private static Fire keep(int right, double skill, boolean careful) {
		Fire fire = new Fire();
		for (int tick = 0; tick < 2000 && !fire.isDone() && !fire.bursts(); tick++) {
			if (tick % 10 == 0) {
				if (!careful) fire.blow(true);
				else if (fire.heat() < right && fire.fire() < right + 3) fire.blow(true);
				else if (fire.heat() > right + 4 && fire.fire() > right) fire.blow(false);
			}
			fire.burn(right, skill);
		}
		return fire;
	}

	@Test
	void theFireWantsToBeWatched() {
		for (int right : new int[] {28, 42, 56, 70}) {
			Fire good = keep(right, 0, true);
			assertTrue(good.isDone() && good.grade().compareTo(Grade.FINE) >= 0, right + ": " + good.grade() + " after " + good.spoiled());
			assertTrue(keep(right, 0, false).bursts() || right == 70, "Too much is too much at " + right);
		}
		Fire left = new Fire();
		left.blow(true);
		for (int i = 0; i < 1500; i++) left.burn(56, 0);
		assertTrue(left.isOut() && !left.isDone() && !left.bursts(), "A fire that nobody keeps goes out and does no harm");
	}

	@Test
	void brewsSayWhatTheyAre() {
		Brew brew = new Brew(Form.FLASK, Virtue.STONE, Optional.of(Temper.FIERCE), Optional.empty(), 2, Grade.PLAIN, 0);
		assertEquals("Fierce Flask of Petrifying II", brew.title());
		assertEquals(2, brew.amplifier());
		assertEquals(4, brew.seconds(0));
		assertEquals(0, new Brew(Form.SALVE, Virtue.STONE, Optional.empty(), Optional.empty(), 1, Grade.PLAIN, 0).amplifier());
		Set<String> bases = new HashSet<>();
		for (Form form : Form.values()) for (String base : form.bases()) {
			assertTrue(bases.add(base));
			assertNull(Substance.of(base), base + " cannot be both");
			assertEquals(form, Form.of(base));
		}
	}
}
