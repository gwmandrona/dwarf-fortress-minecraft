package io.github.gwmandrona.dfworlds.monster;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MonsterTest {
	private static Poser.State state(Breed breed, float age, float blow, Move move, float time) {
		return new Poser.State(age, age, 0.7F, 0.4F, -0.3F, 0.2F, blow, 2, move, time, breed == Breed.ROC ? 0.5F : 0, 3.5F, 0.5F, true);
	}

	@Test
	void theExportNamesAllEight() {
		Set<Breed> found = new HashSet<>();
		for (String race : List.of("DRAGON", "HYDRA", "BIRD_ROC", "COLOSSUS_BRONZE", "GIANT", "CYCLOPS", "ETTIN", "MINOTAUR")) found.add(Breed.of(race).orElseThrow());
		assertEquals(Breed.values().length, found.size());
		assertTrue(Breed.of("GIANT_BEAR_POLAR").isEmpty() && Breed.of("CAVE_DRAGON").isEmpty() && Breed.of("FORGOTTEN_BEAST_1").isEmpty());
		assertEquals(Breed.COLOSSUS, Breed.named("Bronze Colossus").orElseThrow());
	}

	@Test
	void oneFigureAlwaysLooksTheSameAndNeighborsDiffer() {
		assertEquals(Breed.twist("The Lands", 7, true), Breed.twist("The Lands", 7, true));
		Set<String> looks = new HashSet<>();
		for (int figure = 0; figure < 20; figure++) {
			int twist = Breed.twist("The Lands", figure, figure % 2 == 0);
			assertTrue(twist >= 0);
			assertEquals(figure % 2 == 0, Breed.isMale(twist));
			looks.add(Breed.DRAGON.describe(twist));
		}
		assertEquals(4, looks.size());
	}

	/** The highest and lowest corner of the body as it stands, and how far it reaches to the sides. */
	private static double[] extent(Body body) {
		double[] extent = {1e9, -1e9};
		List<double[]> frames = new ArrayList<>();
		for (Body.Part part : body.parts()) {
			double[] own = frame(part), all = part.parent() < 0 ? own : multiply(frames.get(part.parent()), own);
			frames.add(all);
			for (Body.Box box : part.boxes()) {
				for (int corner = 0; corner < 8; corner++) {
					double x = box.x() + (corner & 1) * box.w(), y = box.y() + (corner >> 1 & 1) * box.h(), z = box.z() + (corner >> 2) * box.d();
					double at = all[4] * x + all[5] * y + all[6] * z + all[7];
					extent[0] = Math.min(extent[0], at);
					extent[1] = Math.max(extent[1], at);
				}
			}
		}
		return extent;
	}

	private static double[] frame(Body.Part part) {
		double cx = Math.cos(part.xr()), sx = Math.sin(part.xr()), cy = Math.cos(part.yr()), sy = Math.sin(part.yr()), cz = Math.cos(part.zr()), sz = Math.sin(part.zr());
		return new double[] {cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx, part.x(), sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx, part.y(), -sy, cy * sx, cy * cx, part.z()};
	}

	private static double[] multiply(double[] a, double[] b) {
		double[] c = new double[12];
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 4; column++) {
				for (int i = 0; i < 3; i++) c[row * 4 + column] += a[row * 4 + i] * b[i * 4 + column];
				if (column == 3) c[row * 4 + 3] += a[row * 4 + 3];
			}
		}
		return c;
	}

	@Test
	void everyBodyStandsOnTheGroundAndIsAsTallAsItCanBeHit() {
		for (Breed breed : Breed.values()) {
			// Long necks rise above the box that can be hit.
			for (int twist = 0; twist < 8; twist++) {
				double[] extent = extent(Body.of(breed, twist));
				assertEquals(24, extent[1], 1.5, breed + " floats or sinks");
				double height = (24 - extent[0]) / 16;
				assertTrue(height > breed.height() * 0.9 && height < breed.height() * 1.5 + (breed == Breed.DRAGON || breed == Breed.HYDRA ? 1.6 : 0), breed + " is " + height + " high");
			}
		}
	}

	@Test
	void everyBoxHasItsOwnPlaceOnTheTexture() {
		for (Breed breed : Breed.values()) {
			Body body = Body.of(breed, 1);
			Painter paint = Painter.of(body);
			int boxes = body.parts().stream().mapToInt(part -> part.boxes().size()).sum();
			assertEquals(boxes, paint.places().size());
			assertEquals(Painter.WIDTH * paint.height(), paint.pixels().length);
			assertArrayEquals(paint.pixels(), Painter.of(Body.of(breed, 1)).pixels());
			assertFalse(Arrays.equals(paint.pixels(), Painter.of(Body.of(breed, 3)).pixels()), breed + " always has the same colors");
		}
	}

	@Test
	void everyPoseIsSound() {
		for (Breed breed : Breed.values()) {
			Body body = Body.of(breed, 1);
			Poser poser = new Poser(body);
			List<Poser.State> states = new ArrayList<>();
			for (float age = 0; age < 40; age += 1.7F) states.add(state(breed, age, age % 14, null, 0));
			for (Move move : breed.moves()) for (float time = 0; time <= move.length() + 5; time += 0.9F) states.add(state(breed, time, -1, move, time));
			if (breed == Breed.MINOTAUR) for (float time = 0; time < 75; time++) states.add(state(breed, time, -1, Move.DAZED, time));
			for (Poser.State state : states) {
				float[][] pose = poser.pose(state);
				assertEquals(body.parts().size(), pose.length);
				for (float[] part : pose) for (float value : part) assertTrue(Math.abs(value) < 60, breed + " falls apart in " + state);
			}
		}
	}

	@Test
	void aHydraLosesItsHeadsOneByOne() {
		assertEquals(7, Breed.HYDRA.headsLeft(1));
		assertEquals(4, Breed.HYDRA.headsLeft(0.5));
		assertEquals(1, Breed.HYDRA.headsLeft(0.01));
		assertEquals(1, Breed.GIANT.headsLeft(1));
	}
}
