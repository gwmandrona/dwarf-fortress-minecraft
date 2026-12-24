package io.github.gwmandrona.dfworlds.terrain;

import java.util.Arrays;

/**
 * The underworld: one huge hollow below everything, with a floor of dark stone, pits that glow from below, and pillars
 * with veins of the deep metal. Like {@link DfTerrain}, a pure function of position.
 */
public final class UnderworldTerrain {
	/** The lowest block is at 0. */
	public static final int HEIGHT = 128;
	/** The solid roof begins here at the latest. */
	private static final int HIGHEST_CEILING = 112;
	private static final int PIT_FLOOR = 8;

	private final Noise ground;
	private final Noise pits;
	private final Noise roof;
	private final Noise pillars;
	private final Noise details;

	public UnderworldTerrain(long seed) {
		ground = new Noise(seed + 301);
		pits = new Noise(seed + 302);
		roof = new Noise(seed + 303);
		pillars = new Noise(seed + 304);
		details = new Noise(seed + 305);
	}

	/** The highest block of the ground. */
	public int floor(int x, int z) {
		double hills = 34 + 9 * ground.fbm(x / 90.0, z / 90.0, 3) + 7 * ground.ridge(x / 130.0, z / 130.0, 2);
		return (int) Math.floor(Noise.lerp(pit(x, z), hills, PIT_FLOOR));
	}

	/** The lowest block of the roof. */
	public int ceiling(int x, int z) {
		double teeth = 14 * Math.max(0, roof.at(x / 7.0, z / 7.0)) * Math.max(0, roof.at(x / 60.0 + 50, z / 60.0));
		return Math.min(HIGHEST_CEILING, (int) Math.ceil(100 + 9 * roof.fbm(x / 70.0, z / 70.0, 2) - teeth));
	}

	/** 0 on ordinary ground, and 1 at the bottom of a glowing pit. */
	private double pit(int x, int z) {
		return Noise.smooth(pits.fbm(x / 75.0, z / 75.0, 2), 0.36, 0.5);
	}

	/** True where the ground is neither a pit nor its edge. */
	public boolean isSolidGround(int x, int z) {
		return pit(x, z) == 0 && pillar(x, z) == 0;
	}

	/** 0 for open space, up to 1 in the heart of a pillar. They widen towards the floor and the roof. */
	private double pillar(int x, int z) {
		return Noise.smooth(pillars.at(x / 26.0, z / 26.0), 0.62, 0.85);
	}

	/** Fills one column. {@code out[0]} is the lowest block. */
	public void fill(int x, int z, Block[] out) {
		Arrays.fill(out, Block.AIR);
		int floor = floor(x, z);
		int ceiling = ceiling(x, z);
		double pillar = pillar(x, z);
		int middle = (floor + ceiling) / 2;
		// A thin edge of each pillar is only there near its ends.
		int gap = pillar == 0 ? HEIGHT : (int) ((ceiling - floor) * 0.5 * (1 - Math.min(1, pillar * 3)));
		for (int y = 0; y < HEIGHT; y++) {
			boolean stands = pillar > 0 && Math.abs(y - middle) >= gap;
			if (y > floor && y < ceiling && !stands) {
				continue;
			}
			out[y] = y > floor && y < ceiling ? pillarBlock(x, y, z, pillar) : Block.GABBRO;
		}
		double depth = pit(x, z);
		if (depth > 0.75) {
			out[floor] = (details.hash(x, 1, z) & 3) == 0 ? Block.CRYING_OBSIDIAN : Block.EERIE_GLOW;
		} else if (depth > 0) {
			out[floor] = Block.CRYING_OBSIDIAN;
		} else {
			double patch = ground.at(x / 11.0, z / 11.0);
			out[floor] = patch > 0.25 ? Block.BASALT : patch < -0.35 ? Block.SOUL_SOIL : Block.GABBRO;
			if (out[floor] == Block.SOUL_SOIL && out[floor + 1] == Block.AIR && (details.hash(x, 2, z) & 63) == 0) {
				out[floor + 1] = Block.SOUL_FIRE;
			}
		}
		for (int y = 0; y < 4; y++) {
			if (y <= (details.hash(x, y, z) & 3)) {
				out[y] = Block.BEDROCK;
			}
			if (y <= (details.hash(x, HEIGHT - y, z) & 3)) {
				out[HEIGHT - 1 - y] = Block.BEDROCK;
			}
		}
	}

	private Block pillarBlock(int x, int y, int z, double pillar) {
		if (pillar < 0.5) {
			return Block.BASALT;
		}
		return details.hash(x, y, z) % 60 == 0 ? Block.ADAMANTINE : Block.OBSIDIAN;
	}
}
