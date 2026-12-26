package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** What became of a building. Each leaves its own marks, so that players can tell what happened by looking. */
public enum Decay {
	WHOLE,
	/** Robbed and scorched, but still lived in. */
	ROBBED,
	/** Left to the rain and the weeds. */
	EMPTY,
	/** Broken open by an army. */
	SACKED,
	/** Burnt down by a beast. */
	BURNT;

	private record Change(int x, int y, int z, Brick brick) {}

	Drawing wear(Drawing d, Look look, int hx, int hz) {
		if (this == WHOLE || this == ROBBED && look.pick(300, 5) > 2) return d;
		int top = d.top();
		// Where the wall was breached.
		int breachX = look.pick(301, 2) == 0 ? hx : -hx, breachZ = look.pick(302, hz + 1) - hz + 1;
		double breach = 2.5 + Math.min(hx, hz) * 0.45;
		List<Change> changes = new ArrayList<>();
		d.each((x, y, z, brick) -> {
			Brick worn = y < 0 ? isFurniture(brick) && this != ROBBED && brick.stuff() != Stuff.GRAVE && brick.stuff() != Stuff.BONE && brick.stuff() != Stuff.SKULL ? Brick.AIR : brick
				: switch (this) {
				case ROBBED -> rob(look, x, y, z, brick);
				case EMPTY -> leave(look, x, y, z, brick);
				case SACKED -> {
					double far = Math.sqrt((double) (x - breachX) * (x - breachX) + (z - breachZ) * (z - breachZ) + 0.35 * y * y);
					yield far + look.pick(x * 5 + y * 11 + z * 23, 10) * 0.12 < breach && y > 0 ? y == 1 && look.pick(x * 13 + z * 7, 3) == 0 && !brick.isAir() ? Brick.of(Stuff.RUBBLE) : Brick.AIR : sack(look, x, y, z, brick);
				}
				default -> burn(look, x, y, z, brick, top);
			};
			if (worn != brick) changes.add(new Change(x, y, z, worn));
		});
		changes.forEach(c -> d.set(c.x, c.y, c.z, c.brick));
		if (this != ROBBED) {
			// There is always a way in, and room to stand inside.
			for (int z = -1; z <= hz; z++) for (int x = -1; x <= 1; x++) for (int y = 1; y <= 3; y++) if (x == 0 && y < 3 || z <= 1) d.set(x, y, z, Stuff.AIR);
			for (int z = hz - 1; z <= hz; z++) if (d.get(0, 0, z) == null || !d.isSolid(0, 0, z)) d.set(0, 0, z, Stuff.BASE);
			for (int y = 0; y <= 1; y++) d.set(hx, y, 0, Stuff.BASE);
		} else if (look.pick(303, 5) < 3) {
			d.set(0, 1, hz, Stuff.AIR).set(0, 2, hz, Stuff.AIR);
		}
		loose(d);
		if (look.kind().hasWalls()) d.set(hx, 2, 0, Stuff.CARVED);
		return d.finish();
	}

	private static boolean isFurniture(Brick brick) {
		if (brick.stuff() == Stuff.MUD || brick.stuff() == Stuff.MUSHROOM || brick.stuff() == Stuff.STEM || brick.stuff() == Stuff.BONE && brick.side() != Side.UP) return false;
		return brick.stuff().ordinal() >= Stuff.BED.ordinal() || brick.shape() == Shape.DOOR || brick.shape() == Shape.SHUTTER || brick.shape() == Shape.LID || brick.shape() == Shape.BOARD
			|| brick.shape() == Shape.CARPET || brick.shape() == Shape.BUTTON || brick.stuff() == Stuff.PLANKS && brick.shape() != Shape.FULL;
	}

	private static boolean isRoof(Brick brick) { return brick.stuff() == Stuff.ROOF || brick.stuff() == Stuff.RIDGE; }

	/** The same for blocks that are close to each other, so that holes are larger than one block. */
	private static boolean patch(Look look, int salt, int x, int y, int z, int ways) {
		return look.pick(salt + Math.floorDiv(x + 1, 3) * 71 + Math.floorDiv(y, 4) * 13 + Math.floorDiv(z + 1, 3) * 307, ways) == 0;
	}

