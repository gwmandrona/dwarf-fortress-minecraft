package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.terrain.Column.Feature;
import java.util.function.IntFunction;

/** What lies on the rock of new land: soil where it can hold, scree below walls, snow where it is high, and bare rock where it is steep. */
final class Cover {
	/** The ground around a column. */
	record Lie(double slope, int drop, int rise, double shade, boolean wet) {
	}

	private Cover() {
	}

	static Lie lieOf(DfTerrain land, Column here, int x, int z) {
		int ground = here.groundY();
		int low = ground, high = ground, north = 0, south = 0, east = 0, west = 0;
		boolean wet = here.isWater();
		for (int k = 0; k < 8; k++) {
			int far = k < 4 ? 1 : 2;
			int dx = (k & 3) == 0 ? far : (k & 3) == 1 ? -far : 0;
			int dz = (k & 3) == 2 ? far : (k & 3) == 3 ? -far : 0;
			Column next = land.column(x + dx, z + dz);
			wet |= next.isWater();
			int y = Math.max(next.groundY(), next.waterY());
			low = Math.min(low, y);
			high = Math.max(high, y);
			if (far == 2) {
				if (dx > 0) east = y; else if (dx < 0) west = y; else if (dz > 0) south = y; else north = y;
			}
		}
		double slopeX = (east - west) / 4.0;
		double slopeZ = (south - north) / 4.0;
		return new Lie(Math.sqrt(slopeX * slopeX + slopeZ * slopeZ), ground - low, high - ground, slopeZ, wet);
	}

	/** Hollows and overhangs in walls. The top of the ground always stays, so nothing changes for those who walk there. */
	static void undercut(Relief relief, DfTerrain.Spot spot, Lie lie, Block[] out) {
		double[] mix = spot.mix();
		if (lie.drop < 5 || lie.wet || spot.wild() < 1 || spot.column().feature() != Feature.LAND || spot.fire() < 110) {
			return;
		}
		int ground = spot.column().groundY();
		for (int y = ground - 3; y > ground - Math.min(lie.drop, 18); y--) {
			if (relief.hollow(spot.x(), y, spot.z()) > 0.62 - 0.12 * mix[Relief.KARST]) {
				out[y - DfTerrain.MIN_Y] = Block.AIR;
			}
		}
	}

	/** Call after {@link SurfaceRules#paint}, which did the usual soil of the biome. {@code rock} tells what lies at a height below all that. */
	static void paint(Relief relief, DfTerrain.Spot spot, Lie lie, IntFunction<Block> rock, Block[] out) {
		Column column = spot.column();
		int ground = column.groundY();
		double[] mix = spot.mix();
		int x = spot.x(), z = spot.z();
		switch (column.feature()) {
			case RIVER -> bed(relief, spot, lie, out);
			case POND -> {
				double patch = relief.patches(x, z);
				Block bottom = mix[Relief.BOG] > 0.4 ? patch > 0 ? Block.MUD : Block.CLAY : mix[Relief.MOUNT] > 0.4 ? patch > -0.1 ? Block.GRAVEL : Block.STONE
					: mix[Relief.DUNE] > 0.4 ? Block.SAND : patch > 0.2 ? Block.CLAY : patch > -0.3 ? Block.DIRT : Block.GRAVEL;
				layer(out, ground, bottom, 2);
				for (int y = ground + 1; y <= column.waterY(); y++) out[y - DfTerrain.MIN_Y] = Block.WATER;
			}
			case BEACH -> {
				if (column.biome().equals("minecraft:stony_shore")) {
					double patch = relief.patches(x, z);
					layer(out, ground, patch > 0.25 ? Block.GRAVEL : patch > -0.1 ? Block.STONE : patch > -0.4 ? Block.COBBLESTONE : Block.ANDESITE, 4);
				}
			}
			case LAND -> {
				land(relief, spot, lie, rock, out);
				if (mix[Relief.MOUNT] > 0.15 || lie.drop > 4) weather(relief, spot, lie, rock, out);
			}
			default -> { }
		}
	}

	private static void bed(Relief relief, DfTerrain.Spot spot, Lie lie, Block[] out) {
		int ground = spot.column().groundY();
		if (spot.mix()[Relief.MOUNT] > 0.2) {
			double speckle = relief.speckle(spot.x(), spot.z());
			layer(out, ground, speckle < 0.3 ? Block.COBBLESTONE : speckle < 0.75 ? Block.GRAVEL : Block.STONE, 2);
		}
	}

