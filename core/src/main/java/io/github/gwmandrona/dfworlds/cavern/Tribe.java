package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * One tribe and where it camps. Everything here follows from the land alone, so a tribe is the same whenever and by whoever
 * it is found, also in caverns that were explored before there were any.
 *
 * @param x     the camp's fire
 * @param floor the block the fire stands on
 */
public record Tribe(int layer, int cellX, int cellZ, int x, int floor, int z, CavernPeople people, Temper temper, String name, int size) {
	/** At most one tribe lives in each square of this size, in each layer. */
	public static final int CELL = 176;
	/** No camp reaches farther from its fire. */
	public static final int RADIUS = 11;
	private static final double SETTLED = 0.75;
	private static final int MARGIN = RADIUS + 3;
	private static final int ATTEMPTS = 40;
	/** How much the ground may rise or fall between the fire and a hut. */
	private static final int STEEP = 4;

	public enum Temper {
		FRIENDLY(12), WARY(0), FIERCE(-30);

		private final int trust;

		Temper(int trust) {
			this.trust = trust;
		}

		/** What they think of someone they have never met. */
		public int trust() { return trust; }
	}

	private static final List<String> FIRSTS = List.of("Shu", "Oka", "Tsa", "Miru", "Ghe", "Ulo", "Esh", "Kipi", "Nam", "Zob", "Ixa", "Rul");
	private static final List<String> LASTS = List.of("kash", "nga", "lipi", "thu", "moro", "ssik", "dab", "weth", "quel", "gu", "bara", "zim");

	/** The tribe of a square, or null if nobody lives there. */
	public static Tribe in(DfTerrain terrain, int layer, int cellX, int cellZ) {
		Random random = new Random((terrain.at(cellX * CELL, cellZ * CELL) * 31L + layer) * 0x9E3779B97F4A7C15L ^ cellX * 0xC2B2AE3D27D4EB4FL ^ cellZ * 0x165667B19E3779F9L);
		// The first numbers of similar seeds are alike.
		random.nextLong();
		if (random.nextDouble() >= SETTLED) {
			return null;
		}
		List<CavernPeople> peoples = CavernPeople.in(layer);
		CavernPeople people = peoples.get(random.nextInt(peoples.size()));
		double mood = random.nextDouble();
		Temper temper = mood < 0.2 ? Temper.FRIENDLY : mood < 0.75 ? Temper.WARY : Temper.FIERCE;
		String name = FIRSTS.get(random.nextInt(FIRSTS.size())) + LASTS.get(random.nextInt(LASTS.size()));
		int size = 5 + random.nextInt(4);
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			int x = cellX * CELL + MARGIN + random.nextInt(CELL - 2 * MARGIN);
			int z = cellZ * CELL + MARGIN + random.nextInt(CELL - 2 * MARGIN);
			OptionalInt floor = terrain.cavernFloor(layer, x, z);
			if (floor.isPresent() && isRoomy(terrain, layer, x, floor.getAsInt(), z)) {
				return new Tribe(layer, cellX, cellZ, x, floor.getAsInt(), z, people, temper, name, size);
			}
		}
		return null;
	}

	private static boolean isRoomy(DfTerrain terrain, int layer, int x, int floor, int z) {
		int good = 0;
		for (int k = 0; k < 16; k++) {
			double angle = k * Math.PI / 8;
			int far = k % 2 == 0 ? RADIUS - 2 : 5;
			int px = x + (int) Math.round(far * Math.cos(angle));
			int pz = z + (int) Math.round(far * Math.sin(angle));
			OptionalInt here = terrain.cavernFloor(layer, px, pz);
			if (here.isPresent() && Math.abs(here.getAsInt() - floor) <= STEEP && terrain.cavernHeight(layer, px, pz) >= 5) {
				good++;
			}
		}
		return good >= 13;
	}

	/** Tells tribes apart in a save. */
	public String key() {
		return layer + "." + cellX + "." + cellZ;
	}

	/** Such as "the Okanga tribe". */
	public String title() {
		return "the " + name + " tribe";
	}

	/** All tribes of a layer whose square is within reach of a block. */
	public static List<int[]> cellsNear(int x, int z, int reach) {
		List<int[]> cells = new ArrayList<>();
		for (int cellZ = Math.floorDiv(z - reach, CELL); cellZ <= Math.floorDiv(z + reach, CELL); cellZ++) {
			for (int cellX = Math.floorDiv(x - reach, CELL); cellX <= Math.floorDiv(x + reach, CELL); cellX++) {
				cells.add(new int[] {cellX, cellZ});
			}
		}
		return cells;
	}

	/** The same each time for the same tribe, for whatever is decided about it later. */
	public RandomGenerator random(int purpose) {
		return new Random(key().hashCode() * 31L + name.hashCode() * 7919L + purpose * 104_729L);
	}
}
