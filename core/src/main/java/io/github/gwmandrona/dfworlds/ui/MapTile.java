package io.github.gwmandrona.dfworlds.ui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** A square of the land a player has explored, seen from above. Each block is a color of Minecraft's own maps, or 0 if unexplored. */
public final class MapTile {
	/** Blocks along each side. */
	public static final int SIZE = 256;

	private final byte[] colors;

	public MapTile() {
		this(new byte[SIZE * SIZE]);
	}

	private MapTile(byte[] colors) {
		this.colors = colors;
	}

	/** The tile that a block is in, along one axis. */
	public static int indexOf(int block) {
		return Math.floorDiv(block, SIZE);
	}

	/** Takes any block coordinates, and looks only at where they are within a tile. */
	public byte get(int x, int z) {
		return colors[index(x, z)];
	}

	/** Returns true if that changed anything. */
	public boolean set(int x, int z, byte color) {
		int index = index(x, z);
		if (colors[index] == color) {
			return false;
		}
		colors[index] = color;
		return true;
	}

	private static int index(int x, int z) {
		return Math.floorMod(z, SIZE) * SIZE + Math.floorMod(x, SIZE);
	}

	/** Compressed, for saving. */
	public byte[] pack() {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DeflaterOutputStream out = new DeflaterOutputStream(bytes)) {
			out.write(colors);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		return bytes.toByteArray();
	}

	public static MapTile unpack(byte[] packed) throws IOException {
		try (InflaterInputStream in = new InflaterInputStream(new ByteArrayInputStream(packed))) {
			byte[] colors = in.readNBytes(SIZE * SIZE);
			if (colors.length < SIZE * SIZE) {
				throw new IOException("The map tile is cut short");
			}
			return new MapTile(colors);
		}
	}
}
