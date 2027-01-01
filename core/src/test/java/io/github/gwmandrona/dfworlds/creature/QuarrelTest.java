package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Quarrel.Cause;
import io.github.gwmandrona.dfworlds.creature.Quarrel.Say;
import org.junit.jupiter.api.Test;

class QuarrelTest {
	private static final double FAR = Double.POSITIVE_INFINITY;

	@Test
	void aBlowMeantForSomebodyElseIsForgiven() {
		Quarrel quarrel = new Quarrel();
		for (int i = 0; i < 3; i++) assertEquals(Say.MIND_YOUR_BLADE, quarrel.blow(100 + i * 20, true, false));
		assertFalse(quarrel.isFighting());
		// A sweep that goes through two of them is one blow.
		assertEquals(Say.NOTHING, quarrel.blow(141, true, false));
		assertEquals(Say.STOP_THAT, quarrel.blow(160, true, false));
		assertEquals(Say.ATTACK, quarrel.blow(180, true, false));
	}

	@Test
	void theFirstBlowIsWarnedAboutAndTheSecondAnswered() {
		Quarrel quarrel = new Quarrel();
		assertEquals(Say.STOP_THAT, quarrel.blow(100, false, false));
		assertEquals(Say.NOTHING, quarrel.blow(105, false, false));
		assertFalse(quarrel.isFighting());
		assertEquals(Say.ATTACK, quarrel.blow(130, false, false));
		assertTrue(quarrel.isFighting());
	}

	@Test
	void aBlowLongAfterTheLastIsTheFirstAgain() {
		Quarrel quarrel = new Quarrel();
		quarrel.blow(100, false, false);
		assertEquals(Say.STOP_THAT, quarrel.blow(100 + Quarrel.ANGRY + 1, false, false));
	}

	@Test
	void killingOneOfThemNeedsNoWarning() {
		assertEquals(Say.ATTACK, new Quarrel().blow(5, true, true));
	}

	@Test
	void anEnemyIsToldToLeaveFirst() {
		Quarrel quarrel = new Quarrel();
		assertEquals(Say.HALT, quarrel.tick(0, Cause.WAR, 12, false));
		assertEquals(Say.NOTHING, quarrel.tick(150, Cause.WAR, 5, false));
		assertEquals(Say.NOTHING, quarrel.tick(200, Cause.WAR, 12, false), "Whoever keeps away is left alone");
		assertEquals(Say.ATTACK, quarrel.tick(210, Cause.WAR, 5, false));
	}

	@Test
	void whoeverIsWantedHasLessTimeAndNeedsToGoFarther() {
		Quarrel quarrel = new Quarrel();
		quarrel.tick(0, Cause.WANTED, 12, false);
		assertEquals(Say.ATTACK, quarrel.tick(100, Cause.WANTED, 12, false));
	}

	@Test
	void givingInEndsAFightAndLeavesTimeToGo() {
		Quarrel quarrel = new Quarrel();
		quarrel.call(0);
		assertEquals(Say.STAND_DOWN, quarrel.tick(40, Cause.WAR, 3, true));
		assertEquals(Say.NOTHING, quarrel.tick(200, Cause.WAR, 3, false));
		quarrel.tick(40 + Quarrel.LET_GO, Cause.WAR, 3, false);
		assertEquals(Say.HALT, quarrel.tick(50 + Quarrel.LET_GO, Cause.WAR, 3, false), "They warn again instead of striking");
		quarrel.call(600);
		quarrel.tick(610, null, 3, true);
		assertEquals(Say.ATTACK, quarrel.blow(620, false, false), "Nobody gives in and strikes");
	}

	@Test
	void runningAwayEndsAFightToo() {
		Quarrel quarrel = new Quarrel();
		quarrel.call(0);
		assertEquals(Say.NOTHING, quarrel.tick(Quarrel.LOST, null, FAR, false));
		assertEquals(Say.LOST_SIGHT, quarrel.tick(Quarrel.LOST + 1, null, FAR, false));
		assertTrue(quarrel.isOver(1000));
	}
}
