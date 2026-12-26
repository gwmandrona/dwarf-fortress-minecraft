package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Places older than history, or meant for the dead. Whatever lives there is large, so the ways in are wide, and the middle
 * is free. They stand on land as it is, and have deep foundations instead.
 */
final class Relic {
	private static final int DEEP = 5, HIGH = 10;

	private final Drawing d;
	private final Look look;
	private final int half;

	Relic(Drawing d, Look look, int half) {
		this.d = d;
		this.look = look;
		this.half = half;
	}

	private int pick(int x, int y, int z, int ways) { return look.pick(x * 31 + y * 1009 + z * 7919, ways); }

	/** Stone that has stood in the rain for a thousand years. */
	private Stuff old(int x, int y, int z, Stuff stuff) {
		int luck = pick(x, y, z, 9);
		return luck < 2 ? Stuff.OVERGROWN : luck == 2 ? Stuff.RUBBLE : stuff;
	}

	private void put(int x, int y, int z, Stuff stuff) { d.set(x, y, z, old(x, y, z, stuff)); }

	private boolean isKeptFree(int x, int z) { return Math.abs(x) <= 1 && z >= -1 || Math.max(Math.abs(x), Math.abs(z)) <= 1; }

	private void ground(int top) {
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				boolean edge = Math.max(Math.abs(x), Math.abs(z)) == half;
				for (int y = edge ? -DEEP : -1; y < 0; y++) put(x, y, z, Stuff.BASE);
				put(x, 0, z, edge ? Stuff.BASE : (x + z & 1) == 0 ? Stuff.TRIM : Stuff.STONE);
				for (int y = 1; y <= top; y++) d.set(x, y, z, Stuff.AIR);
			}
		}
	}

	/** A hall behind a row of columns, whose roof has fallen in over the front. */
	void lostHall() {
		ground(HIGH);
		int wall = half - 4, tall = half > 9 ? 7 : 5;
		// The columns all round, some of them broken, and what they carry where both neighbors still stand.
		for (int at = -half + 1; at <= half - 1; at += 3) {
			int along = at;
			for (int side = -1; side <= 1; side += 2) {
				column(along, side * (half - 1), tall);
				column(side * (half - 1), along, tall);
				if (at + 3 > half - 1) continue;
				if (isWhole(along, side * (half - 1)) && isWhole(along + 3, side * (half - 1))) for (int x = 0; x <= 3; x++) put(along + x, tall + 1, side * (half - 1), Stuff.TRIM);
				if (isWhole(side * (half - 1), along) && isWhole(side * (half - 1), along + 3)) for (int z = 0; z <= 3; z++) put(side * (half - 1), tall + 1, along + z, Stuff.TRIM);
			}
		}
		for (int x = -wall; x <= wall; x++) {
			for (int z = -wall; z <= wall; z++) {
				boolean endX = Math.abs(x) == wall, endZ = Math.abs(z) == wall;
				if (!endX && !endZ) {
					// What is left of the ceiling is over the back.
					if (z < -1 && pick(x, 77, z, 6) > (z + wall) / 3) put(x, tall, z, Stuff.STONE);
					continue;
				}
				boolean pillar = endX && endZ || Math.floorMod(endX ? z : x, 4) == 0;
				int height = z < 0 ? tall : Math.max(2, tall - pick(x / 2, 5, z / 2, 4) - (z == wall ? 1 : 0));
				for (int y = 1; y <= height; y++) {
					if (z == wall && Math.abs(x) <= 2 && y <= 4) continue;
					boolean window = !pillar && y >= 3 && y <= tall - 2 && Math.floorMod(endX ? z : x, 4) == 2;
					if (!window) put(x, y, z, pillar || y == 1 ? Stuff.TRIM : Stuff.STONE);
				}
			}
		}
		// The seat of whoever ruled here, between two fires.
		int back = -wall + 1;
		for (int x = -2; x <= 2; x++) d.set(x, 1, back, Brick.of(Stuff.TRIM, Shape.SLAB));
		d.set(0, 1, back, Stuff.CARVED).set(0, 2, back, Stuff.TRIM, Shape.STAIR, Side.NORTH);
		for (int side = -1; side <= 1; side += 2) {
			d.set(side, 1, back, Stuff.CARVED).set(side, 2, back, Stuff.CARVED).set(side, 3, back, Brick.of(Stuff.SKULL, Side.UP));
			d.set(side * 3, 1, back, Stuff.TRIM).set(side * 3, 2, back, Stuff.SOUL_FIRE);
			d.set(side * (wall - 1), 1, back, Stuff.COBWEB);
		}
		fallen(wall);
	}

	private boolean isWhole(int x, int z) { return pick(x, 3, z, 5) > 1; }

	private void column(int x, int z, int tall) {
		// Nothing stands in the way in.
		if (z == half - 1 && Math.abs(x) <= 1) return;
		int height = isWhole(x, z) ? tall : 1 + pick(x, 4, z, 3);
		for (int y = 1; y <= height; y++) d.set(x, y, z, y == 1 || y == tall ? Stuff.CARVED : Stuff.TRIM);
		if (height < tall) d.set(x, height + 1, z, Brick.of(Stuff.TRIM, Shape.SLAB));
	}

	/** Pieces of the roof and of columns on the floor, and those who came for the treasure. */
	private void fallen(int within) {
		for (int i = 0; i < 3 * within; i++) {
			int x = look.pick(300 + i, 2 * within - 1) - within + 1, z = look.pick(340 + i, 2 * within - 1) - within + 1;
			if (isKeptFree(x, z) || !d.isFree(x, 1, z)) continue;
			switch (i % 5) {
				case 0, 1 -> d.set(x, 1, z, Stuff.RUBBLE);
				case 2 -> d.set(x, 1, z, Brick.of(Stuff.TRIM, Shape.SLAB));
				case 3 -> d.set(x, 1, z, Brick.of(Stuff.BONE, i % 2 == 0 ? Side.EAST : Side.SOUTH));
				default -> d.set(x, 1, z, Brick.of(Stuff.SKULL, Side.UP));
			}
		}
	}

	/** A chamber of stone under a green hill, with standing stones around it. */
	void barrow() {
		int hill = half - 1, room = 3;
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				double out = Math.hypot(x, z);
				int top = (int) Math.round(8 * Math.sqrt(Math.max(0, 1 - out * out / (hill * hill + 1.0))));
				boolean inside = Math.max(Math.abs(x), Math.abs(z)) <= room, way = Math.abs(x) <= 1 && z > room;
				d.set(x, 0, z, inside || way ? old(x, 0, z, (x + z & 1) == 0 ? Stuff.TRIM : Stuff.STONE) : Stuff.TURF);
				if (inside || out <= hill) d.set(x, -1, z, inside ? Stuff.BASE : Stuff.EARTH);
				for (int y = 1; y <= 9; y++) {
					boolean open = inside && y <= 4 || way && y <= 3;
					boolean lined = !open && (Math.max(Math.abs(x), Math.abs(z)) <= room + 1 && y <= 5 || Math.abs(x) == 2 && z > room && y <= 4 && y <= top + 1 || way && y == 4 && top > 2);
					if (open) d.set(x, y, z, Stuff.AIR);
					else if (lined) put(x, y, z, Stuff.STONE);
					else if (y <= top) d.set(x, y, z, y == top ? Stuff.TURF : Stuff.EARTH);
					else d.set(x, y, z, Stuff.AIR);
				}
			}
		}
		// Two great stones and a third across them.
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 1; y <= 4; y++) d.set(side * 2, y, hill, y == 3 ? Stuff.CARVED : Stuff.TRIM);
			d.set(side * 3, 1, hill, Stuff.TRIM).set(side * 3, 2, hill, Brick.of(Stuff.TRIM, Shape.SLAB));
		}
		for (int x = -3; x <= 3; x++) d.set(x, 5, hill, Math.abs(x) == 3 ? Brick.of(Stuff.TRIM, Shape.SLAB) : Brick.of(Stuff.TRIM));
		for (int side = -1; side <= 1; side += 2) {
			for (int z = -2; z <= 2; z += 2) {
				d.set(side * 3, 1, z, Stuff.GRAVE).set(side * 3, 2, z, z == 0 ? Brick.of(Stuff.CANDLE) : Brick.of(Stuff.SKULL, Side.UP));
				d.set(side * 4, 2, z, Stuff.CARVED);
			}
			for (int y = 1; y <= 4; y++) d.set(side * 3, y, -3, Stuff.TRIM).set(side * 3, y, 3, Stuff.TRIM);
			d.set(side * 2, 1, -3, Stuff.POT, Side.SOUTH);
		}
		d.set(0, 1, -3, Stuff.GRAVE).set(0, 2, -3, Brick.of(Stuff.SKULL, Side.UP));
		d.hang(0, 4, -1, Stuff.SOUL_LANTERN);
		for (int i = 0; i < 12; i++) {
			double angle = Math.PI * 2 * i / 12;
			int x = (int) Math.round(Math.sin(angle) * half), z = (int) Math.round(Math.cos(angle) * half);
			if (Math.abs(x) <= 2 && z > 0) continue;
			int height = 1 + pick(x, 6, z, 4);
			for (int y = -2; y <= height; y++) put(x, y, z, Stuff.STONE);
			if (height > 1) d.set(x, height + 1, z, Brick.of(Stuff.STONE, Shape.SLAB));
		}
	}

	/** Winding ways between high walls, all of which lead to the middle sooner or later. */
	void maze() {
		ground(HIGH - 4);
		int cells = 2 * half / 3, middle = cells / 2;
		boolean[][] east = new boolean[cells][cells], south = new boolean[cells][cells], seen = new boolean[cells][cells];
		Deque<int[]> way = new ArrayDeque<>();
		way.push(new int[] {middle, middle});
		seen[middle][middle] = true;
		int turn = 400;
		while (!way.isEmpty()) {
			int[] at = way.peek();
			List<int[]> next = new ArrayList<>();
			for (int[] to : new int[][] {{at[0] + 1, at[1]}, {at[0] - 1, at[1]}, {at[0], at[1] + 1}, {at[0], at[1] - 1}}) {
				if (to[0] >= 0 && to[1] >= 0 && to[0] < cells && to[1] < cells && !seen[to[0]][to[1]]) next.add(to);
			}
			if (next.isEmpty()) {
				way.pop();
				continue;
			}
			int[] to = next.get(look.pick(turn++, next.size()));
			seen[to[0]][to[1]] = true;
			if (to[0] != at[0]) east[Math.min(to[0], at[0])][at[1]] = true;
			else south[at[0]][Math.min(to[1], at[1])] = true;
			way.push(to);
		}
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				int inX = x + half, inZ = z + half, cx = Math.min(inX / 3, cells - 1), cz = Math.min(inZ / 3, cells - 1);
				boolean lineX = inX % 3 == 0, lineZ = inZ % 3 == 0, edge = Math.max(Math.abs(x), Math.abs(z)) == half;
				if (!lineX && !lineZ || Math.abs(x) <= 2 && Math.abs(z) <= 2 || z == half && Math.abs(x) <= 1) continue;
				boolean open = !edge && (lineX != lineZ) && (lineX ? east[cx - 1][cz] : south[cx][cz - 1]);
				if (open) continue;
				int height = edge ? 5 : 4;
				for (int y = 1; y <= height; y++) put(x, y, z, lineX && lineZ ? Stuff.TRIM : pick(x, 9, z, 5) == 0 ? Stuff.OVERGROWN : Stuff.STONE);
				if (lineX && lineZ && pick(x, 8, z, 4) == 0) d.set(x, height + 1, z, Stuff.SOUL_LANTERN);
				else d.set(x, height + 1, z, Brick.of(lineX && lineZ ? Stuff.TRIM : Stuff.STONE, Shape.SLAB));
			}
		}
		// Those who did not find the way out.
		for (int i = 0; i < 12; i++) {
			// Always in the same corner, or two of them could shut a way.
			int x = 3 * look.pick(500 + i, cells) + 1 - half, z = 3 * look.pick(520 + i, cells) + 1 - half;
			if (Math.abs(x) <= 2 || !d.isFree(x, 1, z)) continue;
			d.set(x, 1, z, i % 3 == 0 ? Brick.of(Stuff.COBWEB) : Brick.of(Stuff.SKULL, Side.UP));
		}
	}
}
