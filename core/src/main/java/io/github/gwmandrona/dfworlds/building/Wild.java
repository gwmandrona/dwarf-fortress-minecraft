package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;

/** What stands outside of towns: lairs of beasts, tents and camp fires. */
final class Wild {
	private Wild() {}

	/** Rocks heaped around a hollow that is open to the south, with what is left of its owner's meals. */
	static void lair(Drawing d, Look look, int radius) {
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				double out = Math.hypot(x, z) / (radius + 0.4);
				if (out > 1) continue;
				boolean mouth = Math.abs(x) <= 2 && z > 0, hollow = Math.hypot(x, z) <= radius - 1.6;
				int rough = look.pick(x * 7 + z * 31, 3), top = (int) Math.round(6.5 * Math.sqrt(1 - out * out)) + rough - 1;
				d.set(x, 0, z, hollow || mouth ? rough == 0 ? Stuff.EARTH : Stuff.RUBBLE : Stuff.RUBBLE);
				for (int y = 1; y <= Math.max(top, hollow ? 4 : 1); y++) {
					boolean open = hollow && y <= 3 || mouth && y <= 3;
					d.set(x, y, z, open ? Stuff.AIR : mouth && y > 5 ? Stuff.AIR : look.pick(x * 3 + y * 17 + z * 5, 6) == 0 ? Stuff.OVERGROWN : Stuff.RUBBLE);
				}
			}
		}
		for (int i = 0; i < 9; i++) {
			int x = look.pick(200 + i, 2 * radius - 3) - radius + 2, z = look.pick(220 + i, 2 * radius - 3) - radius + 2;
			if (Math.abs(x) <= 1 && z >= -1 || Math.hypot(x, z) > radius - 1.7) continue;
			d.set(x, 1, z, i % 3 == 0 ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.BONE, i % 2 == 0 ? Side.EAST : Side.SOUTH));
		}
		// Fangs of stone at its mouth.
		for (int side = -1; side <= 1; side += 2) {
			d.set(side * 3, 1, radius, Stuff.RUBBLE).set(side * 3, 2, radius, Stuff.BASE, Shape.WALL, Side.SOUTH).set(side * 3, 3, radius, Stuff.BASE, Shape.WALL, Side.SOUTH);
		}
	}

	/** Cloth over a ridge pole, open at both ends, with a bed of furs along one side. */
	static void tent(Drawing d, Look look, int hx, int hz) {
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				d.set(x, 0, z, Math.abs(x) <= 1 ? Stuff.CLOTH : Stuff.EARTH);
				boolean end = Math.abs(z) == hz;
				for (int y = 1; y <= 4; y++) {
					int slope = Math.abs(x) + y;
					boolean cloth = slope == 3;
					d.set(x, y, z, cloth ? end || Math.floorMod(z, 2) == 0 ? Stuff.COLORS : Stuff.CLOTH : Stuff.AIR);
				}
			}
		}
		// The ridge pole sticks out at both ends.
		for (int z = -hz; z <= hz; z++) d.set(0, 3, z, Math.abs(z) == hz ? Brick.of(Stuff.BEAM, Side.SOUTH) : Brick.of(Stuff.CLOTH));
	}

	/** Logs around a fire. */
	static void fire(Drawing d, Look look) {
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			d.set(x, 0, z, x == 0 && z == 0 ? Stuff.HAY : Stuff.RUBBLE);
			for (int y = 1; y <= 3; y++) d.set(x, y, z, Stuff.AIR);
		}
		d.set(0, 1, 0, Stuff.CAMPFIRE);
	}
}
