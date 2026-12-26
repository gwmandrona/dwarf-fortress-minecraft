package io.github.gwmandrona.dfworlds.monster;

import io.github.gwmandrona.dfworlds.monster.Body.*;
import java.util.*;

/** Puts the bodies of the legendary monsters together. {@link Poser} moves the parts by their names. */
final class Sculptor {
	private static final int IVORY = 0xE4D9BC, GUMS = 0x6E2226, TONGUE = 0x9C3A3E, WOOD = 0x6B4E33, IRON = 0x8F959C, ROPE = 0x9A8258;

	private final Breed breed;
	private final int twist;
	private final Random dice;
	private final int main;
	private final int other;
	private final int third;
	private final List<Part> parts = new ArrayList<>();
	private final Map<String, Integer> names = new HashMap<>();

	Sculptor(Breed breed, int twist) {
		this.breed = breed;
		this.twist = twist;
		// Neighboring seeds give nearly the same first numbers, so they are spread out.
		dice = new Random(twist * 0x9E3779B97F4A7C15L);
		Breed.Colors colors = breed.colors(twist);
		main = colors.main();
		other = colors.other();
		third = colors.third();
	}

	Body sculpt() {
		switch (breed) {
			case DRAGON -> dragon();
			case HYDRA -> hydra();
			case ROC -> roc();
			case COLOSSUS -> colossus();
			case GIANT -> giant();
			case CYCLOPS -> cyclops();
			case ETTIN -> ettin();
			case MINOTAUR -> minotaur();
		}
		return new Body(breed, twist, List.copyOf(parts), Map.copyOf(names));
	}

	private int part(int parent, String name, double x, double y, double z, double xr, double yr, double zr) {
		parts.add(new Part(name, parent, (float) x, (float) y, (float) z, (float) xr, (float) yr, (float) zr, new ArrayList<>()));
		names.putIfAbsent(name, parts.size() - 1);
		return parts.size() - 1;
	}

	private int part(int parent, String name, double x, double y, double z) { return part(parent, name, x, y, z, 0, 0, 0); }

	private void box(int part, Grain grain, int color, double x, double y, double z, int w, int h, int d) {
		parts.get(part).boxes().add(new Box(grain, color, (float) x, (float) y, (float) z, w, h, d));
	}

	/** A box with its middle at x = 0. */
	private void mid(int part, Grain grain, int color, double y, double z, int w, int h, int d) { box(part, grain, color, -w / 2.0, y, z, w, h, d); }

	private int between(int low, int high) { return low + dice.nextInt(high - low + 1); }

	private static String side(int side) { return side < 0 ? "r" : "l"; }

	private static int dark(int color) { return Painter.lit(color, -0.18); }

	/**
	 * A row of boxes that shrink towards the tip, each bent a little further than the last.
	 *
	 * @param up   the first bend and that of all others, in radians
	 * @param out  the same to the side
	 */
	private int horn(int on, int color, double x, double y, double z, int thick, int joints, int length, double up, double bendUp, double out, double bendOut) {
		int last = on;
		for (int i = 0; i < joints; i++) {
			boolean first = i == 0;
			int size = Math.max(1, thick - i * thick / joints);
			last = part(last, "horn", first ? x : 0, first ? y : -length + 0.7, first ? z : 0, first ? up : bendUp, 0, first ? out : bendOut);
			box(last, Grain.HORN, color, -size / 2.0, -length, -size / 2.0, size, length, size);
		}
		return last;
	}