	private static Brick rob(Look look, int x, int y, int z, Brick brick) {
		int luck = look.pick(x * 29 + y * 3 + z * 113, 20);
		if (brick.stuff() == Stuff.GLASS) return luck < 15 ? Brick.AIR : brick;
		if (isRoof(brick) && brick.shape() == Shape.FULL && !(x == 0 && z == 0)) return patch(look, 310, x, y, z, 7) ? Brick.AIR : brick;
		if (brick.isSolid() && !isFurniture(brick) && y > 0) return patch(look, 311, x, y, z, 4) && luck < 13 ? Brick.of(Stuff.SCORCHED) : brick;
		return switch (brick.stuff()) {
			case GOLD, IRON, POT, CAKE, BANNER -> Brick.AIR;
			default -> brick;
		};
	}

	private static Brick leave(Look look, int x, int y, int z, Brick brick) {
		int luck = look.pick(x * 29 + y * 3 + z * 113, 20);
		if (isFurniture(brick)) return luck == 0 && y % 4 == 3 ? Brick.of(Stuff.COBWEB) : Brick.AIR;
		if (brick.stuff() == Stuff.GLASS) return luck < 14 ? Brick.AIR : brick;
		if (isRoof(brick) && patch(look, 320, x, y, z, 4)) return Brick.AIR;
		if (y == 0 && brick.stuff() == Stuff.FLOOR && luck < 4) return Brick.of(Stuff.OVERGROWN);
		if (y > 0 && y % 4 == 0 && brick.stuff() == Stuff.FLOOR && patch(look, 321, x, y, z, 5)) return Brick.AIR;
		return y > 0 && brick.isSolid() && brick.stuff() != Stuff.BEAM && brick.stuff() != Stuff.TIMBER && luck < (y < 4 ? 8 : 4) ? Brick.of(Stuff.OVERGROWN) : brick;
	}

	private static Brick sack(Look look, int x, int y, int z, Brick brick) {
		int luck = look.pick(x * 29 + y * 3 + z * 113, 20);
		if (isFurniture(brick)) return luck < 2 && y == 1 ? Brick.of(Stuff.RUBBLE) : Brick.AIR;
		if (brick.stuff() == Stuff.GLASS || isRoof(brick) && patch(look, 330, x, 0, z, 2)) return Brick.AIR;
		if (y > 0 && y % 4 == 0 && brick.stuff() == Stuff.FLOOR && patch(look, 331, x, y, z, 3)) return Brick.AIR;
		return y > 0 && brick.isSolid() && patch(look, 332, x, y, z, 4) && luck < 13 ? Brick.of(Stuff.SCORCHED) : brick;
	}

	private static Brick burn(Look look, int x, int y, int z, Brick brick, int top) {
		int luck = look.pick(x * 29 + y * 3 + z * 113, 20);
		if (y == 0) return luck < 5 && brick.stuff() == Stuff.FLOOR ? Brick.of(Stuff.SCORCHED) : brick;
		if (brick.isAir()) return brick;
		int left = 1 + look.pick(340 + Math.floorDiv(x + 1, 3) * 71 + Math.floorDiv(z + 1, 3) * 307, Math.clamp(top / 2, 3, 12)) + luck % 2;
		if (isFurniture(brick) || isRoof(brick) || y > left || !brick.isSolid() || brick.stuff() == Stuff.FLOOR) return Brick.AIR;
		return luck < 13 ? Brick.of(Stuff.SCORCHED) : brick;
	}

	/** Takes away what hangs in the air. */
	private static void loose(Drawing d) {
		List<int[]> gone = new ArrayList<>();
		boolean[] more = {true};
		while (more[0]) {
			more[0] = false;
			gone.clear();
			d.each((x, y, z, brick) -> {
				if (brick.isAir() || y <= 0 || brick.stuff() == Stuff.LEAVES || brick.stuff() == Stuff.BLOSSOM) return;
				boolean held = switch (brick.stuff()) {
					case LANTERN, SOUL_LANTERN -> !d.isFree(x, brick.side() == Side.UP ? y + 1 : y - 1, z);
					case CHAIN -> !d.isFree(x, y + 1, z);
					case CANDLE, PLANT, FLOWER, GRASS, CROP, TORCH, SKULL, CAKE, POT -> d.get(x, y - 1, z) == null || !d.isFree(x, y - 1, z);
					case BANNER, LADDER -> !d.isFree(x - brick.side().dx(), y, z - brick.side().dz());
					default -> !d.isFree(x, y - 1, z) || !d.isFree(x, y + 1, z) || !d.isFree(x + 1, y, z) || !d.isFree(x - 1, y, z) || !d.isFree(x, y, z + 1) || !d.isFree(x, y, z - 1);
				};
				if (!held) gone.add(new int[] {x, y, z});
			});
			for (int[] at : gone) d.set(at[0], at[1], at[2], Stuff.AIR);
			more[0] = !gone.isEmpty();
		}
	}
}
