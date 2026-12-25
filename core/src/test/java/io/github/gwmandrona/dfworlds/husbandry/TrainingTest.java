package io.github.gwmandrona.dfworlds.husbandry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class TrainingTest {
	private static final UUID OWNER = new UUID(1, 2);
	private static final int DAY = 24_000;

	@Test
	void lessonsLeadToMasteryButOnlyTheYoungBecomeTame() {
		Training adult = Training.begin(OWNER, false);
		assertEquals(Stage.SEMI_WILD, adult.stage());
		assertFalse(adult.stage().obeys());
		assertFalse(adult.isReady());
		adult = adult.learned(false);
		assertEquals(Stage.TRAINED, adult.stage());
		assertEquals(Training.Order.FOLLOW, adult.order());
		for (int i = 0; i < 9; i++) {
			adult = adult.learned(false);
		}
		assertEquals(Stage.MASTERFULLY_TRAINED, adult.stage());
		assertEquals(Stage.TAME, Training.begin(OWNER, true).stage());
		assertEquals(Stage.TAME, Training.begin(OWNER, false).learned(true).stage());
	}

	@Test
	void whatIsNotPracticedFades() {
		Training training = Training.begin(OWNER, false).learned(false).drill(true).learned(false);
		assertTrue(training.war());
		assertEquals(Stage.TRAINED, training.stage(), "A lesson in fighting teaches nothing else");
		training = training.pass(DAY, true).orElseThrow();
		assertEquals(Stage.TRAINED, training.stage());
		assertTrue(training.isReady());
		assertTrue(training.warns(DAY));
		training = training.pass(DAY, true).orElseThrow();
		assertEquals(Stage.SEMI_WILD, training.stage());
		assertFalse(training.war());
		assertEquals(Training.Order.ROAM, training.order());
		assertTrue(training.pass(DAY, true).isEmpty());
	}

	@Test
	void theTameAndThoseInAForgivingWorldNeverForget() {
		assertEquals(Stage.TAME, Training.begin(OWNER, true).pass(1000 * DAY, true).orElseThrow().stage());
		assertEquals(Stage.SEMI_WILD, Training.begin(OWNER, false).pass(1000 * DAY, false).orElseThrow().stage());
	}

	@Test
	void skillAndTemperDecideALesson() {
		Training trained = Training.begin(OWNER, false).learned(false);
		for (Species.Temper temper : Species.Temper.values()) {
			double wild = Training.chance(temper, null, 0);
			assertTrue(wild > Training.chance(temper, trained, 0));
			assertTrue(Training.chance(temper, trained, 0) > Training.chance(temper, trained.drill(true), 0) || temper == Species.Temper.DREADFUL);
			assertTrue(Training.chance(temper, trained.drill(true), 0) > 0.1);
			assertTrue(Training.chance(temper, trained, 0.5) > Training.chance(temper, trained, 0) + 0.2);
		}
		assertTrue(Training.chance(Species.Temper.GENTLE, null, 0) > Training.chance(Species.Temper.DREADFUL, null, 0));
	}

	@Test
	void peoplesBringTheirOwnAnimals() {
		assertEquals(Mounts.BEAK_DOG, Mounts.of("GOBLIN", 0));
		assertEquals(Mounts.UNICORN, Mounts.of("elf", 0));
		assertEquals(Mounts.HORSE, Mounts.of("HUMAN", 0));
		assertFalse(Mounts.of("DWARF", 0).isRidden());
		assertNull(Mounts.of("KOBOLD", 0));
		assertNull(Mounts.of("HUMAN", 0.9));
	}
}