	/** Teeth along both edges of a jaw. @param down 1 if they point down, -1 if up */
	private void teeth(int on, double half, double y, double front, int number, double step, int longest, int down) {
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < number; i++) {
				int length = i == 0 ? longest : i % 2 == 0 ? Math.max(1, longest - 1) : 1;
				box(on, Grain.TOOTH, IVORY, side * half - 0.5, down > 0 ? y : y - length, front + i * step, 1, length, 1);
			}
		}
	}

	/**
	 * A leg whose foot stands flat on the ground, whatever its joints do above.
	 *
	 * @param high  how far its root is above the ground
	 * @param upper angle of the thigh, and lower that of the shin, both seen from straight down
	 */
	private int leg(int body, String name, double x, double y, double z, double high, int thick, int thigh, double upper, double lower, int foot, Grain grain, int color, int claw, int toes) {
		int leg = part(body, "leg." + name, x, y, z, upper, 0, 0);
		int slim = Math.max(3, thick * 2 / 3);
		box(leg, grain, color, -thick / 2.0, -thick * 0.45, -thick * 0.6, thick, thigh + (int) (thick * 0.45), (int) (thick * 1.25));
		box(leg, grain, color, -thick / 2.0 + 1, thigh * 0.6, -thick * 0.45, thick - 2, (int) (thigh * 0.4) + 3, thick);
		double left = (high - thigh * Math.cos(upper) - foot) / Math.cos(lower);
		int shin = part(leg, "shin." + name, 0, thigh, 0, lower - upper, 0, 0);
		box(shin, grain, color, -slim / 2.0, -2, -slim / 2.0, slim, (int) Math.ceil(left) + 3, slim);
		box(shin, grain, color, -slim / 2.0 - 0.5, -2.5, -slim / 2.0 - 1, slim + 1, (int) (left / 2) + 1, slim);
		int sole = part(shin, "foot." + name, 0, left, 0, -lower, 0, 0);
		int wide = thick;
		box(sole, grain, color, -wide / 2.0, 0, -wide * 0.7, wide, foot, (int) (wide * 1.25));
		for (int toe = 0; toe < toes; toe++) {
			double at = toes == 1 ? 0 : (toe / (toes - 1.0) - 0.5) * (wide - 2.5);
			double ahead = -wide * 0.7 - 3 - (toe > 0 && toe < toes - 1 ? 1 : 0);
			box(sole, grain, dark(color), at - 1.5, foot - 3.5, ahead, 3, 3, 5);
			box(sole, Grain.HORN, claw, at - 1, foot - 2.6, ahead - 3, 2, 2, 4);
			box(sole, Grain.HORN, claw, at - 0.5, foot - 1.4, ahead - 4.5, 1, 1, 3);
		}
		return leg;
	}

	// --- Dragon -------------------------------------------------------------------------------------------------------

	private void dragon() {
		int horn = dice.nextBoolean() ? 0x3A2F2A : 0xCDBB92, thorn = dark(other);
		double high = 27;
		int body = part(-1, "body", 0, Body.GROUND - high, 0);
		int chest = part(body, "chest", 0, 0, 2);
		mid(chest, Grain.SCALES, main, -23, -34, 30, 28, 24);
		mid(chest, Grain.SCALES, main, -26, -30, 22, 5, 26);
		mid(chest, Grain.SCALES, main, -20, -39, 23, 21, 7);
		mid(chest, Grain.SCUTES, third, -15, -40, 17, 18, 5);
		mid(chest, Grain.SCUTES, third, 3, -36, 22, 4, 30);
		int belly = part(body, "belly", 0, 0, -10);
		mid(belly, Grain.SCALES, main, -21, 0, 27, 24, 22);
		mid(belly, Grain.SCUTES, third, 2, -1, 19, 3, 24);
		mid(belly, Grain.SCALES, main, -23.5, 0, 17, 4, 22);
		int hips = part(body, "hips", 0, 0, 10);
		mid(hips, Grain.SCALES, main, -20, 0, 26, 23, 17);
		mid(hips, Grain.SCALES, main, -18, 14, 20, 18, 7);
		mid(hips, Grain.SCUTES, third, 1.5, 0, 16, 3, 17);
		for (int side = -1; side <= 1; side += 2) {
			// Shoulders and haunches.
			box(chest, Grain.SCALES, main, side > 0 ? 11 : -19, -18, -31, 8, 19, 17);
			box(hips, Grain.SCALES, main, side > 0 ? 9 : -17, -14, -1, 8, 17, 17);
			// Ribs show under the hide.
			for (int rib = 0; rib < 3; rib++) box(belly, Grain.SCALES, dark(main), side > 0 ? 13 : -14, -13 + rib, 3 + rib * 7, 1, 13, 3);
			leg(chest, "f" + side(side), side * 15, -4, -22, high + 4, 10, 14, 0.45, -0.32, 5, Grain.SCALES, main, horn, 4);
			leg(hips, "h" + side(side), side * 14, -5, 8, high + 5, 12, 15, -0.5, 0.42, 5, Grain.SCALES, main, horn, 4);
		}
		ridge(chest, thorn, -26, -28, 24, 4, 5, 8);
		ridge(belly, thorn, -23.5, 0, 20, 3, 8, 8);
		ridge(hips, thorn, -20, 1, 18, 3, 7, 6);

		int last = chest;
		double[] bend = {-0.72, -0.24, 0.02, 0.24, 0.3, 0.2};
		for (int i = 0; i < bend.length; i++) {
			int w = 18 - i, h = 18 - i;
			last = part(last, "neck" + i, 0, i == 0 ? -12 : 0, i == 0 ? -34 : -10, bend[i], 0, 0);
			mid(last, Grain.SCALES, main, -h / 2.0, -12, w, h, 14);
			mid(last, Grain.SCUTES, third, h / 2.0 - 2, -12.5, w - 5, 3, 13);
			ridge(last, thorn, -h / 2.0, -11, 11, 2, 7 - i / 2, 6 - i / 2);
		}
		int head = part(last, "head", 0, -1, -10, 0.3, 0, 0);
		mid(head, Grain.SCALES, main, -8, -13, 16, 12, 15);
		mid(head, Grain.SCALES, main, -9.5, -11, 11, 3, 12);
		// The snout narrows in two steps, with a ridge along it.
		mid(head, Grain.SCALES, main, -5, -22, 13, 7, 10);
		mid(head, Grain.SCALES, main, -4, -29, 10, 6, 8);
		mid(head, Grain.SCALES, dark(main), -6.4, -21, 5, 2, 12);
		mid(head, Grain.GUMS, GUMS, 1.2, -27, 8, 1, 14);
		teeth(head, 4.3, 1.6, -28.4, 4, 2, 4, 1);
		teeth(head, 5.8, 1.6, -20.4, 4, 2, 2, 1);
		for (int side = -1; side <= 1; side += 2) {
			box(head, Grain.SCALES, dark(main), side * 3 - 1.5, -5.2, -29.4, 3, 3, 3);
			box(head, Grain.GUMS, 0x1A0E0C, side * 3 - 0.5, -4.2, -29.6, 1, 1, 1);
			box(head, Grain.SIDE_EYE, 0xFFB41E, side > 0 ? 7.4 : -8.4, -5.6, -11.6, 1, 3, 4);
			box(head, Grain.EYE, 0xFFB41E, side * 6.8 - 1, -5.6, -13.6, 2, 3, 1);
			int brow = part(head, "brow", side * 6.5, -7, -12, 0.2, side * -0.1, side * 0.15);
			box(brow, Grain.SCALES, dark(main), -2.5, -2, -3.5, 5, 3, 10);
			horn(head, horn, side * 5, -7, -1, 5, 5, 7, -1.05, -0.12, side * 0.42, side * -0.13);
			horn(head, horn, side * 7, -2, 0, 3, 3, 5, -1.25, 0.1, side * 0.95, side * -0.1);
			horn(head, horn, side * 6.5, 2, -1, 2, 2, 4, -1.5, 0.1, side * 1.4, side * -0.1);
		}
		int jaw = part(head, "jaw", 0, 2.5, -4, 0.12, 0, 0);
		mid(jaw, Grain.SCALES, main, -0.5, -7, 13, 5, 8);
		mid(jaw, Grain.SCUTES, third, 0.2, -16, 10, 3, 10);
		mid(jaw, Grain.SCUTES, third, 0.4, -23, 8, 3, 8);
		mid(jaw, Grain.GUMS, TONGUE, -0.8, -19, 4, 1, 14);
		teeth(jaw, 3.4, 0.6, -22.4, 6, 2.4, 3, -1);
		horn(jaw, horn, 0, 3, -20, 2, 2, 4, 2.6, 0.2, 0, 0);

		last = hips;
		for (int i = 0; i < 11; i++) {
			int size = Math.max(3, 18 - (int) (i * 1.55));
			last = part(last, "tail" + i, 0, i == 0 ? -8 : i < 3 ? 0.8 : 0.3, i == 0 ? 17 : 9.4, i == 0 ? -0.3 : i < 4 ? -0.05 : i < 9 ? 0.055 : 0.08, i == 0 ? 0 : 0.07, 0);
			mid(last, Grain.SCALES, main, -size / 2.0, 0, size, size, 11);
			if (size > 6) mid(last, Grain.SCUTES, third, size / 2.0 - 1.4, 0, size - 4, 2, 10);
			ridge(last, thorn, -size / 2.0, 1, 9, 2, Math.max(2, 7 - i / 2), Math.max(2, 6 - i / 2));
		}
		for (int side = -1; side <= 1; side++) {
			int blade = part(last, "blade", side, -0.5, 9, 0, side * 0.55, 0);
			mid(blade, Grain.HORN, horn, 0, 0, 4 - Math.abs(side), 2, 11 - Math.abs(side) * 3);
			mid(blade, Grain.HORN, horn, 0.5, 10 - Math.abs(side) * 3, 2 - Math.abs(side), 1, 5);
		}
	}

	/** Thin plates on a back, each cut to a point. */
	private void ridge(int on, int color, double top, double from, double length, int number, int high, int deep) {
		for (int i = 0; i < number; i++) {
			int plate = part(on, "plate", 0, top + 1.5, from + (i + 0.5) * length / number, -0.5, 0, 0);
			mid(plate, Grain.HORN, color, -high, -deep / 2.0, 2, high, deep);
			if (high > 3) mid(plate, Grain.HORN, color, -high - 2.5, -deep / 2.0 + 1, 2, 3, Math.max(1, deep - 3));
			if (high > 5) mid(plate, Grain.HORN, color, -high - 5, -deep / 2.0 + 2, 1, 3, Math.max(1, deep - 5));
		}
	}

	// --- Hydra --------------------------------------------------------------------------------------------------------

	private void hydra() {
		double high = 21;
		int body = part(-1, "body", 0, Body.GROUND - high, 4);
		int chest = part(body, "chest", 0, 0, 0);
		mid(chest, Grain.SCALES, main, -22, -24, 38, 26, 24);
		mid(chest, Grain.SCALES, main, -25, -21, 28, 5, 24);
		mid(chest, Grain.SCUTES, third, -12, -26, 26, 17, 4);
		mid(chest, Grain.SCUTES, third, 2, -23, 28, 4, 24);
		int hips = part(body, "hips", 0, 0, 0);
		mid(hips, Grain.SCALES, main, -20, 0, 33, 23, 22);
		mid(hips, Grain.SCALES, main, -16, 20, 24, 17, 8);
		mid(hips, Grain.SCUTES, third, 1.5, 0, 22, 3, 20);
		for (int side = -1; side <= 1; side += 2) {
			box(hips, Grain.SCALES, main, side > 0 ? 13 : -21, -13, 1, 8, 15, 16);
			leg(chest, "f" + side(side), side * 19, -4, -13, high + 4, 11, 11, 0.4, -0.3, 5, Grain.SCALES, main, 0x3A2F2A, 3);
			leg(hips, "h" + side(side), side * 18, -4, 11, high + 4, 12, 12, -0.45, 0.4, 5, Grain.SCALES, main, 0x3A2F2A, 3);
		}
		// Fins along the back, in the second color.
		for (int i = 0; i < 6; i++) {
			int on = i < 3 ? chest : hips, fin = part(on, "plate", 0, i < 3 ? -23 : -18.5, i < 3 ? -16 + i * 7 : 3 + (i - 3) * 7, -0.45, 0, 0);
			mid(fin, Grain.SCUTES, other, -9 + Math.abs(i - 2), -3, 1, 10 - Math.abs(i - 2), 8);
			mid(fin, Grain.HORN, dark(other), -12 + Math.abs(i - 2), -3.5, 2, 12 - Math.abs(i - 2), 2);
		}
		// Four necks come out below, and three above and between them.
		for (int h = 0; h < 7; h++) {
			boolean upper = h % 2 == 1;
			double spread = (h - 3) / 3.0, y = upper ? -19 : -11 - Math.abs(spread) * 2;
			int last = chest, joints = 6;
			double rise = (upper ? -1.12 : -0.62) - (h == 3 ? 0.1 : 0) + dice.nextDouble() * 0.14, yaw = -spread * (upper ? 0.85 : 0.72);
			for (int i = 0; i < joints; i++) {
				int size = 12 - i;
				double back = upper ? 0.2 : 0.13 + (h % 4 == 0 ? 0.05 : 0);
				last = part(last, "neck" + h + "." + i, i == 0 ? spread * 15 : 0, i == 0 ? y : 0, i == 0 ? (upper ? -17 : -21) : -9, i == 0 ? rise : i == 1 ? -0.12 : back * (i - 1) * 0.55, i == 0 ? yaw : -yaw * 0.13, 0);
				mid(last, Grain.SCALES, main, -size / 2.0, -10.5, size, size, 12);
				mid(last, Grain.SCUTES, third, size / 2.0 - 1.4, -10.6, size - 3, 2, 11);
				if (i % 2 == 1) {
					int fin = part(last, "plate", 0, -size / 2.0 + 1, -3, -0.5, 0, 0);
					mid(fin, Grain.SCUTES, other, -5, -2.5, 1, 5, 6);
				}
			}
			int head = part(last, "head" + h, 0, -0.5, -9, 0.12, 0, 0);
			mid(head, Grain.SCALES, main, -5, -9, 10, 8, 10);
			mid(head, Grain.SCALES, main, -2.6, -17, 8, 5, 9);
			mid(head, Grain.SCALES, dark(main), -3.6, -15, 4, 2, 8);
			mid(head, Grain.GUMS, GUMS, 1.8, -16, 6, 1, 14);
			teeth(head, 3.4, 2.2, -16.6, 4, 2, 3, 1);
			for (int side = -1; side <= 1; side += 2) {
				box(head, Grain.SIDE_EYE, 0xF4E04A, side > 0 ? 4.5 : -5.5, -3.2, -8.2, 1, 2, 3);
				box(head, Grain.EYE, 0xF4E04A, side * 4 - 1, -3.2, -9.6, 2, 2, 1);
				box(head, Grain.SCALES, other, side * 3.6 - 1.5, -5.8, -9.8, 3, 2, 8);
				int frill = part(head, "frill", side * 4.5, 0, -1, 0, side * 0.75, 0);
				box(frill, Grain.SCUTES, other, side > 0 ? 0 : -7, -5, 0, 7, 9, 1);
				horn(head, 0x3A2F2A, side * 3, -4, -1, 2, 3, 4, -1.0, -0.1, side * 0.35, 0);
			}
			int jaw = part(head, "jaw" + h, 0, 2.8, -3, 0.1 + (h * 5 % 7) * 0.035, 0, 0);
			mid(jaw, Grain.SCUTES, third, 0, -13, 7, 3, 15);
			mid(jaw, Grain.GUMS, TONGUE, -0.7, -12, 3, 1, 10);
			teeth(jaw, 2.6, 0.4, -12.6, 4, 2.4, 2, -1);
		}
		int last = hips;
		for (int i = 0; i < 9; i++) {
			int size = Math.max(3, 19 - i * 2);
			last = part(last, "tail" + i, 0, i == 0 ? -7 : 0.7, i == 0 ? 25 : 8.4, i == 0 ? -0.35 : i < 4 ? -0.02 : 0.07, i == 0 ? 0 : -0.1, 0);
			mid(last, Grain.SCALES, main, -size / 2.0, 0, size, size, 10);
			if (size > 5) mid(last, Grain.SCUTES, third, size / 2.0 - 1.4, 0, size - 4, 2, 9);
			int fin = part(last, "plate", 0, -size / 2.0 + 1, 5, -0.5, 0, 0);
			mid(fin, Grain.SCUTES, other, -Math.max(3, 8 - i), -3, 1, Math.max(3, 8 - i), 6);
		}
	}

	// --- Roc ----------------------------------------------------------------------------------------------------------

	private void roc() {
		int beak = 0x2B272C, skin = third;
		double high = 27, tilt = -0.42;
		int body = part(-1, "body", 0, Body.GROUND - high, 0, tilt, 0, 0);
		mid(body, Grain.DOWN, main, -22, -22, 26, 25, 26);
		mid(body, Grain.DOWN, main, -24, -16, 20, 28, 24);
		mid(body, Grain.DOWN, main, -20, 3, 23, 20, 14);
		mid(body, Grain.DOWN, main, -17, 15, 16, 14, 10);
		mid(body, Grain.DOWN, main, -18, -26, 20, 19, 8);
		int last = body;
		for (int i = 0; i < 3; i++) {
			int w = 18 - i;
			last = part(last, "neck" + i, 0, i == 0 ? -15 : -7, i == 0 ? -20 : 0, i == 0 ? 0.72 : -0.1, 0, 0);
			mid(last, Grain.DOWN, main, -9, -w / 2.0, w, 13, w);
			// A ruff of loose feathers around the neck.
			for (int q = 0; q < 6 && i < 2; q++) {
				double angle = (q + 0.5 * i) * Math.PI / 3;
				int tuft = part(last, "tuft", Math.sin(angle) * w * 0.46, -4, Math.cos(angle) * w * 0.46, -1.25, angle, 0);
				mid(tuft, Grain.QUILL, main, 0, 0, 7, 0, 10);
			}
		}
		int head = part(last, "head", 0, -9, 0, -0.12, 0, 0);
		mid(head, Grain.DOWN, main, -13, -9, 15, 13, 16);
		mid(head, Grain.DOWN, main, -15, -7, 11, 3, 13);
		mid(head, Grain.SKIN, skin, -8, -10.5, 11, 7, 3);
		mid(head, Grain.HORN, beak, -8.5, -17, 8, 5, 8);
		mid(head, Grain.HORN, beak, -7.5, -21, 6, 5, 5);
		int hook = part(head, "hook", 0, -6.5, -20, 0.5, 0, 0);
		mid(hook, Grain.HORN, beak, -0.5, -3.5, 4, 4, 4);
		mid(hook, Grain.HORN, beak, 2.5, -4, 2, 5, 3);
		mid(head, Grain.GUMS, TONGUE, -3.8, -18, 4, 1, 10);
		int jaw = part(head, "jaw", 0, -3, -9, 0.05, 0, 0);
		mid(jaw, Grain.HORN, beak, 0, -9, 6, 2, 10);
		mid(jaw, Grain.HORN, beak, 0.2, -11, 4, 2, 3);
		for (int side = -1; side <= 1; side += 2) {
			box(head, Grain.SIDE_EYE, 0xF0A81E, side > 0 ? 7 : -8, -9.6, -8, 1, 3, 4);
			box(head, Grain.EYE, 0xF0A81E, side * 6 - 1.5, -9.6, -9.8, 3, 3, 1);
			int brow = part(head, "brow", side * 6, -10.5, -8, 0.28, side * -0.2, 0);
			box(brow, Grain.DOWN, dark(main), -2, -1, -3.5, 4, 2, 10);
		}
		for (int i = 0; i < 5; i++) {
			int crest = part(head, "crest", (i - 2) * 2, -13.5, 2 + Math.abs(i - 2) * -1.5, 0.75 - Math.abs(i - 2) * 0.15, (i - 2) * 0.22, 0);
			mid(crest, Grain.QUILL, main, 0, 0, 5, 0, 15 - Math.abs(i - 2) * 2);
		}

		for (int side = -1; side <= 1; side += 2) {
			int thick = 11;
			int leg = part(body, "leg." + side(side), side * 9, -2, -3, 0.25 - tilt, 0, 0);
			box(leg, Grain.DOWN, main, -thick / 2.0, -5, -6, thick, 15, 13);
			box(leg, Grain.DOWN, main, -4, 9, -4, 8, 5, 9);
			for (int q = -1; q <= 1; q++) {
				int tuft = part(leg, "tuft", q * 3, 9, 4, -1.35, 0, 0);
				mid(tuft, Grain.QUILL, main, 0, 0, 5, 0, 9);
			}
			int shin = part(leg, "shin." + side(side), 0, 12, 1, -0.55, 0, 0);
			double left = (high + 2 * Math.cos(tilt) - 12.5 - 4 - 1.5) / Math.cos(0.3);
			box(shin, Grain.SCALES, skin, -2.5, -1, -2.5, 5, (int) Math.ceil(left) + 2, 5);
			int foot = part(shin, "foot." + side(side), 0, left, 0, 0.3, 0, 0);
			box(foot, Grain.SCALES, skin, -3.5, 0, -4, 7, 4, 8);
			for (int toe = -1; toe <= 2; toe++) {
				boolean behind = toe == 2;
				int digit = part(foot, "toe." + side(side), behind ? 0 : toe * 2.5, 1, behind ? 3 : -3, 0, behind ? Math.PI : toe * -0.42, 0);
				box(digit, Grain.SCALES, skin, -1.5, -0.2, -8, 3, 3, 9);
				int claw = part(digit, "claw", 0, 0.5, -7.5, 0.3, 0, 0);
				box(claw, Grain.HORN, 0x17141A, -1, -1, -4, 2, 3, 4);
				box(claw, Grain.HORN, 0x17141A, -0.5, 0.2, -6.2, 1, 2, 3);
			}
			wing(body, side);
		}
		for (int i = -3; i <= 3; i++) {
			int feather = part(body, "fan", i * 1.6, -11 + Math.abs(i) * 0.4, 20, 0.2, i * 0.15, 0);
			mid(feather, Grain.QUILL, main, 0, 0, 10, 0, 34 - Math.abs(i) * 2);
			int cover = part(body, "fan", i * 1.7, -12.5, 18, 0.28, i * 0.13, 0);
			mid(cover, Grain.QUILL, main, 0, 0, 7, 0, 16);
		}
		ground(4);
	}

	/** Three bones with a row of long feathers and two rows of short ones above them. */
	private void wing(int body, int side) {
		int wing = part(body, "wing." + side(side), side * 11, -19, -14);
		box(wing, Grain.DOWN, main, side > 0 ? -2 : -24, -3, -4, 26, 7, 9);
		feathers(wing, side, 0, 24, 4, 27, 30, 0);
		int fore = part(wing, "fore." + side(side), side * 24, 0, 0);
		box(fore, Grain.DOWN, main, side > 0 ? -1 : -26, -2.5, -4, 27, 5, 8);
		feathers(fore, side, 0, 26, 5, 30, 33, 0);
		int hand = part(fore, "hand." + side(side), side * 26, 0, 0);
		box(hand, Grain.DOWN, main, side > 0 ? -1 : -15, -2, -4, 16, 4, 6);
		box(hand, Grain.DOWN, main, side > 0 ? 14 : -22, -1.5, -3.5, 8, 3, 4);
		// The outermost feathers spread like fingers.
		for (int i = 0; i < 7; i++) {
			int finger = part(hand, "finger", side * (3 + i * 2.8), -0.4 + i * 0.12, 0, 0, side * (0.12 + i * 0.2), 0);
			mid(finger, Grain.QUILL, main, 0, 0, 8, 0, 36 - Math.abs(i - 4) * 2);
		}
		feathers(hand, side, 0, 18, 0, 0, 0, 0.3);
	}

	private void feathers(int on, int side, double from, double to, int number, int shortest, int longest, double turn) {
		for (int i = 0; i < number; i++) {
			int feather = part(on, "quill", side * (from + (i + 0.5) * (to - from) / number), 0.2 + i * 0.1, 1, 0.03, side * turn, 0);
			mid(feather, Grain.QUILL, main, 0, 0, 9, 0, shortest + (longest - shortest) * i / Math.max(1, number - 1));
		}
		// The coverts lie on top of them.
		for (int row = 0; row < 2; row++) {
			for (int i = 0; i < 5; i++) {
				int cover = part(on, "quill", side * (from + (i + 0.5 - row * 0.3) * (to - from) / 5), -1.4 - row * 0.9, 1, 0.05 + row * 0.03, side * turn, 0);
				mid(cover, Grain.QUILL, main, 0, 0, 7, 0, 18 - row * 7);
			}
		}
	}

	// --- Those on two legs --------------------------------------------------------------------------------------------

	/**
	 * What sets one kind of giant apart from the next, in pixels.
	 *
	 * @param shoulders from arm to arm
	 * @param stoop     how far it leans forward, in radians
	 * @param gut       how far its belly stands out
	 */
	private record Frame(Grain grain, int color, int thigh, int shin, int thick, int hips, int waist, int shoulders, int torso, int deep, int arm, int armThick, double stoop, int gut) {}

	private Frame frame;
	private int hips, chest;

	/** Legs, a torso with muscles, and arms with hands. Heads and clothes come later. */
	private void giantBody(Frame f, boolean feet) {
		frame = f;
		int foot = 6;
		double upper = -0.12, lower = 0.1;
		double high = f.thigh * Math.cos(upper) + f.shin * Math.cos(lower) + foot;
		hips = part(-1, "body", 0, Body.GROUND - high, 0);
		mid(hips, f.grain, f.color, -6, -f.deep / 2.0 + 1, f.hips, 10, f.deep - 2);
		for (int side = -1; side <= 1; side += 2) {
			String name = side(side);
			int leg = part(hips, "leg." + name, side * (f.hips / 2.0 - f.thick / 2.0 + 1), 0, 0, upper, side * -0.14, side * -0.04);
			box(leg, f.grain, f.color, -f.thick / 2.0, -2, -f.thick / 2.0, f.thick, f.thigh + 2, f.thick);
			box(leg, f.grain, f.color, -f.thick / 2.0 - 0.6, 1, -f.thick / 2.0 - 1, f.thick + 1, f.thigh * 2 / 3, f.thick + 2);
			int shin = part(leg, "shin." + name, 0, f.thigh, 0, lower - upper, 0, 0);
			int slim = f.thick - 2;
			box(shin, f.grain, f.color, -slim / 2.0, -2, -slim / 2.0, slim, f.shin + 3, slim);
			// Knee and calf.
			box(shin, f.grain, f.color, -slim / 2.0 + 1, -3, -slim / 2.0 - 1.5, slim - 2, 5, 3);
			box(shin, f.grain, f.color, -slim / 2.0 + 0.5, 2, -slim / 2.0 + 2, slim - 1, f.shin / 2, slim);
			int sole = part(shin, "foot." + name, 0, f.shin, 0, -lower, 0, side * 0.04);
			if (feet) {
				box(sole, f.grain, f.color, -f.thick / 2.0, 0, -f.thick * 0.75, f.thick, foot, (int) (f.thick * 1.35));
				box(sole, f.grain, f.color, -f.thick / 2.0, 2, -f.thick * 0.75 - 4, f.thick, foot - 2, 5);
				for (int toe = 0; toe < 5; toe++) {
					boolean big = side > 0 ? toe == 0 : toe == 4;
					box(sole, f.grain, dark(f.color), -f.thick / 2.0 + toe * (f.thick - 2) / 4.0, big ? 2 : 3, -f.thick * 0.75 - (big ? 7 : 6), 2, foot - (big ? 2 : 3), 3);
				}
			}
		}
		int belly = part(hips, "belly", 0, -4, 0, f.stoop * 0.4, 0, 0);
		int low = f.torso * 2 / 5, top = f.torso - low;
		mid(belly, f.grain, f.color, -low - 1, -f.deep / 2.0 + 1, f.waist, low + 3, f.deep - 2);
		if (f.gut > 0) {
			mid(belly, f.grain, f.color, -low + 1, -f.deep / 2.0 - f.gut, f.waist - 4, low + 1, f.gut + 3);
			mid(belly, f.grain, f.color, -low + 4, -f.deep / 2.0 - f.gut - 2, f.waist - 9, low - 4, 3);
		}
		chest = part(belly, "chest", 0, -low, 0, f.stoop * 0.6, 0, 0);
		int broad = f.shoulders - 4;
		mid(chest, f.grain, f.color, -top, -f.deep / 2.0, broad, top, f.deep);
		mid(chest, f.grain, f.color, -top + 3, -f.deep / 2.0 + 2, broad - 4, top - 1, f.deep);
		mid(chest, f.grain, f.color, -top - 3, -f.deep / 2.0 + 3, broad * 3 / 5, 4, f.deep - 4);
		for (int side = -1; side <= 1; side += 2) {
			int pec = broad / 2 - 2;
			box(chest, f.grain, f.color, side > 0 ? 0.5 : -pec - 0.5, -top + 3, -f.deep / 2.0 - 1.6, pec, Math.max(5, top / 2), 3);
			String name = side(side);
			int arm = part(chest, "arm." + name, side * (f.shoulders / 2.0 + 0.5), -top + 5, 0, 0.12 - f.stoop, 0, side * -0.13);
			int t = f.armThick, half = f.arm / 2;
			box(arm, f.grain, f.color, -t / 2.0 - 1.5, -5, -t / 2.0 - 1.5, t + 3, 10, t + 3);
			box(arm, f.grain, f.color, -t / 2.0, 0, -t / 2.0, t, half + 1, t);
			box(arm, f.grain, f.color, -t / 2.0 + 0.5, 5, -t / 2.0 - 1, t - 1, half - 6, t);
			int fore = part(arm, "fore." + name, 0, half, 0, -0.32, 0, 0);
			box(fore, f.grain, f.color, -t / 2.0 + 0.5, -2, -t / 2.0 + 0.5, t - 1, half + 2, t - 1);
			box(fore, f.grain, f.color, -t / 2.0 - 0.2, 0, -t / 2.0, t, half / 2 + 1, t);
			int hand = part(fore, "hand." + name, 0, half, 0);
			int palm = t;
			box(hand, f.grain, f.color, -palm / 2.0, -1, -palm / 2.0, palm, palm - 1, palm);
			// Fingers bend around whatever they hold.
			for (int finger = 0; finger < 4; finger++) {
				double at = -palm / 2.0 + 0.2 + finger * (palm - 2.4) / 3;
				int digit = part(hand, "finger", side * (palm / 2.0 - 1.5), palm - 2.4, at + 1, 0, 0, side * 0.45);
				box(digit, f.grain, dark(f.color), side > 0 ? -1.2 : -1.8, 0, -1, 3, 5, 2);
			}
			int thumb = part(hand, "finger", side * -palm / 2.0, 2, -palm / 2.0 + 1, -0.5, 0, side * -0.3);
			box(thumb, f.grain, dark(f.color), -1.5, 0, -1.5, 3, 5, 3);
		}
	}

	/** Hangs from the hips in front, behind and at the sides, in ragged pieces. */
	private void kilt(int color, int belt, int length) {
		int w = frame.hips + 3, d = frame.deep + 1;
		mid(hips, Grain.LEATHER, belt, -7, -d / 2.0 - 0.5, w, 5, d + 1);
		int pieces = 4;
		for (int i = 0; i < pieces; i++) {
			int wide = w / pieces + 2, drop = length - (i * 7 % 5);
			double x = (i + 0.5) * w / pieces - w / 2.0;
			for (int front = -1; front <= 1; front += 2) {
				int piece = part(hips, front < 0 ? "kilt.f" : "kilt.b", x, -3, front * (d / 2.0 + 0.2 + i % 2 * 0.5), front * -0.03, 0, 0);
				mid(piece, Grain.LEATHER, i % 2 == 0 ? color : dark(color), 0, -0.5, wide, drop + (front > 0 ? 1 : 0), 1);
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			int piece = part(hips, "kilt.s", side * (w / 2.0 + 0.3), -3, 0, 0, 0, side * -0.1);
			box(piece, Grain.LEATHER, color, -0.5, 0, -d / 2.0, 1, length - 2, d);
		}
	}

	/** A face with a brow, a nose and a mouth. @return the head */
	private int face(int on, String name, double x, double y, double z, double tilt, int w, int h, int d, int color, int iris, boolean oneEye) {
		int neck = part(on, "neck" + name, x, y, z, 0.2, 0, 0);
		mid(neck, frame.grain, color, -6, -w / 2.0 + 3, w - 4, 9, w - 5);
		int head = part(neck, "head" + name, 0, -4, -1, tilt - 0.2, 0, 0);
		mid(head, frame.grain, color, -h, -d + 3, w, h, d);
		mid(head, frame.grain, color, -h - 1.5, -d + 5, w - 4, 3, d - 4);
		double front = -d + 3;
		mid(head, frame.grain, dark(color), -h * 0.72 - (oneEye ? 3 : 0), front - 1.8, w, 3, 4);
		double nose = -h * (oneEye ? 0.36 : 0.52);
		mid(head, frame.grain, color, nose, front - 3.4, 4, oneEye ? 3 : 5, 4);
		mid(head, frame.grain, dark(color), nose + (oneEye ? 1 : 3), front - 3, 6, 3, 3);
		if (oneEye) {
			mid(head, Grain.EYE, iris, -h * 0.72, front - 1, 9, 6, 2);
		}
		for (int side = -1; side <= 1; side += 2) {
			if (!oneEye) box(head, Grain.EYE, iris, side * w * 0.27 - 1, -h * 0.72 + 2.6, front - 0.6, 2, 2, 1);
			box(head, frame.grain, color, side * w * 0.3 - 2, -h * 0.4, front - 1, 4, 3, 2);
			int ear = part(head, "ear", side * w / 2.0, -h * 0.55, -d / 2.0 + 4, 0, side * -0.5, side * 0.15);
			box(ear, frame.grain, color, side > 0 ? 0 : -3, -2.5, -1, 3, 6, 3);
		}
		mid(head, Grain.GUMS, GUMS, -h * 0.17, front - 0.4, w - 5, 2, 1);
		int jaw = part(head, "jaw" + name, 0, -h * 0.12, -2);
		mid(jaw, frame.grain, color, 0, front + 1.6, w - 2, (int) (h * 0.2) + 1, d - 5);
		return head;
	}

	private void beard(int head, int w, int d, int color, int length) {
		double front = -d + 3;
		int jaw = parts.size() - 1;
		for (int i = 0; i < 5; i++) {
			double at = (i - 2) * w / 5.0;
			int lock = part(jaw, "lock", at, 1, front + 1.4, 0.06, 0, (i - 2) * -0.05);
			mid(lock, Grain.HAIR, i % 2 == 0 ? color : dark(color), 0, -1, w / 5 + 2, length - Math.abs(i - 2) * 3, 3);
		}
		for (int side = -1; side <= 1; side += 2) box(jaw, Grain.HAIR, color, side > 0 ? w / 2.0 - 1.4 : -w / 2.0 - 0.6, -4, front + 2, 2, 9, d / 2);
	}

	private void hair(int head, int w, int h, int d, int color, int length) {
		mid(head, Grain.HAIR, color, -h - 2.4, -d + 3.6, w + 1, 5, d);
		mid(head, Grain.HAIR, dark(color), -h - 3.2, -d + 6, w - 3, 3, d - 4);
		for (int i = 0; i < 5; i++) {
			int lock = part(head, "lock", (i - 2) * w / 5.0, -h, 3, 0.1, 0, (i - 2) * -0.04);
			mid(lock, Grain.HAIR, i % 2 == 0 ? color : dark(color), 0, -1, w / 5 + 2, length - i * 3 % 5, 3);
		}
		for (int side = -1; side <= 1; side += 2) {
			int lock = part(head, "lock", side * (w / 2.0 + 0.2), -h, -d / 2.0 + 6, 0.05, 0, side * -0.06);
			box(lock, Grain.HAIR, color, -1, -1, -2, 2, length - 5, d / 2);
		}
	}

	private void giant() {
		boolean male = Breed.isMale(twist);
		giantBody(new Frame(Grain.SKIN, main, 20, 19, 11, 21, 22, 34, 32, 16, 34, 10, 0.12, 0), true);
		kilt(other, 0x4A3322, 17);
		int hair = third, w = 15, h = 17, d = 15;
		int head = face(chest, "", 0, -21, -2, 0.02, w, h, d, main, 0xE8E0C8, false);
		if (male) beard(head, w, d, hair, 17);
		hair(head, w, h, d, hair, male ? 16 : 28);
		if (!male) wrap(chest, other);
		// The hide of some animal over one shoulder, and a string of skulls and teeth.
		pelt(other);
		for (int i = 0; i < 7; i++) {
			double at = (i - 3) / 3.0;
			int bead = part(chest, "bead", at * 11, -12 - at * at * 6, -9.4 - (1 - at * at) * 0.8, 0.05, 0, at * -0.5);
			if (i == 3) {
				mid(bead, Grain.TOOTH, IVORY, 0, -2.5, 6, 5, 4);
				mid(bead, Grain.TOOTH, dark(IVORY), 4.5, -2.2, 4, 2, 3);
				for (int eye = -1; eye <= 1; eye += 2) box(bead, Grain.GUMS, 0x1A1412, eye * 1.5 - 1, 1.5, -2.7, 2, 2, 1);
			} else {
				mid(bead, Grain.TOOTH, IVORY, 0, -0.5, 2, 5 - i % 2, 1);
			}
		}
		for (int side = -1; side <= 1; side += 2) bracer("fore." + side(side), other, 11, 7, 9);
		tree(names.get("hand.r"));
	}

	private void wrap(int chest, int color) {
		mid(chest, Grain.LEATHER, color, -15, -frame.deep / 2.0 - 2.2, frame.shoulders - 3, 9, frame.deep + 4);
	}

	private void pelt(int color) {
		int top = frame.torso - frame.torso * 2 / 5;
		int front = part(chest, "pelt", frame.shoulders / 4.0, -top - 1, -frame.deep / 2.0 - 1.8, 0, 0, 0.42);
		mid(front, Grain.FUR, color, 0, -0.5, 12, top + 5, 1);
		int back = part(chest, "pelt", frame.shoulders / 4.0, -top - 1, frame.deep / 2.0 + 2, 0, 0, 0.3);
		mid(back, Grain.FUR, color, 0, 0, 15, top + 8, 1);
		box(chest, Grain.FUR, dark(color), frame.shoulders / 4.0 - 7, -top - 4, -frame.deep / 2.0 - 1.5, 15, 4, frame.deep + 4);
	}

	private void bracer(String on, int color, int size, int length, double at) {
		int fore = names.get(on);
		mid(fore, Grain.LEATHER, color, at - 3, -size / 2.0, size, length, size);
		mid(fore, Grain.LEATHER, ROPE, at - 1.5, -size / 2.0 - 0.4, size + 1, 1, size + 1);
		mid(fore, Grain.LEATHER, ROPE, at + 1.5, -size / 2.0 - 0.4, size + 1, 1, size + 1);
	}

	/** A trunk with its roots still on. It is held by the thin end. */
	private void tree(int hand) {
		int club = part(hand, "weapon.r", 0, 5, -1, 0.62, 0, 0);
		mid(club, Grain.WOOD, WOOD, -2.5, -14, 5, 5, 26);
		mid(club, Grain.WOOD, WOOD, -3.5, -32, 7, 7, 20);
		mid(club, Grain.WOOD, WOOD, -4.5, -47, 9, 9, 17);
		mid(club, Grain.WOOD, dark(WOOD), -5.5, -55, 11, 11, 10);
		for (int i = 0; i < 7; i++) {
			double angle = i * Math.PI * 2 / 7 + 0.3;
			int root = part(club, "root", Math.sin(angle) * 4, Math.cos(angle) * 4, -53, 0, 0, -angle);
			int out = part(root, "root", 0, 0, 0, -0.75 - (i % 3) * 0.2, 0, 0);
			box(out, Grain.WOOD, dark(WOOD), -1.5, -1.5, -10, 3, 3, 11);
			int tip = part(out, "root", 0, 0, -9, 0.7, 0, 0);
			box(tip, Grain.WOOD, dark(WOOD), -1, -1, -6, 2, 2, 7);
		}
		for (int i = 0; i < 4; i++) {
			int stub = part(club, "root", 0, 0, -16 - i * 7, 0, 0, i * 2.2);
			int out = part(stub, "root", 0, -2, 0, 0.5, 0, 0);
			box(out, Grain.WOOD, WOOD, -1, -6, -1, 2, 6, 2);
		}
	}

	private void cyclops() {
		giantBody(new Frame(Grain.SKIN, main, 16, 16, 12, 24, 27, 36, 31, 18, 38, 11, 0.42, 5), true);
		kilt(other, 0x4A3322, 14);
		int w = 17, h = 16, d = 16;
		int head = face(chest, "", 0, -19, -6, -0.36, w, h, d, main, 0xD8641E, true);
		int jaw = names.get("jaw");
		mid(jaw, frame.grain, main, -1, -15, 17, 6, 5);
		for (int side = -1; side <= 1; side += 2) {
			box(jaw, Grain.TOOTH, IVORY, side * 5 - 1, -5, -15.4, 2, 5, 2);
			box(jaw, Grain.TOOTH, IVORY, side * 2 - 0.5, -2.5, -15.2, 1, 2, 1);
			int ear = part(head, "ear", side * 8, -9, -4, 0, side * -0.6, side * -0.25);
			box(ear, frame.grain, dark(main), side > 0 ? 0 : -7, -3, -1, 7, 5, 2);
			box(ear, frame.grain, dark(main), side > 0 ? 6 : -10, -2.5, -0.6, 4, 3, 1);
			// Warts and scars, so that the skull is not just a box.
			box(head, frame.grain, dark(main), side * 6 - 1, -17.4 + side, -2 + side * 3, 2, 2, 2);
		}
		mid(head, frame.grain, main, -17.5, -9, 11, 3, 9);
		horn(head, 0x6E6250, 0, -16.5, -9, 4, 2, 4, 0.35, -0.2, 0, 0);
		pelt(0xD9D2C2);
		// Rope around the belly, with a sheep's skull and a bag.
		mid(hips, Grain.LEATHER, ROPE, -8, -11.2, 29, 2, 22);
		int bag = part(hips, "bead", 13, -5, -9, 0, 0.3, -0.1);
		mid(bag, Grain.LEATHER, 0x6B4A2E, 0, -3, 9, 10, 6);
		mid(bag, Grain.LEATHER, ROPE, -1, -1.5, 5, 2, 3);
		int skull = part(hips, "bead", -9, -5, -12, 0.1, 0, 0.1);
		mid(skull, Grain.TOOTH, IVORY, 0, -2, 5, 5, 4);
		mid(skull, Grain.TOOTH, IVORY, 4, -2.5, 3, 5, 3);
		for (int side = -1; side <= 1; side += 2) {
			horn(skull, 0x8A7A5E, side * 2.5, 1, 0, 2, 3, 3, -0.3, -0.5, side * 1.2, side * 0.5);
			bracer("fore." + side(side), 0x5A3E28, 12, 8, 11);
		}
		int stone = part(names.get("hand.r"), "boulder", 0, 13, -2, 0.3, 0.4, 0.2);
		boulder(stone);
	}

	/** The same stone as {@link #ofBoulder}. */
	private void boulder(int part) {
		int gray = 0x7C7B78;
		mid(part, Grain.STONE, gray, -8, -8, 16, 16, 16);
		mid(part, Grain.STONE, gray, -6, -10, 13, 12, 20);
		mid(part, Grain.STONE, gray, -10, -6, 12, 20, 13);
		box(part, Grain.STONE, gray, -10, -5, -6, 20, 11, 12);
	}

	/** What a cyclops throws, by itself. */
	static Body ofBoulder() {
		Sculptor sculptor = new Sculptor(Breed.CYCLOPS, 0);
		int stone = sculptor.part(-1, "boulder", 0, 0, 0);
		sculptor.boulder(stone);
		return new Body(Breed.CYCLOPS, 0, List.copyOf(sculptor.parts), Map.copyOf(sculptor.names));
	}

	private void ettin() {
		giantBody(new Frame(Grain.SKIN, main, 17, 17, 12, 25, 27, 42, 31, 17, 35, 11, 0.2, 3), true);
		kilt(other, 0x3E2A1C, 16);
		int w = 13, h = 15, d = 13;
		// One of them is bald and bearded, the other has a topknot.
		int left = face(chest, "", -9.5, -20, -3, 0.0, w, h, d, main, 0xE6C23A, false);
		beard(left, w, d, third, 13);
		int right = face(chest, "2", 9.5, -20, -3, 0.0, w, h, d, Painter.mix(main, 0xC08060, 0.18), 0xE6C23A, false);
		int jaw = parts.size() - 1;
		for (int side = -1; side <= 1; side += 2) box(jaw, Grain.TOOTH, IVORY, side * 3.5 - 0.5, -3, -10.2, 1, 4, 1);
		mid(right, Grain.HAIR, third, -h - 2.6, -7, 7, 3, 9);
		int knot = part(right, "lock", 0, -h - 2, 0, -0.5, 0, 0);
		mid(knot, Grain.LEATHER, ROPE, -3, -2, 4, 3, 4);
		mid(knot, Grain.HAIR, third, -7, -3, 6, 5, 6);
		int fall = part(knot, "lock", 0, -6, 1, 0.9, 0, 0);
		mid(fall, Grain.HAIR, third, 0, -1, 5, 15, 3);
		// Patched hides, with a strap across.
		mid(chest, Grain.LEATHER, other, -13, -frame.deep / 2.0 - 2, frame.shoulders - 6, 13, frame.deep + 5);
		int strap = part(chest, "pelt", 0, -8, -frame.deep / 2.0 - 2.4, 0, 0, 0.75);
		mid(strap, Grain.LEATHER, 0x3E2A1C, -16, -0.5, 5, 31, 1);
		mid(strap, Grain.BRONZE, 0xA8742F, -3, -1, 6, 6, 1);
		for (int side = -1; side <= 1; side += 2) {
			box(chest, Grain.LEATHER, dark(other), side > 0 ? 14 : -24, -21, -10, 10, 7, 20);
			for (int i = 0; i < 3; i++) horn(chest, 0x5E5444, side * (16 + i * 3), -20 + i, -5 + i * 5, 3, 2, 4, 0, 0, side * (0.2 + i * 0.25), 0);
			bracer("fore." + side(side), 0x4A3322, 12, 7, 9);
		}
		int bone = part(names.get("hand.l"), "weapon.l", 0, 5, -1, 0.5, 0, 0);
		mid(bone, Grain.WOOD, WOOD, -2, -10, 4, 4, 20);
		mid(bone, Grain.WOOD, WOOD, -3.5, -28, 7, 7, 19);
		mid(bone, Grain.WOOD, WOOD, -4.5, -37, 9, 9, 13);
		for (int i = 0; i < 10; i++) {
			int spike = part(bone, "root", 0, 0, -20 - (i / 2) * 3.6, 0, 0, i * 1.9);
			box(spike, Grain.IRON, IRON, -1, -7.5, -1, 2, 5, 2);
		}
		int maul = part(names.get("hand.r"), "weapon.r", 0, 5, -1, 0.5, 0, 0);
		mid(maul, Grain.WOOD, dark(WOOD), -2, -27, 4, 4, 37);
		mid(maul, Grain.STONE, 0x7C7B78, -8, -37, 11, 16, 11);
		mid(maul, Grain.STONE, 0x7C7B78, -6, -39, 9, 12, 15);
		mid(maul, Grain.LEATHER, ROPE, -8.5, -33, 12, 17, 2);
		mid(maul, Grain.LEATHER, ROPE, -3, -28, 6, 6, 4);
	}

	private void minotaur() {
		int horn = dice.nextBoolean() ? 0xD8C9A0 : 0x54483C, hide = other;
		giantBody(new Frame(Grain.FUR, main, 14, 13, 11, 18, 18, 30, 25, 14, 27, 9, 0.3, 0), false);
		for (int side = -1; side <= 1; side += 2) {
			String name = side(side);
			// Legs like those of a bull: the knee bends forward, the hock back, down to a hoof.
			bend("leg." + name, -0.5);
			bend("shin." + name, 0.95);
			int sole = names.get("foot." + name);
			bend("foot." + name, -0.45);
			box(sole, Grain.FUR, main, -4.5, -5, -5, 9, 8, 9);
			for (int half = -1; half <= 1; half += 2) {
				box(sole, Grain.HORN, 0x2E2620, half > 0 ? 0.3 : -5.3, 2, -7, 5, 4, 11);
			}
			for (int i = 0; i < 3; i++) {
				int tuft = part(sole, "lock", (i - 1) * 3, -3, 3.5, -0.3, 0, (i - 1) * -0.2);
				mid(tuft, Grain.HAIR, third, 0, -1, 4, 7, 2);
			}
		}
		ground(6);
		// Bare skin on the chest and the belly.
		int top = 15;
		for (int side = -1; side <= 1; side += 2) box(chest, Grain.SKIN, hide, side > 0 ? 0.5 : -11.5, -top + 3, -frame.deep / 2.0 - 2.2, 11, 7, 2);
		int belly = names.get("belly");
		mid(belly, Grain.SKIN, hide, -11, -frame.deep / 2.0 + 0.3, 12, 11, 2);
		for (int i = 0; i < 3; i++) for (int side = -1; side <= 1; side += 2) box(belly, Grain.SKIN, hide, side > 0 ? 0.4 : -4.4, -10 + i * 3.4, -frame.deep / 2.0 - 0.6, 4, 3, 2);
		kilt(0x5A3A24, 0x3A2618, 12);
		mid(hips, Grain.BRONZE, 0xA8742F, -8, -9.2, 7, 7, 2);

		int neck = part(chest, "neck", 0, -16, -3, 0.3, 0, 0);
		mid(neck, Grain.FUR, main, -6, -8, 15, 12, 14);
		int head = part(neck, "head", 0, -4, -5, -0.42, 0, 0);
		mid(head, Grain.FUR, main, -9, -9, 14, 13, 13);
		mid(head, Grain.FUR, main, -10.5, -8, 10, 3, 10);
		mid(head, Grain.FUR, main, -5.5, -17, 10, 9, 9);
		mid(head, Grain.SKIN, hide, -5, -21, 9, 8, 5);
		mid(head, Grain.FUR, dark(main), -7, -16, 6, 2, 9);
		int jaw = part(head, "jaw", 0, 3, -6, 0.06, 0, 0);
		mid(jaw, Grain.FUR, main, 0, -13, 8, 3, 13);
		teeth(jaw, 3, 0.4, -12.6, 3, 2, 1, -1);
		int ring = part(head, "ring", 0, 1.5, -21.3, 0.2, 0, 0);
		mid(ring, Grain.BRONZE, 0xD0A040, 0, -0.5, 1, 1, 1);
		for (int side = -1; side <= 1; side += 2) {
			box(ring, Grain.BRONZE, 0xD0A040, side > 0 ? 2 : -3, 1, -0.5, 1, 4, 1);
			box(ring, Grain.BRONZE, 0xD0A040, side > 0 ? 0.5 : -2.5, 0, -0.5, 2, 1, 1);
			box(ring, Grain.BRONZE, 0xD0A040, side > 0 ? 0 : -2, 5, -0.5, 2, 1, 1);
			box(head, Grain.GUMS, 0x1A0E0C, side * 2.6 - 1, -2.5, -21.3, 2, 2, 1);
			box(head, Grain.SIDE_EYE, 0xE2341A, side > 0 ? 6.5 : -7.5, -5, -8.6, 1, 2, 3);
			box(head, Grain.EYE, 0xE2341A, side * 5.9 - 1, -5, -9.6, 2, 2, 1);
			box(head, Grain.FUR, dark(main), side * 5.4 - 2, -7.4, -10.4, 4, 2, 5);
			// Out to the side first, then forward and up.
			int root = part(head, "horn", side * 6, -7.5, -3, 0.12, side * 0.15, side * 1.42);
			box(root, Grain.HORN, horn, -2.5, -8, -2.5, 5, 9, 5);
			int bow = part(root, "horn", 0, -7, 0, 0.5, 0, side * -0.55);
			box(bow, Grain.HORN, horn, -2, -7, -2, 4, 8, 4);
			int rise = part(bow, "horn", 0, -6.2, 0, 0.3, 0, side * -0.6);
			box(rise, Grain.HORN, horn, -1.5, -6, -1.5, 3, 7, 3);
			int tip = part(rise, "horn", 0, -5.4, 0, -0.1, 0, side * -0.35);
			box(tip, Grain.HORN, horn, -1, -5, -1, 2, 6, 2);
			int point = part(tip, "horn", 0, -4.5, 0, -0.2, 0, side * -0.1);
			box(point, Grain.HORN, horn, -0.5, -4, -0.5, 1, 4, 1);
			int ear = part(head, "ear", side * 7, -4.5, -2, 0, side * -0.3, side * 0.35);
			box(ear, Grain.FUR, main, side > 0 ? 0 : -8, -2, -1.5, 8, 4, 3);
			bracer("fore." + side(side), 0x3A2618, 10, 6, 6);
		}
		// A mane from the forehead down the back.
		mid(head, Grain.HAIR, third, -12, -9.5, 9, 6, 5);
		int[] drops = {13, 17, 19, 17, 13};
		for (int i = 0; i < 5; i++) {
			int lock = part(neck, "lock", (i - 2) * 3.6, -7, 3 - Math.abs(i - 2) * 0.8, 0.12, 0, (i - 2) * -0.07);
			mid(lock, Grain.HAIR, i % 2 == 0 ? third : dark(third), 0, 0, 5, drops[i], 4);
		}
		for (int side = -1; side <= 1; side += 2) {
			int lock = part(neck, "lock", side * 7.5, -5, -3, 0, 0, side * -0.12);
			box(lock, Grain.HAIR, third, -1.5, 0, -4, 3, 13, 9);
		}
		int last = hips;
		for (int i = 0; i < 4; i++) {
			last = part(last, "tail" + i, 0, i == 0 ? -4 : 0, i == 0 ? 6 : 6, i == 0 ? -0.95 : -0.1, 0, 0);
			mid(last, Grain.FUR, main, -1, 0, 2, 2, 7);
		}
		mid(last, Grain.HAIR, third, -2, 6, 4, 4, 8);
		axe(names.get("hand.r"));
	}

	private void bend(String name, double by) {
		int at = names.get(name);
		Part p = parts.get(at);
		parts.set(at, new Part(p.name(), p.parent(), p.x(), p.y(), p.z(), p.xr() + (float) by, p.yr(), p.zr(), p.boxes()));
	}

	/** Puts the soles of its feet on the ground, whatever the joints above them do. */
	private void ground(int foot) {
		Part body = parts.get(0);
		double angle = body.xr(), down = 0;
		for (String name : List.of("leg.r", "shin.r", "foot.r")) {
			Part p = parts.get(names.get(name));
			down += p.y() * Math.cos(angle) - p.z() * Math.sin(angle);
			angle += p.xr();
		}
		parts.set(0, new Part(body.name(), -1, body.x(), (float) (Body.GROUND - down - foot), body.z(), body.xr(), 0, 0, body.boxes()));
	}

	/** Two blades and a spike on a long shaft. */
	private void axe(int hand) {
		int axe = part(hand, "weapon.r", 0, 4, -1, 0.45, 0, 0);
		mid(axe, Grain.WOOD, dark(WOOD), -1.5, -34, 3, 3, 52);
		mid(axe, Grain.LEATHER, 0x5A3E28, -2, -5, 4, 4, 12);
		mid(axe, Grain.IRON, IRON, -2.5, -32, 5, 5, 8);
		mid(axe, Grain.IRON, IRON, -1, -39, 2, 2, 6);
		mid(axe, Grain.IRON, IRON, -2.5, 17, 5, 5, 3);
		for (int side = -1; side <= 1; side += 2) {
			// Blades stand up and down, so that one of them leads the blow.
			box(axe, Grain.IRON, IRON, -1, side > 0 ? 2 : -7, -31, 2, 5, 6);
			box(axe, Grain.IRON, IRON, -1, side > 0 ? 6 : -11, -34, 2, 5, 12);
			box(axe, Grain.IRON, 0xC4CAD0, -0.5, side > 0 ? 10 : -13, -37, 1, 3, 18);
		}
	}

	private void colossus() {
		int bronze = main, trim = third;
		giantBody(new Frame(Grain.BRONZE, bronze, 19, 18, 14, 26, 26, 42, 32, 18, 36, 13, 0.06, 0), false);
		for (int side = -1; side <= 1; side += 2) {
			String name = side(side);
			int leg = names.get("leg." + name), shin = names.get("shin." + name), sole = names.get("foot." + name), arm = names.get("arm." + name), fore = names.get("fore." + name);
			box(leg, Grain.BRONZE, trim, -8, 11, -8, 16, 3, 16);
			// Greaves with a face on each knee, boots, and what is left of its pedestal.
			box(shin, Grain.BRONZE, trim, -5, -4, -9, 10, 9, 4);
			box(shin, Grain.BRONZE, bronze, -7, 5, -7.5, 14, 11, 14);
			box(shin, Grain.BRONZE, trim, -7.5, 14, -8, 15, 3, 15);
			box(sole, Grain.BRONZE, bronze, -7, -1, -13, 14, 5, 21);
			box(sole, Grain.BRONZE, trim, -6, 1, -16, 12, 3, 4);
			box(sole, Grain.STONE, 0x8C8A84, -9, 4, -17, 17, 2, 26);
			box(sole, Grain.STONE, 0x8C8A84, side > 0 ? 5 : -11, 3.4, -9, 6, 3, 14);
			// Shoulder plates, one over the other.
			box(arm, Grain.BRONZE, bronze, -9.5, -8, -10, 19, 8, 20);
			box(arm, Grain.BRONZE, trim, -8.5, -1, -9, 17, 5, 18);
			box(arm, Grain.BRONZE, bronze, side > 0 ? -7 : -5, -11, -7, 12, 4, 14);
			horn(arm, trim, side * 6, -7, 0, 5, 2, 5, 0, 0, side * 0.5, side * 0.1);
			box(fore, Grain.BRONZE, trim, -7.5, 1, -7.5, 15, 3, 15);
			box(fore, Grain.BRONZE, bronze, -7, 4, -7, 14, 9, 14);
			box(fore, Grain.BRONZE, trim, -7.5, 12, -7.5, 15, 3, 15);
		}
		// Cuirass and belt, with strips of metal below it.
		mid(chest, Grain.BRONZE, trim, -21, -10.4, 14, 4, 3);
		mid(chest, Grain.BRONZE, bronze, -7, -10.4, 24, 3, 3);
		mid(hips, Grain.BRONZE, trim, -8, -10.5, 29, 5, 21);
		mid(hips, Grain.BRONZE, 0xD2A24A, -9, -12, 9, 7, 3);
		for (int i = 0; i < 6; i++) {
			for (int front = -1; front <= 1; front += 2) {
				int strip = part(hips, front < 0 ? "kilt.f" : "kilt.b", (i - 2.5) * 4.8, -4, front * 10.2, front * -0.05, 0, 0);
				mid(strip, Grain.BRONZE, i % 2 == 0 ? bronze : trim, 0, -1, 4, 14 - i % 2 * 2, 2);
			}
		}
		int neck = part(chest, "neck", 0, -20, -1, 0.05, 0, 0);
		mid(neck, Grain.BRONZE, trim, -6, -6, 12, 8, 12);
		int head = part(neck, "head", 0, -4, -1, -0.05, 0, 0);
		mid(head, Grain.BRONZE, bronze, -17, -10, 18, 17, 18);
		mid(head, Grain.BRONZE, bronze, -20, -8, 14, 4, 14);
		mid(head, Grain.BRONZE, trim, -14, -11, 20, 3, 20);
		// A dark slit with eyes in it, a nose guard, and a beard of plates like those of dwarven statues.
		mid(head, Grain.GUMS, 0x120D0A, -11, -10.6, 14, 4, 1);
		for (int side = -1; side <= 1; side += 2) {
			box(head, Grain.EYE, 0xFFC24A, side * 4 - 1.5, -10, -11, 3, 2, 1);
			box(head, Grain.BRONZE, trim, side > 0 ? 4 : -9, -7, -11.4, 5, 8, 3);
			horn(head, trim, side * 9, -12, 0, 5, 4, 6, 0.1, 0.1, side * 1.1, side * -0.38);
		}
		mid(head, Grain.BRONZE, trim, -12, -12, 3, 9, 3);
		int jaw = part(head, "jaw", 0, -3, -9);
		for (int i = 0; i < 5; i++) {
			int length = 12 - Math.abs(i - 2) * 3;
			box(jaw, Grain.BRONZE, i % 2 == 0 ? trim : bronze, -7.5 + i * 3, 0, -3.4 + Math.abs(i - 2) * 0.5, 3, length, 3);
		}
		int crest = part(head, "crest", 0, -20, 0);
		for (int i = 0; i < 6; i++) mid(crest, Grain.BRONZE, i % 2 == 0 ? trim : 0xD2A24A, -7 + Math.abs(i - 2) * 0.9, -9 + i * 3.4, 3, 8, 3);
	}
}
