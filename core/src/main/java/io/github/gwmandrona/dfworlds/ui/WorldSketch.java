package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.stream.IntStream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The whole world drawn small, in the faded inks of an old map.
 *
 * @param originX the pixel column of block 0, which is near the middle of the map
 * @param originY the pixel row of block 0
 * @param pixels opaque colors, row by row from the north-west corner
 */
public record WorldSketch(int width, int height, int blocksPerPixel, int originX, int originY, int[] pixels) {
	private static final int LONGEST_SIDE = 600;
	private static final int INK = 0xff4a3420;

	public static WorldSketch of(DfWorld world, DfTerrain terrain) {
		WorldScale scale = WorldScale.of(world);
		int blocks = Math.max(world.width(), world.height()) * scale.blocksPerTile();
		int step = 16;
		while (blocks / step > LONGEST_SIDE) step *= 2;
		int width = world.width() * scale.blocksPerTile() / step;
		int height = world.height() * scale.blocksPerTile() / step;
		int west = scale.blockX(0) + step / 2;
		int north = scale.blockZ(0) + step / 2;
		int blocksPerPixel = step;
		Column[] columns = new Column[width * height];
		IntStream.range(0, height).parallel().forEach(y -> {
			for (int x = 0; x < width; x++) columns[y * width + x] = sample(terrain, west + x * blocksPerPixel, north + y * blocksPerPixel, blocksPerPixel);
		});
		int[] pixels = new int[width * height];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				Column here = columns[y * width + x];
				boolean sea = isSea(here);
				int fromCoast = 9;
				for (int dy = -4; dy <= 4; dy++) {
					for (int dx = -4; dx <= 4; dx++) {
						int nx = x + dx, ny = y + dy;
						if (nx < 0 || ny < 0 || nx >= width || ny >= height || isSea(columns[ny * width + nx]) == sea) continue;
						fromCoast = Math.min(fromCoast, Math.max(Math.abs(dx), Math.abs(dy)));
					}
				}
				boolean coast = !sea && fromCoast == 1;
				if (coast) {
					pixels[y * width + x] = INK;
				} else if (sea) {
					// Lines that follow the shore, as old charts have them.
					pixels[y * width + x] = fromCoast == 2 || fromCoast == 4 ? 0xff9fab9c : 0xffb9bfa8;
				} else {
					Column northWest = x > 0 && y > 0 ? columns[(y - 1) * width + x - 1] : here;
					double light = 1 + Math.clamp((here.groundY() - northWest.groundY()) / (double) blocksPerPixel * 0.5, -0.32, 0.18);
					pixels[y * width + x] = shade(color(here), light);
				}
			}
		}
		return new WorldSketch(width, height, blocksPerPixel, -scale.blockX(0) / step, -scale.blockZ(0) / step, pixels);
	}

	/** Compressed, for sending. */
	public byte[] pack() {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
			for (int value : new int[] {width, height, blocksPerPixel, originX, originY}) out.writeInt(value);
			for (int pixel : pixels) {
				out.writeByte(pixel >> 16);
				out.writeShort(pixel);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return bytes.toByteArray();
	}

	public static WorldSketch unpack(byte[] packed) {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(packed))))) {
			int width = in.readInt(), height = in.readInt(), blocksPerPixel = in.readInt(), originX = in.readInt(), originY = in.readInt();
			if (width < 1 || height < 1 || width > LONGEST_SIDE || height > LONGEST_SIDE || blocksPerPixel < 1) {
				throw new IOException("Not a world map: " + width + " x " + height);
			}
			int[] pixels = new int[width * height];
			for (int i = 0; i < pixels.length; i++) pixels[i] = 0xff000000 | in.readUnsignedByte() << 16 | in.readUnsignedShort();
			return new WorldSketch(width, height, blocksPerPixel, originX, originY, pixels);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Rivers and roads are thinner than a pixel, so any part of one counts. */
	private static Column sample(DfTerrain terrain, int x, int z, int size) {
		Column middle = terrain.column(x, z);
		for (int corner = 0; corner < 4 && middle.feature() == Column.Feature.LAND; corner++) {
			Column other = terrain.column(x + (corner % 2 * 2 - 1) * size / 4, z + (corner / 2 * 2 - 1) * size / 4);
			if (other.feature() == Column.Feature.RIVER || other.feature() == Column.Feature.ROAD) return other;
		}
		return middle;
	}

	private static boolean isSea(Column column) {
		return column.feature() == Column.Feature.OCEAN;
	}

	private static int shade(int color, double light) {
		int r = (int) Math.clamp((color >> 16 & 255) * light, 0, 255);
		int g = (int) Math.clamp((color >> 8 & 255) * light, 0, 255);
		int b = (int) Math.clamp((color & 255) * light, 0, 255);
		return 0xff000000 | r << 16 | g << 8 | b;
	}

	private static int color(Column column) {
		return switch (column.feature()) {
			case OCEAN, LAKE, RIVER -> 0x7d99a0;
			case ROAD, BRIDGE -> 0x7a5530;
			case CRATER -> 0xb8482a;
			case BEACH -> 0xddcb98;
			case LAND -> switch (column.biome().substring("minecraft:".length())) {
				case "snowy_plains", "ice_spikes", "snowy_slopes", "frozen_peaks", "jagged_peaks" -> 0xe9e4d2;
				case "snowy_taiga", "grove" -> 0xbfc4ac;
				case "stony_peaks" -> 0xa89c86;
				case "taiga", "old_growth_spruce_taiga", "old_growth_pine_taiga" -> 0x8d9a6c;
				case "forest", "flower_forest", "birch_forest", "old_growth_birch_forest" -> 0x95a468;
				case "dark_forest" -> 0x7a8a55;
				case "pale_garden" -> 0xaaa68f;
				case "swamp", "mangrove_swamp" -> 0x8c8a5c;
				case "jungle", "sparse_jungle", "bamboo_jungle" -> 0x85a052;
				case "savanna", "windswept_savanna" -> 0xc4b170;
				case "desert" -> 0xe0cd92;
				case "badlands", "eroded_badlands" -> 0xc08a58;
				case "cherry_grove", "meadow" -> 0xc2b48c;
				default -> 0xb9bd80;
			};
		};
	}
}