	private static void land(Relief relief, DfTerrain.Spot spot, Lie lie, IntFunction<Block> rock, Block[] out) {
		Column column = spot.column();
		int ground = column.groundY();
		if (out[ground - DfTerrain.MIN_Y] == Block.AIR) {
			return;
		}
		int x = spot.x(), z = spot.z();
		double[] mix = spot.mix();
		if (mix[Relief.ICE] > 0.55 && mix[Relief.MOUNT] < 0.4) {
			// A sheet of ice under the snow, blue where it is old and deep.
			layer(out, ground, Block.PACKED_ICE, 22);
			layer(out, ground - 9, Block.BLUE_ICE, 7);
			if (lie.slope < 1.2 && lie.rise < 5) layer(out, ground, Block.SNOW, relief.patches(x, z) > 0.62 ? 0 : 2);
			return;
		}
		String biome = column.biome().substring("minecraft:".length());
		double patch = relief.patches(x, z);
		double speckle = relief.speckle(x, z);
		double mount = mix[Relief.MOUNT];
		if (spot.fire() + 34 * patch + 45 * relief.variety(3 * x, 3 * z) < 78) {
			// Young flows on the flanks of a volcano.
			Block flow = patch > 0.45 ? Block.TUFF : patch > 0.1 ? Block.COARSE_BASALT : patch > -0.25 ? Block.BASALT : Block.GABBRO;
			layer(out, ground, lie.slope < 0.9 && speckle < 0.2 ? Block.GRAVEL : flow, 3);
			if (Math.abs(patch - 0.1) < 0.035 && lie.slope < 1.3 && spot.wild() == 1) out[ground - DfTerrain.MIN_Y] = Block.MAGMA;
			return;
		}
		if (biome.contains("badlands") || biome.equals("desert") || biome.equals("mushroom_fields")) {
			if (biome.contains("badlands")) {
				// Minecraft's own rule turns this into bands, and leaves sand where it is flat.
				layer(out, ground, Block.TERRACOTTA, 34);
				if (lie.drop < 3) layer(out, ground, Block.RED_SAND, 2);
			} else if (biome.equals("desert")) {
				boolean stony = relief.erg(x, z) < 0.35;
				if (lie.slope > 1.4 || stony && (lie.drop > 2 || lie.rise < 3 && patch > 0.35)) {
					layer(out, ground, Block.SANDSTONE, 8 + lie.drop);
				} else if (stony && patch < -0.4) {
					layer(out, ground, speckle < 0.4 ? Block.GRAVEL : Block.COARSE_DIRT, 1);
				}
			}
			return;
		}
		double steepest = mount > 0.3 ? 1.1 + 0.75 * mix[Relief.WET] : 1.6;
		boolean sheer = lie.slope > steepest || lie.drop > 4;
		// The side away from the sun keeps its snow further down. South is where z grows.
		double over = ground - spot.snowLine() - 9 * patch + 7 * Noise.clamp(lie.shade, -1.2, 1.2);
		if (over > -12 && mount > 0.05) {
			boolean holds = lie.slope < 1.3 + Noise.clamp(over / 80, 0, 0.7) && lie.drop < 6;
			if (over > 0 && holds) {
				strip(out, ground, rock);
				Block snow = biome.equals("frozen_peaks") && patch > 0.4 ? Block.PACKED_ICE : Block.SNOW;
				layer(out, ground, snow, over > 14 ? 3 : 1);
				return;
			}
			strip(out, ground, rock);
			if (!sheer && patch < -0.35) layer(out, ground, Block.GRAVEL, 2);
			if (holds && relief.patches(3 * x, 3 * z) < 0.55 + over / 10) out[ground + 1 - DfTerrain.MIN_Y] = Block.SNOW_COVER;
			return;
		}
		if (sheer) {
			strip(out, ground, rock);
			if (mix[Relief.WET] > 0.45 && mix[Relief.HEAT] > 0.3 && patch > 0.5 && speckle < 0.6) {
				out[ground - DfTerrain.MIN_Y] = Block.MOSSY_COBBLESTONE;
			}
			return;
		}
		if (lie.rise > 5 && (mount > 0.15 || mix[Relief.HILLS] > 0.4)) {
			// Scree gathers below the walls.
			strip(out, ground, rock);
			layer(out, ground, speckle < 0.55 ? Block.GRAVEL : speckle < 0.8 ? Block.COBBLESTONE : rock.apply(ground), 2);
			return;
		}
		if (biome.equals("stony_peaks")) {
			strip(out, ground, rock);
			if (lie.slope < 1.05 && patch > 0.55 - 0.9 * mix[Relief.WET]) {
				layer(out, ground, Block.DIRT, 2);
				out[ground - DfTerrain.MIN_Y] = speckle < 0.2 ? Block.COARSE_DIRT : Block.GRASS;
			} else if (patch < -0.35) {
				layer(out, ground, Block.GRAVEL, 2);
			}
			return;
		}
		if (mount > 0.15 && lie.slope > 0.8 && speckle < (lie.slope - 0.6) * 0.9 || biome.equals("windswept_hills") && lie.slope > 0.55 && patch > 0.75 - 0.35 * lie.slope) {
			strip(out, ground, rock);
			if (speckle < 0.1) out[ground - DfTerrain.MIN_Y] = Block.COBBLESTONE;
			return;
		}
		if (biome.startsWith("windswept_") && !isSoil(out[ground - DfTerrain.MIN_Y])) {
			// Soil stays wherever it cannot slide off.
			layer(out, ground, Block.DIRT, 3);
			out[ground - DfTerrain.MIN_Y] = Block.GRASS;
		}
		Block top = switch (biome) {
			case "taiga", "snowy_taiga" -> patch > 0.42 ? Block.PODZOL : patch < -0.62 ? Block.COARSE_DIRT : null;
			case "forest", "birch_forest", "old_growth_birch_forest" -> patch > 0.68 ? Block.PODZOL : patch < -0.72 ? Block.COARSE_DIRT : null;
			case "dark_forest", "dappled_forest" -> patch > 0.5 ? Block.PODZOL : patch < -0.6 ? Block.COARSE_DIRT : null;
			case "jungle", "sparse_jungle" -> patch > 0.62 ? Block.MOSS : patch < -0.6 ? Block.PODZOL : null;
			case "bamboo_jungle" -> patch > 0.05 ? Block.PODZOL : null;
			case "snowy_plains" -> mix[Relief.ICE] < 0.6 ? patch > 0.4 ? Block.GRAVEL : patch < -0.45 ? Block.COARSE_DIRT : null : patch > -0.2 ? Block.SNOW : null;
			case "windswept_hills", "windswept_forest" -> patch < -0.55 ? Block.COARSE_DIRT : patch > 0.6 ? Block.PODZOL : null;
			case "savanna", "savanna_plateau" -> patch > 0.42 ? Block.COARSE_DIRT : null;
			case "windswept_gravelly_hills" -> patch > -0.1 ? Block.GRAVEL : patch < -0.5 ? Block.STONE : null;
			case "meadow" -> patch < -0.78 ? Block.COARSE_DIRT : null;
			case "swamp" -> ground <= DfTerrain.SEA_LEVEL + 40 && patch > 0.35 ? Block.MUD : null;
			default -> null;
		};
		if (top == Block.GRAVEL || top == Block.STONE || top == Block.MUD) {
			layer(out, ground, top, 2);
		} else if (top != null && out[ground - DfTerrain.MIN_Y] != Block.AIR) {
			out[ground - DfTerrain.MIN_Y] = top;
		}
	}

