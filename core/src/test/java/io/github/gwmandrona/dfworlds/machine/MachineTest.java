package io.github.gwmandrona.dfworlds.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.fortress.Spot;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class MachineTest {
	/** A wheel at 0, and axles in a row up to a pump at the end. */
	private static Power.Train<Integer> row(int length, int wheel) {
		return Power.train(0, at -> List.of(Math.max(0, at - 1), Math.min(length, at + 1)), at -> at == 0 ? wheel : at == length ? -Power.PUMP : -Power.AXLE);
	}

	@Test
	void everythingTurnsOrNothingDoes() {
		Power.Train<Integer> near = row(10, Power.WATER_WHEEL);
		assertEquals(11, near.parts().size());
		assertEquals(Power.WATER_WHEEL, near.supply());
		assertEquals(9 * Power.AXLE + Power.PUMP, near.demand());
		assertTrue(near.turns());
		assertTrue(row(81, Power.WATER_WHEEL).turns(), "exactly enough");
		assertFalse(row(82, Power.WATER_WHEEL).turns(), "too far");
		assertFalse(row(5, 0).turns(), "no power");
		assertFalse(row(5000, 1_000_000).turns(), "too many parts");
		assertTrue(row(5000, 1_000_000).parts().size() <= Power.MOST_PARTS + 2, "it does not look at all of them");
	}

	@Test
	void windIsStrongerHighUp() {
		assertEquals(Power.WINDMILL, Power.wind(0, false));
		assertEquals(Power.WINDMILL_IN_STRONG_WIND, Power.wind(0, true));
		assertEquals(Power.WINDMILL_IN_STRONG_WIND, Power.wind(40, false));
	}

	/** A pool of 4 x 4 blocks, 3 deep, with its rim at height 0. */
	private static Function<Spot, Basin.Cell> pool(Set<Spot> full) {
		return spot -> full.contains(spot) ? Basin.Cell.FULL
			: spot.y() > 0 ? Basin.Cell.OPEN
			: spot.x() < 0 || spot.x() > 3 || spot.z() < 0 || spot.z() > 3 || spot.y() < -2 ? Basin.Cell.WALL : Basin.Cell.OPEN;
	}

	@Test
	void aBasinFillsFromTheBottomAndEmptiesFromTheTop() {
		Set<Spot> full = new HashSet<>();
		Basin.Extent fill = Basin.toFill(new Spot(0, 0, 0), pool(full));
		assertFalse(fill.tooBig());
		assertEquals(48, fill.cells().size());
		assertEquals(-2, fill.cells().getFirst().y());
		assertEquals(16, Basin.layer(fill.cells()));

		full.addAll(fill.cells().subList(0, 20));
		assertEquals(28, Basin.toFill(new Spot(0, 0, 0), pool(full)).cells().size());
		full.addAll(fill.cells());
		assertTrue(Basin.toFill(new Spot(0, 0, 0), pool(full)).cells().isEmpty());

		Basin.Extent drain = Basin.toDrain(new Spot(2, -1, 2), pool(full));
		assertEquals(48, drain.cells().size());
		assertEquals(0, drain.cells().getFirst().y());
		assertEquals(16, Basin.layer(drain.cells()));
	}

	@Test
	void nobodyFillsTheWholeWorld() {
		Basin.Extent fill = Basin.toFill(new Spot(0, 1, 0), pool(Set.of()));
		assertTrue(fill.tooBig() && fill.cells().isEmpty());
		assertTrue(Basin.toDrain(new Spot(0, 0, 0), spot -> Basin.Cell.FULL).tooBig());
		assertEquals(0, Basin.layer(List.of()));
	}

	@Test
	void theMillstoneHasNoCircles() {
		assertNull(Grinding.of("diamond"));
		Grinding.all().forEach((from, flour) -> {
			assertTrue(flour.count() > 0, from);
			// From cobblestone to gravel to sand, and that is all.
			String at = from;
			for (int i = 0; i < 3; i++) at = Grinding.of(at) == null ? at : Grinding.of(at).item();
			assertNull(Grinding.of(at), from);
		});
	}
}
