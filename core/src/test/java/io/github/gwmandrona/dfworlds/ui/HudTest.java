package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.gwmandrona.dfworlds.curse.Moon;
import java.util.List;
import org.junit.jupiter.api.Test;

class HudTest {
	private static HudView.Goal goal(String title, boolean done, boolean known, int x) {
		return new HudView.Goal(title, done, known, x, 0);
	}

	@Test
	void promisesToReportComeFirstAndThenTheNearest() {
		HudView view = new HudView(HudView.NOTHING.place(), List.of(), List.of(goal("lost", false, false, 0), goal("far", false, true, 900),
			goal("near", false, true, -50), goal("done", true, true, 5000)), List.of(), "");
		assertEquals(List.of("done", "near", "far", "lost"), view.goalsFrom(0, 0).stream().map(HudView.Goal::title).toList());
		assertEquals(List.of("done", "far", "near", "lost"), view.goalsFrom(1000, 0).stream().map(HudView.Goal::title).toList());
	}

	@Test
	void timeLeftIsShort() {
		assertEquals("0:00", HudText.timeLeft(-5));
		assertEquals("0:45", HudText.timeLeft(45 * 20));
		assertEquals("12:03", HudText.timeLeft(723 * 20));
		assertEquals("2h", HudText.timeLeft(2 * 3600 * 20 + 100));
	}

	@Test
	void distancesAreInBlocks() {
		assertEquals("1 block", HudText.distance(1.2));
		assertEquals("85 blocks", HudText.distance(84.6));
	}

	@Test
	void theDayHasItsTimes() {
		assertEquals("Morning", HudText.timeOfDay(0));
		assertEquals("Noon", HudText.timeOfDay(6000));
		assertEquals("Afternoon", HudText.timeOfDay(3 * Moon.DAY + 9000L));
		assertEquals("Dusk", HudText.timeOfDay(12_500));
		assertEquals("Night", HudText.timeOfDay(15_000));
		assertEquals("Late night", HudText.timeOfDay(20_000));
		assertEquals("Dawn", HudText.timeOfDay(23_500));
	}

	@Test
	void werebeastsAreWarnedOfTheFullMoon() {
		assertEquals("Full moon in 2 nights", HudText.untilFullMoon(6L * Moon.DAY));
		assertEquals("Full moon tomorrow night", HudText.untilFullMoon(7L * Moon.DAY + 15_000));
		assertEquals("Full moon tonight", HudText.untilFullMoon(8L * Moon.DAY));
		assertEquals("Until dawn", HudText.untilFullMoon(8L * Moon.DAY + 15_000));
	}

	@Test
	void smallPrintCoversWholePixels() {
		for (int scale = 1; scale <= 8; scale++) {
			float pixels = HudText.smallPrint(scale) * scale;
			assertEquals(Math.round(pixels), pixels, 0.001, "at scale " + scale);
		}
	}
}
