package io.github.gwmandrona.dfworlds.beast;

import io.github.gwmandrona.dfworlds.beast.Bones.*;
import java.util.*;

/**
 * The picture on a beast's body: scales, feathers, cracked stone or flames in its own color. Each box of {@link Bones} gets a
 * place of its own on it, laid out as Minecraft does.
 */
public final class Hide {
	private static final int WIDTH = 256;

	private final Form form;
	private final int color;
	private final int other;
	private final int pattern;
	private final int seed;

	private int height;
	private int[] pixels = new int[0];
	private int[] glow = new int[0];
	private final List<int[]> places = new ArrayList<>();

	private Hide(Form form) {
		this.form = form;
		color = Shades.of(form);
		seed = form.twist();
		Random dice = new Random(seed ^ 0x5DEECE66DL);
		other = mix(color, dice.nextBoolean() ? 0xF2E8D0 : dice.nextBoolean() ? 0x15121A : Shades.of(Shades.names().get(dice.nextInt(Shades.names().size()))), 0.45);
		pattern = dice.nextInt(4);
	}

	public static Hide of(Form form, List<Part> bones) {
		Hide hide = new Hide(form);
		hide.paint(bones);
		return hide;
	}

	public int width() { return WIDTH; }
	public int height() { return height; }
	/** Row by row, as alpha, red, green and blue. */
	public int[] pixels() { return pixels; }
	/** The same, but only what shines in the dark. The rest is clear. */
	public int[] glow() { return glow; }
	/** Where the picture of each box begins, as x and y, for all boxes of all parts in order. */
	public List<int[]> places() { return places; }

