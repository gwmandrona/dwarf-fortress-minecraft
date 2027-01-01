package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/**
 * Draws the generated terrain without starting Minecraft: the exported tiles, the whole map, a close-up and a slice
 * through the ground. Arguments: output folder, then optionally a folder of exports and the name of one.
 */
public final class TerrainPreview {
	private TerrainPreview() {
	}

	public static void main(String[] args) throws IOException {
		File out = new File(args[0]);
		out.mkdirs();
		DfWorld world = args.length > 2 ? new ExportLibrary(Path.of(args[1])).load(args[2]) : SyntheticWorld.create();
		DfTerrain terrain = new DfTerrain(world, 1);
		int tile = terrain.scale().blocksPerTile();
		int blocks = Math.max(world.width(), world.height()) * tile;
		int west = terrain.scale().blockX(0);
		int north = terrain.scale().blockZ(0);

		BufferedImage tiles = new BufferedImage(world.width() * 16, world.height() * 16, BufferedImage.TYPE_INT_RGB);
		for (int y = 0; y < tiles.getHeight(); y++) {
			for (int x = 0; x < tiles.getWidth(); x++) {
				tiles.setRGB(x, y, tileColour(world.tile(x / 16, y / 16), x % 16, y % 16));
			}
		}
		ImageIO.write(tiles, "png", new File(out, "export-tiles.png"));
		map(terrain, west, north, blocks, 1040, new File(out, "map.png"));

		int[] centre = terrain.centreOf(args.length > 2 ? new Coord(world.width() / 2, world.height() / 2) : new Coord(42, 24));
		map(terrain, centre[0] - 768, centre[1] - 768, 1536, 1024, new File(out, "close-up.png"));
		slice(terrain, centre[0] - 700, centre[1], new File(out, "slice.png"));
	}

	private static void map(DfTerrain terrain, int west, int north, int blocks, int size, File file) throws IOException {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
		double step = (double) blocks / size;
		IntStream.range(0, size).parallel().forEach(py -> {
			for (int px = 0; px < size; px++) {
				int x = west + (int) (px * step);
				int z = north + (int) (py * step);
				Column c = terrain.column(x, z);
				int reach = Math.max(1, (int) step);
				int slope = c.groundY() - terrain.column(x - reach, z - reach).groundY();
				double light = c.isWater() ? 1 - (c.waterY() - c.groundY()) / 90.0 : 1 + Math.clamp(slope / (double) reach * 0.45, -0.45, 0.35);
				image.setRGB(px, py, shade(colour(c), light));
			}
		});
		ImageIO.write(image, "png", file);
	}

	private static void slice(DfTerrain terrain, int west, int z, File file) throws IOException {
		int width = 1400;
		int height = DfTerrain.MAX_Y - DfTerrain.MIN_Y;
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Block[] column = new Block[height];
		for (int px = 0; px < width; px++) {
			Column c = terrain.column(west + px, z);
			terrain.fill(west + px, z, c, column);
			for (int i = 0; i < height; i++) {
				image.setRGB(px, height - 1 - i, column[i] == Block.AIR && i + DfTerrain.MIN_Y > c.groundY() ? 0xa8c8f0 : colour(column[i]));
			}
		}
		ImageIO.write(image, "png", file);
	}

	private static int shade(int rgb, double light) {
		int r = (int) Math.clamp((rgb >> 16 & 255) * light, 0, 255);
		int g = (int) Math.clamp((rgb >> 8 & 255) * light, 0, 255);
		int b = (int) Math.clamp((rgb & 255) * light, 0, 255);
		return r << 16 | g << 8 | b;
	}

