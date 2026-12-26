package io.github.gwmandrona.dfworlds.monster;

import io.github.gwmandrona.dfworlds.monster.Body.*;
import java.util.*;

/** Paints the picture on a monster's body. Each box gets a place of its own on it, laid out as Minecraft does. */
public final class Painter {
	public static final int WIDTH = 512;

	private enum Side { TOP, BOTTOM, LEFT, FRONT, RIGHT, BACK }

	private final int seed;
	/** What a surface shows here and there besides its own color, such as verdigris on bronze. */
	private final int stain;
	private final List<int[]> places = new ArrayList<>();
	private int height;
	private int[] pixels = new int[0];
	private int[] glow = new int[0];

	private Painter(Body body) {
		seed = body.twist() * 31 + body.breed().ordinal();
		stain = body.breed().colors(body.twist()).other();
	}

	public static Painter of(Body body) {
		Painter painter = new Painter(body);
		painter.paint(body.parts().stream().flatMap(p -> p.boxes().stream()).toList());
		return painter;
	}

	public int height() { return height; }
	/** Row by row, as alpha, red, green and blue. */
	public int[] pixels() { return pixels; }
	/** The same, but only what shines in the dark. The rest is clear. */
	public int[] glow() { return glow; }
	/** Where the picture of each box begins, as x and y, for all boxes of all parts in order. */
	public List<int[]> places() { return places; }

	private void paint(List<Box> boxes) {
		// The highest first, or a lot of the picture would stay empty.
		List<Integer> order = new ArrayList<>();
		for (int i = 0; i < boxes.size(); i++) {
			order.add(i);
			places.add(null);
		}
		order.sort(Comparator.comparingInt(i -> -boxes.get(i).h() - boxes.get(i).d()));
		int x = 0, y = 0, row = 0;
		for (int i : order) {
			Box box = boxes.get(i);
			int w = 2 * (box.w() + box.d()), h = box.d() + box.h();
			if (x + w > WIDTH) {
				x = 0;
				y += row;
				row = 0;
			}
			places.set(i, new int[] {x, y});
			x += w;
			row = Math.max(row, h);
		}
		height = 64;
		while (height < y + row) height *= 2;
		pixels = new int[WIDTH * height];
		glow = new int[WIDTH * height];
		for (int i = 0; i < boxes.size(); i++) paint(boxes.get(i), places.get(i)[0], places.get(i)[1], i);
	}

	private void paint(Box box, int x, int y, int number) {
		int w = box.w(), h = box.h(), d = box.d();
		face(box, x + d, y, w, d, Side.TOP, number);
		face(box, x + d + w, y, w, d, Side.BOTTOM, number);
		face(box, x, y + d, d, h, Side.LEFT, number);
		face(box, x + d, y + d, w, h, Side.FRONT, number);
		face(box, x + d + w, y + d, d, h, Side.RIGHT, number);
		face(box, x + 2 * d + w, y + d, w, h, Side.BACK, number);
	}

