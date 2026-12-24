package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.random.RandomGenerator;

/** What a tribe has built, block by block: a fire, huts around it, a post with their sign, and their stores. */
public record Camp(List<Piece> pieces, List<Spot> homes, Spot stores) {
	/** What a block is for. The Minecraft side knows what it looks like for each people. */
	public enum Part { FIRE, FOOTING, WALL, ROOF, MAT, DOORWAY, POST, SIGN, LAMP, STORES }

	public record Spot(int x, int y, int z) {}

	public record Piece(Spot at, Part part) {}

	private static final int HUT_DISTANCE = 8;

	/** Lays out a camp. It fits the ground, so huts stand higher or lower than the fire. */
	public static Camp of(Tribe tribe, DfTerrain terrain) {
		List<Piece> pieces = new ArrayList<>();
		List<Spot> homes = new ArrayList<>();
		RandomGenerator random = tribe.random(1);
		add(pieces, tribe.x(), tribe.floor() + 1, tribe.z(), Part.FIRE);
		int huts = 2 + tribe.size() / 3;
		double turn = random.nextDouble() * Math.PI * 2;
		for (int hut = 0; hut < huts; hut++) {
			double angle = turn + hut * Math.PI * 2 / (huts + 1);
			int x = tribe.x() + (int) Math.round(HUT_DISTANCE * Math.cos(angle));
			int z = tribe.z() + (int) Math.round(HUT_DISTANCE * Math.sin(angle));
			hut(pieces, homes, tribe, terrain, x, z);
		}
		if (homes.isEmpty()) {
			homes.add(new Spot(tribe.x() + 2, tribe.floor() + 1, tribe.z()));
		}
		// The place that no hut took.
		double free = turn - Math.PI * 2 / (huts + 1);
		Spot post = ground(tribe, terrain, 5, free);
		for (int y = 0; y < 3; y++) {
			add(pieces, post.x, post.y + y, post.z, Part.POST);
		}
		add(pieces, post.x, post.y + 3, post.z, Part.SIGN);
		Spot stores = ground(tribe, terrain, 5, free + 0.5);
		pieces.add(new Piece(stores, Part.STORES));
		Spot lamp = ground(tribe, terrain, 5, free - 0.5);
		add(pieces, lamp.x, lamp.y, lamp.z, Part.LAMP);
		return new Camp(List.copyOf(pieces), List.copyOf(homes), stores);
	}

	/** The free block above the ground, this far from the fire. */
	private static Spot ground(Tribe tribe, DfTerrain terrain, int distance, double angle) {
		int x = tribe.x() + (int) Math.round(distance * Math.cos(angle));
		int z = tribe.z() + (int) Math.round(distance * Math.sin(angle));
		return new Spot(x, terrain.cavernFloor(tribe.layer(), x, z).orElse(tribe.floor()) + 1, z);
	}

	/** A round hut, five blocks wide, that opens towards the fire. Left out where the ground is bad. */
	private static void hut(List<Piece> pieces, List<Spot> homes, Tribe tribe, DfTerrain terrain, int x, int z) {
		int floor = Integer.MIN_VALUE;
		int lowest = Integer.MAX_VALUE;
		for (int dz = -2; dz <= 2; dz++) {
			for (int dx = -2; dx <= 2; dx++) {
				OptionalInt here = terrain.cavernFloor(tribe.layer(), x + dx, z + dz);
				if (here.isEmpty() || terrain.cavernHeight(tribe.layer(), x + dx, z + dz) < 5) {
					return;
				}
				floor = Math.max(floor, here.getAsInt());
				lowest = Math.min(lowest, here.getAsInt());
			}
		}
		if (floor - lowest > 4) {
			return;
		}
		boolean alongX = Math.abs(tribe.x() - x) >= Math.abs(tribe.z() - z);
		int doorX = alongX ? Integer.signum(tribe.x() - x) * 2 : 0;
		int doorZ = alongX ? 0 : Integer.signum(tribe.z() - z) * 2;
		for (int dz = -2; dz <= 2; dz++) {
			for (int dx = -2; dx <= 2; dx++) {
				int far = Math.max(Math.abs(dx), Math.abs(dz));
				if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
					continue;
				}
				int ground = terrain.cavernFloor(tribe.layer(), x + dx, z + dz).orElse(floor);
				for (int y = ground + 1; y <= floor; y++) {
					add(pieces, x + dx, y, z + dz, Part.FOOTING);
				}
				boolean door = dx == doorX && dz == doorZ;
				if (far == 2) {
					for (int y = 1; y <= 2; y++) {
						add(pieces, x + dx, floor + y, z + dz, door ? Part.DOORWAY : Part.WALL);
					}
					add(pieces, x + dx, floor + 3, z + dz, Part.ROOF);
				} else {
					add(pieces, x + dx, floor + 1, z + dz, Part.MAT);
					add(pieces, x + dx, floor + 2, z + dz, Part.DOORWAY);
					add(pieces, x + dx, floor + 3, z + dz, Part.DOORWAY);
					add(pieces, x + dx, floor + 4, z + dz, Part.ROOF);
				}
			}
		}
		// Steps up to the door where the ground in front of it is lower.
		int stepX = x + doorX + Integer.signum(doorX);
		int stepZ = z + doorZ + Integer.signum(doorZ);
		for (int step = 0; step < 4; step++) {
			OptionalInt here = terrain.cavernFloor(tribe.layer(), stepX, stepZ);
			int top = floor - 1 - step;
			if (here.isEmpty() || here.getAsInt() >= top + 1) {
				break;
			}
			for (int y = here.getAsInt() + 1; y <= top; y++) {
				add(pieces, stepX, y, stepZ, Part.FOOTING);
			}
			stepX += Integer.signum(doorX);
			stepZ += Integer.signum(doorZ);
		}
		homes.add(new Spot(x, floor + 1, z));
	}

	private static void add(List<Piece> pieces, int x, int y, int z, Part part) {
		pieces.add(new Piece(new Spot(x, y, z), part));
	}
}