	private void paint(List<Part> bones) {
		List<Box> boxes = bones.stream().flatMap(p -> p.boxes().stream()).toList();
		int x = 0, y = 0, row = 0;
		for (Box box : boxes) {
			int w = 2 * (box.w() + box.d()), h = box.d() + box.h();
			if (x + w > WIDTH) {
				x = 0;
				y += row;
				row = 0;
			}
			places.add(new int[] {x, y});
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
		face(box.skin(), x + d, y, w, d, Side.TOP, number);
		face(box.skin(), x + d + w, y, w, d, Side.BOTTOM, number);
		face(box.skin(), x, y + d, d, h, Side.AROUND, number);
		face(box.skin(), x + d, y + d, w, h, Side.FRONT, number);
		face(box.skin(), x + d + w, y + d, d, h, Side.AROUND, number);
		face(box.skin(), x + 2 * d + w, y + d, w, h, Side.AROUND, number);
	}

	private enum Side { TOP, BOTTOM, AROUND, FRONT }

	private void face(Skin skin, int x0, int y0, int w, int h, Side side, int number) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int at = (y0 + y) * WIDTH + x0 + x;
				int argb = switch (skin) {
					case HIDE -> body(x, y, w, h, side, number, color);
					case LIMB -> body(x, y, w, h, side, number, mix(color, 0x101010, 0.16));
					case SHELL -> shell(x, y, w, h, number);
					case HORN -> horn(x, y, h, number);
					case CLAW -> mix(horn(x, y, h, number), 0xFF1A1512, 0.45) | 0xFF000000;
					case THORN -> 0xFF000000 | mix(0xEFE6CF, 0x9C8B68, noise(x, y, number) * 0.5 + (side == Side.TOP ? 0.3 : 0));
					case MOUTH -> 0xFF000000 | mix(0x3A0D12, 0x7C2329, noise(x, y, number) * 0.7);
					case EYE -> eye(x, y, w, h, side);
					case WING -> wing(x, y, w, h);
				};
				pixels[at] = argb;
				if (skin == Skin.EYE && side == Side.FRONT || form.stuff() == Stuff.FLAME && skin != Skin.MOUTH) glow[at] = argb;
				else if (form.stuff() == Stuff.COAL && (skin == Skin.HIDE || skin == Skin.LIMB) && isCrack(x, y, number, 0.035)) glow[at] = 0xFFFF6A1A;
			}
		}
	}

	// --- Bodies -------------------------------------------------------------------------------------------------------

	private int body(int x, int y, int w, int h, Side side, int number, int base) {
		int rgb = base;
		int alpha = 255;
		// Light comes from above, and each face is a little darker at its edges, so that boxes do not run together.
		double shade = side == Side.TOP ? 0.06 : side == Side.BOTTOM ? -0.22 : 0.02 - 0.2 * y / Math.max(1, h);
		if (x == 0 || x == w - 1) shade -= 0.06;
		double rough = noise(x, y, number) - 0.5, soft = smooth(x, y, 5, number) - 0.5;
		if (form.stuff() == Stuff.FLESH) {
			rgb = patterned(x, y, h, side, number, base);
			switch (form.cover()) {
				case SCALES -> {
					int size = form.texture().equals("jagged") ? 3 : 4, line = y / size, step = (x + line % 2 * (size / 2)) % size;
					shade += y % size == size - 1 ? -0.24 : step == 0 ? -0.14 : y % size == 0 ? 0.1 : 0;
				}
				case FEATHERS -> {
					int line = (y + (x / 3) % 2 * 2) % 6;
					shade += line == 5 ? -0.26 : line == 0 ? 0.14 : x % 3 == 1 ? -0.09 : 0.02;
				}
				case HAIR -> shade += (noise(x, y / 4, number) - 0.5) * 0.42 + (noise(x, y / 2 + 7, number) - 0.5) * 0.14;
				case SKIN -> {
					shade += soft * 0.24;
					if (form.texture().equals("warty") && noise(x / 2, y / 2, number + 5) > 0.88) shade += (x + y) % 2 == 0 ? 0.24 : 0.08;
					if (form.texture().equals("glossy") && noise((x - y + 64) / 3, 3, number) > 0.8) shade += 0.18;
					if (form.texture().equals("wrinkled") && smooth(x * 2, y, 3, number) > 0.68) shade -= 0.18;
				}
				case CHITIN -> shade += y % 6 == 5 ? -0.3 : y % 6 == 0 ? 0.2 : y % 6 == 1 ? 0.09 : rough * 0.06;
			}
			shade += rough * 0.09;
		} else {
			switch (form.stuff()) {
				case STONE, SALT, AMBER, CORAL -> {
					shade += rough * 0.26 + soft * 0.24;
					if (isCrack(x, y, number, 0.045)) shade -= 0.34;
					if (form.stuff() == Stuff.CORAL && noise(x / 2, y / 2, number) > 0.78) shade -= 0.25;
					if (form.stuff() == Stuff.SALT && noise(x, y, number + 9) > 0.9) shade += 0.25;
					if (form.stuff() == Stuff.AMBER) alpha = 235;
				}
				case COAL -> {
					shade += rough * 0.3;
					if (isCrack(x, y, number, 0.035)) return 0xFFFF6A1A;
				}
				case METAL -> {
					int px = x % 9, py = y % 9;
					shade += px == 0 || py == 0 ? -0.3 : px == 1 || py == 1 ? 0.24 : (px == 7 && py == 7 || px == 2 && py == 7) ? -0.24 : rough * 0.07 + ((x + y) % 13 < 2 ? 0.14 : 0);
				}
				case GEM -> {
					// Facets that each catch the light in their own way.
					int a = Math.floorDiv(x + y, 5), b = Math.floorDiv(x - y, 5);
					shade += (noise(a, b, number) - 0.5) * 0.75 + (Math.floorMod(x + y, 5) == 0 ? 0.28 : 0);
				}
				case GLASS, ICE -> {
					alpha = form.stuff() == Stuff.GLASS ? 150 : 205;
					int slant = Math.floorMod(x + y + number * 3, 17);
					shade += slant < 2 ? 0.4 : slant == 4 ? 0.22 : soft * 0.2;
					if (x == 0 || y == 0 || x == w - 1 || y == h - 1) alpha = 230;
				}
				case WATER, STEAM -> {
					double thick = smooth(x, y, 6, number);
					alpha = form.stuff() == Stuff.WATER ? 185 : form.matter().equals("shadow") || form.matter().equals("smoke") ? 170 + (int) (thick * 70) : 80 + (int) (thick * 130);
					shade += (thick - 0.5) * 0.4 + (form.stuff() == Stuff.WATER && noise(x / 3, y, number) > 0.85 ? 0.3 : 0);
				}
				case SNOW, ASH -> shade += rough * 0.12 + soft * 0.3;
				case MUD, FILTH -> {
					shade += soft * 0.55 + rough * 0.14;
					if (form.stuff() == Stuff.FILTH && noise(x / 2, y / 2, number + 3) > 0.8) rgb = mix(rgb, 0x9AA64A, 0.45);
					if (y > h / 2 && noise(x, 1, number) > 0.75) shade -= 0.2;
				}
				case FLAME -> {
					double heat = Math.clamp(smooth(x, y + number * 5, 5, number) * 0.9 + (side == Side.TOP ? 0 : 0.35 * y / Math.max(1, h)) + rough * 0.2, 0, 1);
					return 0xFF000000 | (heat > 0.6 ? mix(0xF9A01E, 0xFFF0A0, (heat - 0.6) / 0.4) : mix(0x9E1E08, 0xF9A01E, heat / 0.6));
				}
				default -> { }
			}
		}
		return alpha << 24 | lit(rgb, shade);
	}

	/** Living things are paler below, and some have stripes, spots or a dark back. */
	private int patterned(int x, int y, int h, Side side, int number, int base) {
		if (side == Side.BOTTOM || side != Side.TOP && y > h * 0.72 + smooth(x, 0, 4, number) * 3 - 1 && h > 7) return mix(base, 0xF0E2C4, 0.38);
		return switch (pattern) {
			case 1 -> Math.floorMod((side == Side.TOP ? y : x) + (int) (smooth(x, y, 4, number) * 5), 11) < 4 ? other : base;
			case 2 -> smooth(x, y, 4, seed & 0xFFF) > 0.66 ? other : base;
			case 3 -> side == Side.TOP || y < h / 4 ? other : base;
			default -> base;
		};
	}

	private int shell(int x, int y, int w, int h, int number) {
		if (form.stuff() != Stuff.FLESH) return body(x, y, w, h, Side.AROUND, number, mix(color, 0x101010, 0.25));
		int plate = 8, line = y / plate, px = (x + line % 2 * plate / 2) % plate, py = y % plate;
		int rgb = mix(mix(color, 0x6A4A2C, 0.55), other, noise(x / plate, line, number) * 0.25);
		double ring = Math.max(Math.abs(px - 3.5), Math.abs(py - 3.5));
		return 0xFF000000 | lit(rgb, px == 0 || py == 0 ? -0.38 : 0.18 - ring * 0.07 + (noise(x, y, number) - 0.5) * 0.08);
	}

	private int horn(int x, int y, int h, int number) {
		if (form.stuff() != Stuff.FLESH) return body(x, y, 99, h, Side.AROUND, number, mix(color, form.stuff() == Stuff.FLAME ? 0xFFFFFF : 0x101010, 0.3));
		int rgb = mix(0xD9C9A3, 0x4B3B2A, form.twist() % 3 == 0 ? 0.85 : 0.2);
		return 0xFF000000 | lit(rgb, (y % 3 == 2 ? -0.22 : 0.05) + (noise(x, y, number) - 0.5) * 0.12);
	}

	private int eye(int x, int y, int w, int h, Side side) {
		if (side != Side.FRONT) return 0xFF1C1512;
		int[] irises = {0xF2C81E, 0xE8431C, 0x7FE04A, 0xF4F0E0, 0x4AC8E8, 0xC04AE8};
		int iris = irises[Math.floorMod(seed / 7, irises.length)];
		// A slit for some, and a round pupil for others.
		boolean slit = seed % 2 == 0;
		double middle = (w - 1) / 2.0, dx = Math.abs(x - middle), dy = Math.abs(y - (h - 1) / 2.0);
		boolean pupil = w <= 2 ? x == w - 1 && y == h - 1 : slit ? dx <= 0.5 : dx <= w / 5.0 && dy <= h / 5.0;
		return 0xFF000000 | (pupil ? 0x120C0C : lit(iris, -0.1 * dx));
	}

	private int wing(int x, int y, int w, int h) {
		// x runs along the wing, and y from its front edge to the back.
		int dark = mix(color, 0x101010, 0.25);
		return switch (form.wings()) {
			case FEATHERED, NONE -> {
				int feather = x / 4;
				if (y >= h - 1 - (feather * 7 % 3) || y > h - 4 && x % 4 == 3) yield 0;
				int rgb = y > h / 2 ? dark : y > h / 4 ? color : other;
				yield 0xFF000000 | lit(form.stuff() == Stuff.FLAME ? mix(0xE0560E, 0xFFD040, (double) y / h) : rgb, x % 4 == 3 ? -0.25 : x % 4 == 1 ? 0.1 : 0);
			}
			case SKIN -> {
				int finger = x % 10;
				int hem = (int) (Math.sin(finger / 10.0 * Math.PI) * 3.5);
				if (y >= h - hem) yield 0;
				yield 0xFF000000 | lit(finger == 0 ? dark : mix(color, 0x8A3A34, form.stuff() == Stuff.FLESH ? 0.3 : 0), finger == 0 ? -0.1 : (smooth(x, y, 5, 3) - 0.5) * 0.25 - 0.12);
			}
			case LACY -> {
				// Veins with nothing between them but a shimmer.
				double edge = Math.abs(y - h / 2.0) / (h / 2.0), along = (double) Math.min(x, w - 1 - x) / 5;
				if (edge > Math.min(1, along + 0.35)) yield 0;
				boolean vein = y == h / 3 || x % 6 == 0 && y > h / 4 || (x + y * 2) % 11 == 0 || edge > 0.86;
				yield vein ? 0xFF000000 | dark : (x + y) % 2 == 0 ? 0xFF000000 | mix(color, 0xE8F4F4, 0.7) : 0;
			}
		};
	}

	// --- Colors and noise ----------------------------------------------------------------------------------------------

	private boolean isCrack(int x, int y, int number, double width) { return Math.abs(smooth(x, y, 7, number + 40) - 0.5) < width; }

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

	private static int mix(int a, int b, double part) {
		int mixed = 0;
		for (int shift = 0; shift <= 16; shift += 8) mixed |= (int) Math.round((a >> shift & 0xFF) * (1 - part) + (b >> shift & 0xFF) * part) << shift;
		return mixed;
	}

	private static int lit(int rgb, double by) { return by >= 0 ? mix(rgb, 0xFFFFFF, Math.min(1, by)) : mix(rgb, 0x000000, Math.min(1, -by)); }
}