	/** Rock in the open is never of one piece, and soil on a slope is thin. */
	private static void weather(Relief relief, DfTerrain.Spot spot, Lie lie, IntFunction<Block> rock, Block[] out) {
		int ground = spot.column().groundY();
		for (int y = ground; y >= ground - Math.min(lie.drop, 24); y--) {
			Block block = out[y - DfTerrain.MIN_Y];
			if (block == Block.DIRT && y < ground - 1) block = rock.apply(y);
			double blotch = relief.blotch(spot.x(), y, spot.z());
			if (blotch > 0.34) {
				block = switch (block) {
					case STONE -> blotch > 0.6 ? Block.COBBLESTONE : Block.ANDESITE;
					case ANDESITE -> blotch > 0.6 ? Block.COBBLESTONE : Block.STONE;
					case TUFF -> blotch > 0.6 ? Block.COBBLESTONE : Block.ANDESITE;
					case SLATE, BASALT -> blotch > 0.6 ? Block.COARSE_BASALT : Block.TUFF;
					case COARSE_BASALT, GABBRO -> Block.BASALT;
					case GRANITE -> Block.PACKED_MUD;
					case PACKED_MUD -> Block.GRANITE;
					case CHALK -> Block.DIORITE;
					case DIORITE -> Block.CHALK;
					default -> block;
				};
			}
			out[y - DfTerrain.MIN_Y] = block;
		}
	}

	/** Bares the rock. */
	private static void strip(Block[] out, int ground, IntFunction<Block> rock) {
		for (int y = ground; y > ground - 11; y--) {
			Block block = out[y - DfTerrain.MIN_Y];
			if (block != Block.AIR && isSoil(block)) out[y - DfTerrain.MIN_Y] = rock.apply(y);
		}
	}

	private static boolean isSoil(Block block) {
		return switch (block) {
			case GRASS, DIRT, COARSE_DIRT, PODZOL, MUD, SAND, SNOW, PACKED_ICE -> true;
			default -> false;
		};
	}

	private static void layer(Block[] out, int top, Block block, int depth) {
		for (int y = top; y > top - depth; y--) {
			if (out[y - DfTerrain.MIN_Y] != Block.AIR) out[y - DfTerrain.MIN_Y] = block;
		}
	}
}