	private static int tileColour(WorldTile tile, int px, int py) {
		boolean river = (tile.riverDirs() & WorldTile.RIVER_NORTH) != 0 && py <= 8 && Math.abs(px - 8) < 2
			|| (tile.riverDirs() & WorldTile.RIVER_SOUTH) != 0 && py >= 8 && Math.abs(px - 8) < 2
			|| (tile.riverDirs() & WorldTile.RIVER_WEST) != 0 && px <= 8 && Math.abs(py - 8) < 2
			|| (tile.riverDirs() & WorldTile.RIVER_EAST) != 0 && px >= 8 && Math.abs(py - 8) < 2;
		if (tile.biome().isOcean()) {
			return shade(0x3f76e4, 0.5 + tile.elevation() / 200.0);
		}
		if (tile.lake() || river) {
			return 0x4a8cf0;
		}
		String biome = tile.biome().ordinal() == 0 ? BiomeMapper.mountain(150 + (tile.elevation() - 200) / 2, BiomeTraits.Climate.TEMPERATE, 50, 50)
			: BiomeMapper.land(tile.biome(), tile.evilness(), tile.savagery());
		return tile.peak() == WorldTile.Peak.VOLCANO ? 0xff5a10 : tile.road() && py == 8 ? 0x5a4020 : biomeColour(biome);
	}

	private static int colour(Column c) {
		return switch (c.feature()) {
			case OCEAN, LAKE, RIVER, POND -> 0x4a80e8;
			case ROAD, BRIDGE -> 0x5a4020;
			case CRATER -> 0xff5a10;
			case BEACH -> 0xe8dca0;
			case LAND -> biomeColour(c.biome());
		};
	}

	private static int biomeColour(String biome) {
		return switch (biome.substring("minecraft:".length())) {
			case "snowy_plains", "ice_spikes", "snowy_slopes", "frozen_peaks", "jagged_peaks" -> 0xf0f4f8;
			case "snowy_taiga", "grove" -> 0xa8c4b8;
			case "stony_peaks", "stony_shore" -> 0x9a9a98;
			case "meadow" -> 0x7fb873;
			case "cherry_grove" -> 0xe6a8c8;
			case "windswept_hills", "windswept_forest", "windswept_gravelly_hills" -> 0x86a57c;
			case "taiga", "old_growth_spruce_taiga", "old_growth_pine_taiga" -> 0x4d7a52;
			case "forest", "flower_forest", "birch_forest", "dappled_forest", "old_growth_birch_forest" -> 0x4f9440;
			case "dark_forest" -> 0x35602a;
			case "pale_garden" -> 0x8d938d;
			case "swamp", "mangrove_swamp" -> 0x5a6a3a;
			case "jungle", "sparse_jungle", "bamboo_jungle" -> 0x3da81c;
			case "savanna", "savanna_plateau", "windswept_savanna" -> 0xb8ae58;
			case "desert" -> 0xe4d694;
			case "badlands", "wooded_badlands", "eroded_badlands" -> 0xc8682c;
			default -> 0x8fbc58;
		};
	}

	private static int colour(Block block) {
		return switch (block) {
			case AIR -> 0x181420;
			case WATER, WATERFALL, WATERFALL_TOP -> 0x3f76e4;
			case LAVA -> 0xff6a10;
			case MAGMA -> 0x8a3010;
			case BEDROCK -> 0x303030;
			case GRASS, MOSS -> 0x6aa84f;
			case DIRT, COARSE_DIRT, PODZOL, MUD, ROAD -> 0x86603f;
			case SAND, SANDSTONE -> 0xdccf9a;
			case RED_SAND, TERRACOTTA -> 0xb8602c;
			case SNOW, SNOW_COVER, PACKED_ICE, BLUE_ICE -> 0xf4f8ff;
			case STONE, COBBLESTONE, MOSSY_COBBLESTONE, GRAVEL, CLAY -> 0x808080;
			case LIMESTONE -> 0x8c6c5c;
			case CHALK, DIORITE -> 0xd0d0cc;
			case ANDESITE, TUFF -> 0x70756e;
			case BASALT, COARSE_BASALT, SLATE -> 0x4a4a50;
			case GRANITE -> 0x9a6a58;
			case GABBRO, OBSIDIAN -> 0x2a2630;
			case MYCELIUM -> 0x9078a0;
			case CRIMSON_NYLIUM -> 0xa02030;
			case BRIDGE -> 0xb08850;
			default -> 0xf0e040;
		};
	}
}
