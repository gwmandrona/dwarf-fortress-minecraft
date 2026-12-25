package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.model.Biome;
import java.util.SplittableRandom;

/** What the export does not say about the weather: which lands know winter, and which winters are hard. */
public final class Climate {
	/** Lands this many world tiles apart share their weather. */
	public static final int WEATHER = 10;
	private static final double HARD = 0.25;

	private Climate() {
	}

	/** True for land where it never snows. */
	public static boolean isWarm(Biome biome) {
		String name = biome.name();
		return name.contains("TROPICAL") || name.startsWith("DESERT") || biome == Biome.SWAMP_MANGROVE;
	}

	/** True if the winter at the end of this year is a hard one here. Always gives the same answer. */
	public static boolean isHard(long seed, int year, int tileX, int tileY) {
		long place = Math.floorDiv(tileX, WEATHER) * 341_873_128_712L + Math.floorDiv(tileY, WEATHER) * 132_897_987_541L;
		return new SplittableRandom(seed * 31 + year * 7_919L + place).nextDouble() < HARD;
	}
}