	private void face(Box box, int x0, int y0, int w, int h, Side side, int number) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int at = (y0 + y) * WIDTH + x0 + x, argb = pixel(box, x, y, w, h, side, number);
				pixels[at] = argb;
				boolean looks = box.grain() == Grain.EYE ? side == Side.FRONT : box.grain() == Grain.SIDE_EYE && (side == Side.LEFT || side == Side.RIGHT);
				if (looks && (argb & 0xFFFFFF) != 0x0E0A0A) glow[at] = argb;
			}
		}
	}

	private int pixel(Box box, int x, int y, int w, int h, Side side, int number) {
		int base = box.color(), rgb = base;
		boolean upright = side != Side.TOP && side != Side.BOTTOM;
		// Light comes from above, and gathers less in the corners.
		double shade = side == Side.TOP ? 0.07 : side == Side.BOTTOM ? -0.24 : 0.05 - 0.2 * y / Math.max(1, h);
		if (w > 4 && (x == 0 || x == w - 1) || h > 4 && upright && y == h - 1) shade -= 0.07;
		double rough = noise(x, y, number) - 0.5, soft = smooth(x, y, 6, number) - 0.5;
		switch (box.grain()) {
			case SCALES -> {
				// Scales like diamonds, each with a light upper edge, and larger on large parts.
				int size = Math.min(w, h) >= 12 ? 6 : 4, a = x + y + number, b = x - y + 512;
				int up = Math.floorMod(a, size), down = Math.floorMod(b, size);
				shade += up == size - 1 || down == 0 ? -0.17 : up == 0 || down == size - 1 ? 0.1 : 0;
				shade += (noise(Math.floorDiv(a, size), Math.floorDiv(b, size), number + 11) - 0.5) * 0.24 + soft * 0.14;
				if (side == Side.TOP || upright && y < h * 0.3 + smooth(x, 3, 5, number) * h * 0.2) rgb = mix(rgb, stain, 0.4);
			}
			case SCUTES -> {
				int band = upright && side != Side.FRONT && side != Side.BACK ? x : y;
				shade += Math.floorMod(band, 5) == 4 ? -0.28 : Math.floorMod(band, 5) == 0 ? 0.14 : rough * 0.06;
				shade += soft * 0.1;
			}
			case SKIN -> {
				shade += soft * 0.2 + rough * 0.07;
				if (noise(x / 2, y / 2, number + 5) > 0.965) shade -= 0.12;
				rgb = mix(rgb, 0xB5503C, Math.max(0, smooth(x, y, 9, number + 21) - 0.6) * 0.4);
			}
			case FUR -> {
				shade += (noise(x, y / 4, number) - 0.5) * 0.36 + (noise(x, y / 2 + 7, number) - 0.5) * 0.16;
				if (upright && y >= h - 2 && noise(x, 1, number) > 0.5) shade -= 0.2;
			}
			case HAIR -> {
				shade += (noise(x, y / 7, number) - 0.5) * 0.4 + rough * 0.08;
				if (upright && h > 5 && y >= h - 1 - (int) (noise(x, 2, number) * 3)) return 0;
			}
			case DOWN -> {
				// Rows of round tips, each half a feather further than the last.
				int line = Math.floorDiv(y, 5), px = Math.floorMod(x + line % 2 * 3, 6), py = Math.floorMod(y, 5), low = px == 0 || px == 5 ? 2 : px == 1 || px == 4 ? 3 : 4;
				shade += py == low ? -0.14 : py == low - 1 ? 0.05 : py > low ? -0.03 : 0;
				if (noise(Math.floorDiv(x + line % 2 * 3, 6), line, number) > 0.82) rgb = mix(rgb, stain, 0.35);
				shade += rough * 0.05;
			}
			case QUILL -> {
				return quill(base, x, y, w, h, side, number);
			}
			case HORN -> {
				// Darker and smoother towards the tip, with rings below.
				double up = upright ? 1 - (double) y / Math.max(1, h) : side == Side.TOP ? 1 : 0;
				shade += (upright && Math.floorMod(y, 3) == 2 ? -0.16 : 0.03) + rough * 0.1;
				rgb = mix(rgb, 0x2A221C, up * 0.25);
			}
			case BRONZE -> {
				shade += rough * 0.07 + soft * 0.16;
				if (w > 5 && h > 5) {
					if (x == 0 || y == 0) shade += 0.22;
					if (x == w - 1 || y == h - 1) shade -= 0.22;
					if ((x == 2 || x == w - 3) && (y == 2 || y == h - 3)) shade += 0.3;
					if ((x == 2 || x == w - 3) && (y == 3 || y == h - 2)) shade -= 0.2;
				}
				int slant = Math.floorMod(x + y + number * 5, 23);
				if (slant < 2) shade += 0.12;
				// Rain runs down it, and leaves green streaks that begin at the top.
				double streak = smooth(x, 0, 3, number + 60), depth = upright ? (double) y / h : 0.1;
				if (streak * 1.1 + rough * 0.25 > 0.62 + depth * 0.4 || smooth(x, y, 5, number + 80) > 0.8) rgb = mix(rgb, stain, 0.7);
				if (h > 9 && w > 9 && Math.abs(smooth(x, y, 9, number + 40) - 0.5) < 0.02) shade -= 0.3;
			}
			case IRON -> {
				shade += rough * 0.1 + (Math.floorMod(x - y + 64, 11) < 2 ? 0.14 : 0);
				if (x == 0 || y == 0 || x == w - 1 || y == h - 1) shade += 0.16;
				if (smooth(x, y, 4, number) > 0.8) rgb = mix(rgb, 0x7A4326, 0.5);
			}
			case WOOD -> {
				shade += (noise(upright ? x : y, (upright ? y : x) / 6, number) - 0.5) * 0.4 + rough * 0.1;
				if (noise(x / 3, y / 4, number + 9) > 0.93) rgb = mix(rgb, 0x5E7A3A, 0.6);
			}
			case LEATHER -> {
				shade += soft * 0.3 + rough * 0.12;
				// Stitches along the edge, and a ragged hem.
				if (w > 6 && h > 6 && (x == 1 || x == w - 2) && y % 3 == 1) rgb = mix(rgb, 0xD9C79C, 0.55);
				if (upright && h > 8 && y >= h - 1 - (int) (smooth(x, 1, 2, number) * 4)) return 0;
			}
			case TOOTH -> shade += rough * 0.1 - (side == Side.TOP ? 0.15 : 0);
			case GUMS -> shade += rough * 0.2;
			case STONE -> {
				shade += rough * 0.22 + soft * 0.34;
				if (Math.abs(smooth(x, y, 7, number + 40) - 0.5) < 0.04) shade -= 0.26;
				if (side == Side.TOP && soft > 0.12) rgb = mix(rgb, 0x5E7A3A, 0.6);
			}
			case EYE, SIDE_EYE -> {
				boolean looks = box.grain() == Grain.EYE ? side == Side.FRONT : side == Side.LEFT || side == Side.RIGHT;
				if (!looks) return 0xFF17100E;
				return eye(base, x, y, w, h);
			}
		}
		return 0xFF000000 | lit(rgb, shade);
	}

	private static int eye(int iris, int x, int y, int w, int h) {
		double dx = Math.abs(x - (w - 1) / 2.0), dy = Math.abs(y - (h - 1) / 2.0);
		if (w >= 6) {
			// A single large one: white around, then the iris, then the pupil with a glint.
			if (dx > w / 2.0 - 1 && dy > h / 2.0 - 1) return 0xFF17100E;
			if (x == (w - 1) / 2 - 1 && y == (h - 1) / 2 - 1) return 0xFFFFFFFF;
			if (dx <= 1 && dy <= 1) return 0xFF0E0A0A;
			if (dx <= 2.5 && dy <= 2.5) return 0xFF000000 | lit(iris, dy > 1.5 ? -0.15 : 0.1);
			return 0xFF000000 | (noise(x, y) ? 0xE6C9B8 : 0xF3EBDC);
		}
		boolean pupil = w == 1 ? h > 2 && y == h / 2 : w == 2 ? x == 1 && y >= h / 2 : dx < 1;
		return 0xFF000000 | (pupil ? 0x0E0A0A : lit(iris, y == 0 ? -0.12 : 0.05));
	}

	private static boolean noise(int x, int y) { return (x * 7 + y * 13) % 5 == 0; }

	/** Runs from its root at y = 0 to its tip, or along x if it is wider than long. */
	private int quill(int base, int x, int y, int w, int h, Side side, int number) {
		if (side != Side.TOP && side != Side.BOTTOM) return 0;
		// The back of a box is at the upper edge of its picture.
		double along = 1 - (double) y / Math.max(1, h - 1), out = Math.abs(x - (w - 1) / 2.0) / (w / 2.0);
		if (along > 0.8 && out > 1 - (along - 0.8) * 4.2) return 0;
		// Here and there the vane is split.
		if (out > 0.55 && noise(x < w / 2 ? 0 : 1, y / 2, number) > 0.9) return 0;
		int rgb = along > 0.72 ? mix(base, stain, 0.85) : along > 0.45 && Math.floorMod(y, 7) < 2 ? mix(base, stain, 0.45) : base;
		double shade = (Math.abs(x - (w - 1) / 2.0) < 0.6 ? -0.2 : (Math.floorMod(x + y, 3) == 0 ? -0.06 : 0.02)) + (side == Side.BOTTOM ? -0.12 : 0) - (x == 0 ? 0.12 : 0);
		return 0xFF000000 | lit(rgb, shade);
	}

	private double noise(int x, int y, int number) {
		int n = x * 374761393 + y * 668265263 + number * 1274126177 + seed * 1911520717;
		n = (n ^ n >>> 13) * 1103515245;
		return ((n ^ n >>> 16) & 0xFFFF) / 65535.0;
	}

	/** Noise in patches about so many pixels wide. */
	private double smooth(int x, int y, int size, int number) {
		int cx = Math.floorDiv(x, size), cy = Math.floorDiv(y, size);
		double fx = (double) Math.floorMod(x, size) / size, fy = (double) Math.floorMod(y, size) / size;
		fx = fx * fx * (3 - 2 * fx);
		fy = fy * fy * (3 - 2 * fy);
		double top = noise(cx, cy, number) * (1 - fx) + noise(cx + 1, cy, number) * fx, bottom = noise(cx, cy + 1, number) * (1 - fx) + noise(cx + 1, cy + 1, number) * fx;
		return top * (1 - fy) + bottom * fy;
	}

	static int mix(int a, int b, double part) {
		int mixed = 0;
		for (int shift = 0; shift <= 16; shift += 8) mixed |= (int) Math.round((a >> shift & 0xFF) * (1 - part) + (b >> shift & 0xFF) * part) << shift;
		return mixed;
	}

	static int lit(int rgb, double by) { return by >= 0 ? mix(rgb, 0xFFFFFF, Math.min(1, by)) : mix(rgb, 0x000000, Math.min(1, -by)); }
}
