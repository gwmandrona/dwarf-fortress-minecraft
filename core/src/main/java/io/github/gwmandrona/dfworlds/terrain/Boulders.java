package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.terrain.Column.Feature;
import java.util.function.IntFunction;

/** Loose blocks of the rock around them, on mountains, moors and tundra. */
final class Boulders {
	private static final int CELL = 15;
	private static final double LARGEST = 2.9;

	private final Noise places;

	Boulders(long seed) {
		places = new Noise(seed);
	}

	/** @param rock what lies at each height here */
	void put(DfTerrain land, Relief relief, DfTerrain.Spot here, Block[] out, IntFunction<Block> rock) {
		Feature feature = here.column().feature();
		if (here.wild() < 1 || feature != Feature.LAND && feature != Feature.POND) {
			return;
		}
		int cellX = Math.floorDiv(here.x(), CELL);
		int cellZ = Math.floorDiv(here.z(), CELL);
		double roll = places.random(cellX, cellZ, 1);
		double[] mix = here.mix();
		// The border of the likely places runs through some, but never by much.
		double chance = 0.34 * mix[Relief.MOUNT] + 0.4 * mix[Relief.HILLS] + 0.3 * mix[Relief.ICE] + 0.05 * mix[Relief.SWELL] + 0.09 * mix[Relief.WOODS] + 0.12 * mix[Relief.MESA];
		if (roll > chance) {
			return;
		}
		int x = cellX * CELL + 4 + (int) (places.random(cellX, cellZ, 2) * (CELL - 8));
		int z = cellZ * CELL + 4 + (int) (places.random(cellX, cellZ, 3) * (CELL - 8));
		double size = 0.9 + (LARGEST - 0.9) * Math.pow(places.random(cellX, cellZ, 4), 2);
		double dx = here.x() - x;
		double dz = (here.z() - z) * (0.8 + 0.4 * places.random(cellX, cellZ, 5));
		if (Math.abs(dx) > LARGEST || Math.abs(dz) > LARGEST) {
			return;
		}
		Column base = land.column(x, z);
		double middle = base.groundY() + 0.35 * size;
		int from = Math.max(here.column().surfaceY(), base.groundY() - 2);
		Block stone = null;
		for (int y = from; y <= base.groundY() + 4; y++) {
			double dy = y - middle;
			double worn = 0.5 * (places.random(here.x(), here.z(), y) - 0.5);
			if (dx * dx + dy * dy * 1.3 + dz * dz > (size + worn) * (size + worn) || out[y - DfTerrain.MIN_Y] != Block.AIR && out[y - DfTerrain.MIN_Y] != Block.SNOW_COVER) continue;
			if (stone == null) stone = rock.apply(base.groundY());
			boolean mossy = mix[Relief.WET] > 0.5 && mix[Relief.HEAT] > 0.3 && places.random(here.x(), here.z(), y + 500) < 0.3;
			out[y - DfTerrain.MIN_Y] = mossy ? Block.MOSSY_COBBLESTONE : stone;
		}
	}
}
