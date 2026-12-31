package io.github.gwmandrona.dfworlds.fighting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class FightingTest {
	private static final ExportLibrary LIBRARY = new ExportLibrary(Path.of("no-such-folder"));
	private static final History REAL = new History(LIBRARY.load("built-in/realms_of_soul"));
	private static final Schools SCHOOLS = Schools.of(REAL);

	private static School school(Demand trial, Demand proof) {
		return new School(7, "the Falling Anvil", Weapon.SWORD, Move.LUNGE, Stance.TIDE, Move.CLEAVE, "DWARF", 3, 50, "", -1, trial, proof, -1);
	}

	// --- Styles --------------------------------------------------------------------------------------------------------

	@Test
	void everyWeaponHasAStyleInARealWorld() {
		assertEquals(EnumSet.allOf(Weapon.class), SCHOOLS.all().stream().map(School::weapon).collect(Collectors.toSet()));
		assertTrue(SCHOOLS.all().size() >= 18, "Only " + SCHOOLS.all().size());
		assertTrue(SCHOOLS.all().stream().map(School::race).distinct().count() >= 4, "They should come from all peoples");
		assertTrue(SCHOOLS.all().stream().map(School::home).distinct().count() >= 15, "They should be spread over the world");
		Set<String> names = new HashSet<>();
		for (School school : SCHOOLS.all()) {
			assertTrue(names.add(school.name()), school.name());
			assertTrue(school.first().fits(school.weapon()) && school.second().fits(school.weapon()) && school.stance().fits(school.weapon()), school.toString());
			assertNotEquals(school.first(), school.second());
			HistoricalFigure founder = REAL.figure(school.founder()).orElseThrow();
			assertTrue(school.year() >= founder.birthYear() + 12 && (founder.isAlive() || school.year() <= founder.deathYear()), school.toString());
			assertTrue(school.trial() != Demand.JOURNEY || REAL.site(school.journey()).isPresent(), school.toString());
			assertFalse(school.tale().contains("null") || school.tale().contains("  "), school.tale());
		}
	}

	@Test
	void stylesForTheSameWeaponDiffer() {
		for (Weapon weapon : Weapon.values()) {
			List<School> both = SCHOOLS.all().stream().filter(s -> s.weapon() == weapon).toList();
			if (both.size() < 2) continue;
			assertNotEquals(both.get(0).stance(), both.get(1).stance());
			if (Move.of(weapon).size() >= 4) assertTrue(both.get(0).moves().stream().noneMatch(both.get(1).moves()::contains), weapon.toString());
			assertEquals(both.get(1).founder(), both.get(0).rival());
		}
	}

	/** Whoever changes this changes what the masters teach in every world that somebody plays in. */
	@Test
	void aWorldKeepsItsStyles() {
		assertEquals(KEPT, SCHOOLS.all().stream().limit(4).map(s -> s.founder() + " " + s.name() + " " + s.weapon() + " " + s.first() + " " + s.stance() + " " + s.second()).collect(Collectors.joining("; ")));
	}

	private static final String KEPT = "826 the Hollow Razor SWORD STEP ROOTED WHIRL; 220 the Last Fang HALBERD VAULT DUELIST HAMSTRING; 1224 the Falling Willow SPEAR VAULT GRIM LUNGE; 2134 the Nine Crows SHIELD BASH BULWARK PARRY";

	@Test
	void smallWorldsHaveStylesToo() {
		Schools few = Schools.of(new History(LIBRARY.load("sample")));
		assertTrue(few.all().size() >= 5, few.all().size() + " styles");
	}

	// --- Moves and stances -----------------------------------------------------------------------------------------------

	@Test
	void everyWeaponHasAChoice() {
		for (Weapon weapon : Weapon.values()) {
			assertTrue(Move.of(weapon).size() >= 3, weapon + " has too few moves");
			assertTrue(Stance.of(weapon).size() >= 2, weapon + " has too few stances");
		}
		for (Move move : Move.values()) {
			assertTrue(move.cost() >= 1 && move.cost() <= Move.FOCUS && !move.weapons().isEmpty(), move.title());
		}
	}

	@Test
	void everyStanceIsGoodAndBadAtSomething() {
		for (Stance stance : Stance.values()) {
			if (stance == Stance.BULWARK || stance == Stance.THORNS) continue;
			double best = 0, worst = 9;
			for (double still : new double[] {0, 2}) for (boolean moving : new boolean[] {true, false}) for (double health : new double[] {0.2, 1}) for (int near : new int[] {1, 4}) for (boolean odd : new boolean[] {true, false})
				for (double theirs : new double[] {0.2, 1}) for (double armor : new double[] {0, 15}) for (double far : new double[] {2, 30}) {
					double now = stance.damage(new Stance.Moment(still, moving, health, near, odd, odd, theirs, armor, far));
					best = Math.max(best, now);
					worst = Math.min(worst, now);
				}
			assertTrue(best >= 1.15 && best <= 1.6 && worst <= 0.9 && worst >= 0.8, stance + " " + worst + " to " + best);
		}
	}

	// --- Lessons ---------------------------------------------------------------------------------------------------------

	@Test
	void lessonsTakeDeedsAndPractice() {
		School school = school(Demand.HUNT, Demand.DUEL);
		Training training = new Training();
		assertFalse(training.isReady(school));
		assertFalse(training.progress(school, Demand.HUNT), "Nothing counts before the player has agreed");
		training.accept(school);
		assertFalse(training.progress(school, Demand.DUEL));
		for (int i = 1; i < Demand.HUNT.count(); i++) assertFalse(training.progress(school, Demand.HUNT));
		assertTrue(training.progress(school, Demand.HUNT));
		assertTrue(training.isReady(school));
		assertEquals("Lunge", training.teach(school));
		assertEquals(Move.LUNGE, training.choice(Weapon.SWORD).first());
		assertFalse(training.isReady(school), "Practice comes first");
		for (int i = 0; i < Training.PRACTICE; i++) training.used(Move.LUNGE);
		assertTrue(training.isReady(school));
		assertEquals("Tide", training.teach(school));
		assertEquals(Stance.TIDE, training.choice(Weapon.SWORD).stance());
		for (int i = 0; i < Training.PRACTICE; i++) training.used(Move.LUNGE);
		assertFalse(training.isReady(school), "The last one takes a duel");
		training.accept(school);
		assertTrue(training.progress(school, Demand.DUEL));
		assertFalse(training.isTrueTo(school));
		assertEquals("Cleave", training.teach(school));
		assertTrue(training.isTrueTo(school));
		assertEquals("", training.teach(school));
		assertEquals(1, training.rank(Move.LUNGE));
	}

	@Test
	void aMoveIsOnlyInOnePlace() {
		Training training = new Training();
		training.choose(Weapon.SWORD, false, Move.LUNGE);
		assertEquals(Training.Choice.NONE, training.choice(Weapon.SWORD), "Nobody can choose what they have not learned");
		training.learn(Move.LUNGE, Weapon.SWORD);
		training.learn(Move.WHIRL, Weapon.SWORD);
		training.choose(Weapon.SWORD, true, Move.LUNGE);
		assertEquals(new Training.Choice(Move.WHIRL, Move.LUNGE, null), training.choice(Weapon.SWORD));
		training.choose(Weapon.SWORD, true, null);
		assertEquals(new Training.Choice(Move.WHIRL, null, null), training.choice(Weapon.SWORD));
		training.choose(Weapon.DAGGER, false, Move.LUNGE);
		assertEquals(Move.LUNGE, training.choice(Weapon.DAGGER).first(), "It works with every weapon that it fits");
		training.choose(Weapon.BOW, false, Move.LUNGE);
		assertEquals(null, training.choice(Weapon.BOW).first());
	}

	@Test
	void watchingEnemiesTeaches() {
		Training training = new Training();
		assertTrue(training.needsAdvice(Sign.HEAVY));
		for (int i = 1; i < Training.SEEN_THROUGH; i++) assertFalse(training.read(Move.CLEAVE));
		assertFalse(training.needsAdvice(Sign.HEAVY));
		assertTrue(training.read(Move.CLEAVE));
		training.learn(Move.CLEAVE, Weapon.AXE);
		assertFalse(training.read(Move.CLEAVE), "Nobody learns it twice");
	}

	@Test
	void theFounderTeachesAsLongAsTheyLive() {
		School school = SCHOOLS.all().stream().filter(s -> REAL.figure(s.founder()).orElseThrow().isAlive()).findFirst().orElseThrow();
		List<HistoricalFigure> people = REAL.livingAt(school.home());
		assertEquals(school.founder(), Schools.master(school, people, REAL.world().currentYear()).orElseThrow().id());
		List<HistoricalFigure> others = people.stream().filter(f -> f.id() != school.founder()).toList();
		if (!others.isEmpty()) assertNotNull(Schools.master(school, others, REAL.world().currentYear()).orElse(null));
	}
}
