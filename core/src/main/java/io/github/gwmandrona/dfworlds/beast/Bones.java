package io.github.gwmandrona.dfworlds.beast;

import io.github.gwmandrona.dfworlds.beast.Form.*;
import java.util.*;

/**
 * The boxes that a beast's body is put together from. It is measured like Minecraft's own models: 16 to a block, y grows
 * downwards, the ground is at 24, and the beast looks towards negative z.
 */
public final class Bones {
	public static final int GROUND = 24;

	/** What a box shows. */
	public enum Skin { HIDE, LIMB, SHELL, HORN, CLAW, MOUTH, EYE, WING, THORN }

	/** How a part moves. */
	public enum Joint {
		STILL,
		/** Turns to whatever the beast looks at. */
		HEAD,
		JAW,
		/** Swings forward and back in walking. */
		LEG,
		/** One of many legs that stick out to the sides. */
		CRAWL,
		/** Hangs or reaches forward, and strikes. */
		ARM, WING,
		/** The outer half of a wing. */
		WINGTIP, TAIL,
		/** A tail that strikes over the back. */
		STING,
		/** One of a row that a wave runs through. */
		WAVE, TENTACLE,
		/** Swells and shrinks. */
		PULSE
	}

	/** @param skin what is painted on it. Width, height and depth are whole numbers, because each counts pixels. */
	public record Box(Skin skin, float x, float y, float z, int w, int h, int d) {}

	/**
	 * @param parent index of the part it hangs on, or -1
	 * @param x      where it turns, seen from its parent
	 * @param side   -1 for the left of two, 1 for the right, 0 if there is one
	 * @param phase  how far along it is in whatever moves, in radians
	 */
	public record Part(int parent, Joint joint, float x, float y, float z, float xr, float yr, float zr, float side, float phase, List<Box> boxes) {}

	private final Form form;
	private final Random dice;
	private final List<Part> parts = new ArrayList<>();
	/** Where wings, horns on the back and so on belong. */
	private int trunk = -1;
	private float backY, backZ, backLength, backWidth;

	private Bones(Form form) {
		this.form = form;
		dice = new Random(form.twist());
	}

	/** Always the same for the same form. */
	public static List<Part> of(Form form) {
		Bones bones = new Bones(form);
		bones.build();
		return List.copyOf(bones.parts);
	}

	private int part(int parent, Joint joint, float x, float y, float z, float xr, float yr, float zr, float side, float phase) {
		parts.add(new Part(parent, joint, x, y, z, xr, yr, zr, side, phase, new ArrayList<>()));
		return parts.size() - 1;
	}

	private int part(int parent, Joint joint, float x, float y, float z) { return part(parent, joint, x, y, z, 0, 0, 0, 0, 0); }

	private void box(int part, Skin skin, float x, float y, float z, int w, int h, int d) { parts.get(part).boxes().add(new Box(skin, x, y, z, w, h, d)); }

	/** A box with its middle at x = 0. */
	private void mid(int part, Skin skin, float y, float z, int w, int h, int d) { box(part, skin, -w / 2F, y, z, w, h, d); }

	private int between(int low, int high) { return low + dice.nextInt(high - low + 1); }

	/** Bodies are thin or fat. Legs, heads and tails stay as they are. */
	private int girth(int size) {
		return Math.max(2, (int) Math.round(size * (form.build() == Build.GAUNT ? 0.7 : form.build() == Build.BLOATED ? 1.3 : 1)));
	}

	private void build() {
		switch (form.shape()) {
			case HUMANOID -> humanoid();
			case QUADRUPED -> quadruped();
			case LIZARD -> lizard();
			case THEROPOD -> theropod();
			case BIRD -> bird();
			case SERPENT -> serpent();
			case WORM -> worm();
			case SNAIL -> snail();
			case FROG -> frog();
			case SPIDER -> spider();
			case INSECT -> insect();
			case SCORPION -> scorpion();
			case CRAB -> crab();
			case TENTACLED -> tentacled();
			case BLOB -> blob();
		}
		if (form.flies()) wings();
		if (form.back() == Back.SHELL && form.shape() != Shape.SNAIL) shell();
		if (form.back() == Back.SPINES) spines();
	}

	/** Remembers the back of the body, for what grows there. */
	private void back(int part, float top, float front, float length, float width) {
		trunk = part;
		backY = top;
		backZ = front;
		backLength = length;
		backWidth = width;
	}

	// --- Body plans ---------------------------------------------------------------------------------------------------

	private void humanoid() {
		int w = girth(20), d = girth(11), legs = between(17, 21), h = between(19, 22);
		int hips = part(-1, Joint.STILL, 0, GROUND - legs, 0);
		int chest = part(hips, Joint.PULSE, 0, 0, 0, dice.nextFloat() * 0.3F, 0, 0, 0, 0);
		mid(chest, Skin.HIDE, -h / 2F, -d / 2F, Math.max(2, w * 3 / 4), h / 2 + 1, d);
		mid(chest, Skin.HIDE, -h, -d / 2F - 1, w, h / 2 + 1, d + 2);
		back(chest, -h, -d / 2F, d + 1, w);
		for (int side = -1; side <= 1; side += 2) {
			int leg = part(hips, Joint.LEG, side * 5, 0, 0, 0, 0, 0, side, side > 0 ? 0 : (float) Math.PI);
			box(leg, Skin.LIMB, -3.5F, 0, -3.5F, 7, legs, 7);
			box(leg, Skin.CLAW, -4, legs - 3, -6, 8, 3, 10);
			int arm = part(chest, Joint.ARM, side * (w / 2F + 3), -h + 3, 0, 0, 0, side * -0.08F, side, side > 0 ? (float) Math.PI : 0);
			int length = between(12, 14);
			box(arm, Skin.HIDE, -4, -3, -4, 8, 8, 8);
			box(arm, Skin.LIMB, -3, 0, -3, 6, length, 6);
			int hand = part(arm, Joint.STILL, 0, length, 0, -0.25F, 0, 0, side, 0);
			box(hand, Skin.LIMB, -3.5F, 0, -3.5F, 7, length - 2, 7);
			for (int claw = 0; claw < 3; claw++) box(hand, Skin.CLAW, -3.5F + claw * 2.5F, length - 2, -3, 2, 4, 2);
		}
		int size = between(11, 13);
		head(chest, 0, -h - 1, -2, size, size, size - 1, dice.nextInt(3) == 0 ? 4 : 0);
		tails(hips, -2, d / 2F, 4, 0.9F);
	}

	private void quadruped() {
		boolean tall = Animal.of(form.animal()).extra().equals("neck");
		int legs = between(12, 16) + (tall ? 5 : 0), w = girth(18), h = girth(16), length = between(27, 33);
		int torso = part(-1, Joint.PULSE, 0, GROUND - legs, 0);
		mid(torso, Skin.HIDE, -h + 2, -length / 2F, w, h, length * 6 / 10);
		int behind = girth(15);
		mid(torso, Skin.HIDE, -h + 3, -length / 2F + length * 6 / 10, behind, h - 2, length - length * 6 / 10);
		if (dice.nextInt(4) == 0) mid(torso, Skin.HIDE, -h - 3, -length / 4F, w * 2 / 3, 6, length / 3);
		back(torso, -h + 2, -length / 2F, length, w);
		for (int side = -1; side <= 1; side += 2) {
			for (int pair = -1; pair <= 1; pair += 2) {
				int leg = part(torso, Joint.LEG, side * (Math.min(w, behind) / 2F - 2), 0, pair * (length / 2F - 5), 0, 0, 0, side, side * pair > 0 ? 0 : (float) Math.PI);
				box(leg, Skin.HIDE, -4, -4, -4, 8, legs / 2 + 4, 8);
				box(leg, Skin.LIMB, -3, legs / 2F, -3, 6, legs - legs / 2, 6);
				box(leg, Skin.CLAW, -3.5F, legs - 3, -5, 7, 3, 8);
			}
		}
		int size = between(11, 14), neck = tall ? 24 : between(5, 11);
		int throat = part(torso, Joint.STILL, 0, -h + 7, -length / 2F + 2, tall ? 0.35F : 0.95F, 0, 0, 0, 0);
		mid(throat, Skin.HIDE, -neck, -5, 9, neck + 3, 10);
		int skull = head(throat, 0, -neck, 0, size, size - 1, size - 2, between(5, 9));
		Part made = parts.get(skull);
		// The neck leans forward, but the head looks straight ahead.
		parts.set(skull, new Part(made.parent(), made.joint(), made.x(), made.y(), made.z(), tall ? -0.35F : -0.95F, 0, 0, 0, 0, made.boxes()));
		tails(torso, -h + 6, length / 2F - 1, 4, 0.75F);
	}

	private void lizard() {
		int legs = 8, w = girth(20), h = girth(11), length = between(32, 38);
		int torso = part(-1, Joint.PULSE, 0, GROUND - 5, 0);
		mid(torso, Skin.HIDE, -h, -length / 2F, w, h, length * 6 / 10);
		mid(torso, Skin.HIDE, -h + 1, -length / 2F + length * 6 / 10, w * 4 / 5, h - 1, length - length * 6 / 10);
		back(torso, -h, -length / 2F, length, w);
		for (int side = -1; side <= 1; side += 2) {
			for (int pair = -1; pair <= 1; pair += 2) {
				int leg = part(torso, Joint.LEG, side * (w / 2F - 1), -4, pair * (length / 2F - 7), 0, side * -0.2F * pair, 0, side, side * pair > 0 ? 0 : (float) Math.PI);
				box(leg, Skin.LIMB, side > 0 ? 0 : -9, -2, -3, 9, 5, 6);
				box(leg, Skin.LIMB, side > 0 ? 5 : -9, 1, -2.5F, 4, legs - 1, 5);
				box(leg, Skin.CLAW, side > 0 ? 4 : -10, legs - 1, -6, 6, 2, 8);
			}
		}
		int size = between(13, 16);
		head(torso, 0, -h / 2F - 1, -length / 2F + 1, size, 9, 9, between(6, 12));
		tails(torso, -h + 3, length / 2F - 1, 6, 0.1F);
	}

	private void theropod() {
		int legs = between(20, 24), w = girth(15), h = girth(16), length = between(25, 29);
		int torso = part(-1, Joint.PULSE, 0, GROUND - legs, 0, -0.18F, 0, 0, 0, 0);
		mid(torso, Skin.HIDE, -h + 4, -length * 0.6F, w, h, length);
		back(torso, -h + 4, -length * 0.6F, length, w);
		for (int side = -1; side <= 1; side += 2) {
			int leg = part(torso, Joint.LEG, side * (w / 2F), 0, 1, 0.18F, 0, 0, side, side > 0 ? 0 : (float) Math.PI);
			box(leg, Skin.HIDE, -3.5F, -4, -5, 7, 14, 11);
			box(leg, Skin.LIMB, -2.5F, 9, 1, 5, legs - 11, 5);
			box(leg, Skin.CLAW, -4, legs - 3, -8, 8, 3, 13);
			int arm = part(torso, Joint.ARM, side * (w / 2F), -2, -length * 0.6F + 3, -0.9F, 0, 0, side, side > 0 ? 0 : 1);
			box(arm, Skin.LIMB, -1.5F, 0, -1.5F, 3, 8, 3);
			box(arm, Skin.CLAW, -1.5F, 8, -2.5F, 3, 3, 4);
		}
		int neck = between(8, 12), size = between(11, 14);
		int throat = part(torso, Joint.STILL, 0, -h + 8, -length * 0.6F + 3, 0.6F, 0, 0, 0, 0);
		mid(throat, Skin.HIDE, -neck, -4.5F, 9, neck + 3, 9);
		head(throat, 0, -neck, 0, size, size, size - 1, between(7, 12), -0.42F);
		tails(torso, -h + 8, length * 0.4F - 1, 5, -0.02F);
	}

	private void bird() {
		boolean tall = Animal.of(form.animal()).extra().equals("neck");
		int legs = between(12, 15) + (tall ? 5 : 0), w = girth(17), h = girth(17), length = between(21, 25);
		int torso = part(-1, Joint.PULSE, 0, GROUND - legs, 0, -0.35F, 0, 0, 0, 0);
		mid(torso, Skin.HIDE, -h + 3, -length * 0.55F, w, h, length);
		back(torso, -h + 3, -length * 0.55F, length, w);
		for (int side = -1; side <= 1; side += 2) {
			int leg = part(torso, Joint.LEG, side * (w / 4F + 1), 1, 1, 0.35F, 0, 0, side, side > 0 ? 0 : (float) Math.PI);
			box(leg, Skin.HIDE, -3, -2, -3, 6, 7, 6);
			box(leg, Skin.HORN, -1.5F, 5, -1.5F, 3, legs - 6, 3);
			for (int toe = -1; toe <= 1; toe++) box(leg, Skin.CLAW, toe * 3 - 1, legs - 2, -7 + Math.abs(toe), 2, 2, 8);
			if (!form.flies()) {
				int stub = part(torso, Joint.ARM, side * (w / 2F), -h + 7, -length * 0.55F + 5, 0.9F, 0, side * -0.1F, side, 0);
				box(stub, Skin.LIMB, side > 0 ? 0 : -3, 0, -4, 3, 13, 8);
			}
		}
		int neck = tall ? 20 : between(6, 10), size = between(10, 12);
		int throat = part(torso, Joint.STILL, 0, -h + 8, -length * 0.55F + 3, 0.6F, 0, 0, 0, 0);
		mid(throat, Skin.HIDE, -neck, -4, 8, neck + 3, 8);
		int skull = head(throat, 0, -neck, 0, size, size, size, 0, -0.25F);
		int jaw = part(skull, Joint.JAW, 0, -2, -size + 1);
		int bill = between(8, 15);
		mid(skull, Skin.HORN, -5, -size - bill, 5, 3, bill);
		mid(skull, Skin.HORN, -3, -size - bill, 3, 2, 3);
		mid(jaw, Skin.HORN, 0, -bill + 2, 4, 2, bill - 2);
		// A fan of feathers where others have a tail.
		if (form.tails() == 0) {
			int fan = part(torso, Joint.TAIL, 0, -h + 6, length * 0.45F - 1, 0.3F, 0, 0, 0, 0);
			mid(fan, Skin.WING, 0, 0, 15, 0, 16);
		}
		tails(torso, -h + 7, length * 0.45F - 1, 4, 0.3F);
	}

	private void serpent() {
		int w = girth(13);
		// The front rises like that of a cobra, and the rest lies in curves behind it.
		int base = part(-1, Joint.STILL, 0, GROUND - w * 0.45F, -4);
		mid(base, Skin.HIDE, -w * 0.55F, -4, w, w, 12);
		int neck = part(base, Joint.WAVE, 0, 0, -1, 0.35F, 0, 0, 0, 0);
		int rise = between(15, 20);
		mid(neck, Skin.HIDE, -rise, -w / 2F, w - 1, rise + 2, w - 1);
		if (dice.nextInt(3) == 0) mid(neck, Skin.HIDE, -rise + 1, -w / 2F + 1, w + 12, rise - 5, 3);
		int throat = part(neck, Joint.WAVE, 0, -rise + 2, 0, -0.15F, 0, 0, 0, 0.6F);
		mid(throat, Skin.HIDE, -7, -w / 2F + 1, w - 3, 8, w - 3);
		head(throat, 0, -6, 2, w + 1, 9, 11, between(4, 8), -0.2F);
		int last = base;
		float z = 7;
		for (int i = 0; i < 7; i++) {
			int size = Math.max(3, w - 1 - i * (w - 3) / 7);
			last = part(last, Joint.WAVE, 0, i == 0 ? 0 : 0.6F, z, 0, i % 4 < 2 ? 0.55F : -0.55F, 0, 0, 1.2F + i * 0.8F);
			mid(last, Skin.HIDE, -size * 0.55F, -1, size, size, 13);
			if (i == 1) back(last, -size * 0.55F, -4, 15, size);
			z = 11;
		}
		tails(last, 0, 11, 2, 0);
	}

	private void worm() {
		boolean legged = Animal.of(form.animal()).extra().equals("legs");
		int w = girth(legged ? 16 : 18), h = legged ? girth(9) : w, rings = legged ? 8 : 6, step = legged ? 8 : 10;
		float y = GROUND - (legged ? 4 : 0) - h / 2F;
		int front = part(-1, Joint.STILL, 0, y, -step);
		int last = front;
		for (int i = 0; i < rings; i++) {
			int size = i == 0 || i == rings - 1 ? w - 3 : w - i % 2;
			int ring = i == 0 ? front : part(last, Joint.WAVE, 0, 0, step - 1, 0, 0, 0, 0, i * 0.8F);
			mid(ring, Skin.HIDE, -h / 2F, 0, size, h, step);
			if (legged) {
				for (int side = -1; side <= 1; side += 2) {
					int leg = part(ring, Joint.CRAWL, side * (size / 2F - 1), 1, step / 2F, 0, 0, side * 0.5F, side, i * 0.9F + (side > 0 ? 0 : 1.5F));
					box(leg, Skin.LIMB, side > 0 ? 0 : -11, -1, -1.5F, 11, 3, 3);
				}
			}
			if (i == 2) back(ring, -h / 2F, 0, step, w);
			last = ring;
		}
		if (legged) {
			head(front, 0, 0, 1, w - 2, h, 9, 0);
		} else {
			// No face to speak of: a round mouth full of teeth.
			int skull = head(front, 0, 0, 2, w - 4, w - 4, 8, 0);
			float up = form.eyes() > 0 ? 3 : 0, top = -(w - 8) / 2F - 1 + up;
			mid(skull, Skin.MOUTH, top, -8.6F, w - 8, w - 8 - (int) up, 1);
			for (int i = 0; i < 4; i++) {
				float at = (i - 1.5F) * (w - 9) / 3.5F;
				box(skull, Skin.THORN, at - 0.5F, top, -10, 1, 3, 2);
				box(skull, Skin.THORN, at - 0.5F, (w - 8) / 2F - 4, -10, 1, 3, 2);
			}
		}
		tails(last, 0, step - 1, 3, 0);
	}

	private void snail() {
		int w = girth(17);
		int foot = part(-1, Joint.STILL, 0, GROUND, 0);
		mid(foot, Skin.HIDE, -5, -18, w, 5, 40);
		mid(foot, Skin.HIDE, -8, -12, w - 3, 4, 27);
		int rise = part(foot, Joint.WAVE, 0, -5, -13, 0.3F, 0, 0, 0, 0);
		int neck = between(12, 17);
		mid(rise, Skin.HIDE, -neck, -5, w - 5, neck + 2, 10);
		int skull = head(rise, 0, -neck + 1, 1, w - 4, 9, 9, 0, -0.3F);
		mid(skull, Skin.MOUTH, 0, -8.6F, w - 9, 2, 1);
		back(foot, -8, -10, 25, w);
		if (form.back() == Back.SHELL) {
			int house = part(foot, Joint.PULSE, 0, -7, 4, 0, 0, 0.06F, 0, 0);
			mid(house, Skin.SHELL, -22, -11, 17, 22, 22);
			mid(house, Skin.SHELL, -18, -14, 13, 15, 28);
			mid(house, Skin.SHELL, -26, -7, 13, 30, 14);
			mid(house, Skin.SHELL, -16, -6, 24, 11, 11);
		}
		tails(foot, -4, 21, 2, 0);
	}

	private void frog() {
		int w = girth(26), h = girth(17);
		int torso = part(-1, Joint.PULSE, 0, GROUND - 5, 0, -0.25F, 0, 0, 0, 0);
		mid(torso, Skin.HIDE, -h, -12, w, h, 26);
		back(torso, -h, -12, 26, w);
		for (int side = -1; side <= 1; side += 2) {
			int thigh = part(torso, Joint.LEG, side * (w / 2F), -4, 9, 0.25F, side * -0.25F, 0, side, side > 0 ? 0 : 0.4F);
			box(thigh, Skin.HIDE, side > 0 ? -1 : -7, -6, -10, 8, 10, 17);
			box(thigh, Skin.LIMB, side > 0 ? 1 : -6, 3, -6, 5, 6, 12);
			box(thigh, Skin.CLAW, side > 0 ? 0 : -8, 7, -13, 8, 2, 15);
			int arm = part(torso, Joint.LEG, side * (w / 2F - 2), -3, -9, 0.25F, 0, side * -0.2F, side, side > 0 ? (float) Math.PI : 2.7F);
			box(arm, Skin.LIMB, -2.5F, 0, -2.5F, 5, 9, 5);
			box(arm, Skin.CLAW, -4, 8, -6, 8, 2, 9);
		}
		int skull = head(torso, 0, -h + 6, -10, Math.min(w - 2, 26), 9, 11, 0, 0.2F);
		int jaw = part(skull, Joint.JAW, 0, 2, 0);
		mid(jaw, Skin.HIDE, 0, -11, Math.min(w - 2, 26), 4, 12);
		mid(jaw, Skin.MOUTH, -0.6F, -10.5F, Math.min(w - 4, 24), 1, 11);
		tails(torso, -5, 12, 3, 0.2F);
	}

	private void spider() {
		int w = girth(20), h = girth(15), length = girth(22);
		int chest = part(-1, Joint.STILL, 0, GROUND - 11, 0);
		mid(chest, Skin.HIDE, -5, -7, 13, 9, 14);
		int belly = part(chest, Joint.PULSE, 0, -1, 5, 0.15F, 0, 0, 0, 0);
		mid(belly, Skin.HIDE, -h * 0.65F, 0, w, h, length);
		mid(belly, Skin.HIDE, -h * 0.65F + 2, length - 2, w - 6, h - 4, 5);
		back(belly, -h * 0.65F, 1, length - 1, w);
		int reach = between(15, 19);
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 4; i++) {
				int leg = part(chest, Joint.CRAWL, side * 5, 0, -5 + i * 3.5F, 0, side * (0.75F - i * 0.5F), side * -0.62F, side, i * 1.6F + (side > 0 ? 0 : 1.6F));
				box(leg, Skin.LIMB, side > 0 ? 0 : -reach, -2, -2, reach, 4, 4);
				int shin = part(leg, Joint.STILL, side * (reach - 1), 0, 0, 0, 0, side * 1.5F, side, 0);
				box(shin, Skin.LIMB, side > 0 ? 0 : -reach - 5, -1.5F, -1.5F, reach + 5, 3, 3);
			}
		}
		int skull = head(chest, 0, 0, -6, 12, 9, 8, 0);
		if (form.mouth() == Mouth.PLAIN) fangs(skull, 8, 5);
		tails(belly, -h * 0.3F, length + 1, 3, 0.2F);
	}

	private void insect() {
		int w = girth(17), h = girth(12), legs = 9;
		int chest = part(-1, Joint.STILL, 0, GROUND - legs, 0);
		mid(chest, Skin.HIDE, -8, -8, 14, 10, 12);
		int belly = part(chest, Joint.PULSE, 0, -3, 3, -0.08F, 0, 0, 0, 0);
		int length = between(20, 26);
		mid(belly, Skin.HIDE, -h / 2F - 1, 0, w, h, length);
		mid(belly, Skin.HIDE, -h / 2F + 1, length - 1, w * 2 / 3, h - 4, 6);
		back(belly, -h / 2F - 1, 0, length, w);
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 3; i++) {
				int leg = part(chest, Joint.CRAWL, side * 6, 0, -5 + i * 5, 0, side * (0.5F - i * 0.55F), side * -0.5F, side, i * 2.1F + (side > 0 ? 0 : 2.1F));
				box(leg, Skin.LIMB, side > 0 ? 0 : -13, -1.5F, -1.5F, 13, 3, 3);
				int shin = part(leg, Joint.STILL, side * 12, 0, 0, 0, 0, side * 1.45F, side, 0);
				box(shin, Skin.LIMB, side > 0 ? 0 : -15, -1, -1, 15, 2, 2);
			}
		}
		int size = between(11, 14);
		int skull = head(chest, 0, -4, -7, size, 10, 9, 0);
		for (int side = -1; side <= 1; side += 2) {
			int feeler = part(skull, Joint.TENTACLE, side * 3, -7, -7, -0.9F, side * -0.4F, 0, side, side);
			box(feeler, Skin.LIMB, -0.5F, -14, -0.5F, 1, 14, 1);
		}
		if (form.mouth() == Mouth.PLAIN) fangs(skull, 9, 4);
		if (form.attack() == Attack.STING && form.tails() == 0) {
			int sting = part(belly, Joint.TAIL, 0, 0, length + 4, 0.2F, 0, 0, 0, 0);
			mid(sting, Skin.THORN, -1, 0, 2, 2, 9);
		}
		tails(belly, 0, length + 3, 3, 0.2F);
	}

	private void scorpion() {
		int w = girth(20), h = girth(9), length = between(25, 30);
		int torso = part(-1, Joint.STILL, 0, GROUND - 7, 0);
		mid(torso, Skin.HIDE, -h, -length / 2F, w, h, length);
		mid(torso, Skin.HIDE, -h + 1, length / 2F - 1, w - 6, h - 2, 7);
		back(torso, -h, -length / 2F + 5, length - 5, w);
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 4; i++) {
				int leg = part(torso, Joint.CRAWL, side * (w / 2F - 1), -3, -length / 2F + 7 + i * 5, 0, side * (0.45F - i * 0.35F), side * 0.35F, side, i * 1.6F + (side > 0 ? 0 : 1.6F));
				box(leg, Skin.LIMB, side > 0 ? 0 : -19, -1.5F, -1.5F, 19, 3, 3);
			}
			int arm = part(torso, Joint.ARM, side * (w / 2F - 2), -4, -length / 2F + 3, 0, side * -0.75F, 0, side, side);
			box(arm, Skin.LIMB, side > 0 ? 0 : -14, -2, -2, 14, 4, 4);
			int hand = part(arm, Joint.STILL, side * 13, 0, 0, 0, side * 1.1F, 0, side, 0);
			pincer(hand, side, 13);
		}
		head(torso, 0, -h / 2F, -length / 2F + 1, w - 7, h - 1, 4, 0);
		int number = Math.max(1, form.tails());
		for (int t = 0; t < number; t++) {
			int last = torso;
			for (int i = 0; i < 6; i++) {
				last = part(last, Joint.STING, i == 0 ? (t - (number - 1) / 2F) * 6 : 0, i == 0 ? -h / 2F : 0, i == 0 ? length / 2F + 5 : 7, i == 0 ? 0.55F : 0.5F, i == 0 ? (t - (number - 1) / 2F) * 0.35F : 0, 0, 0, i);
				int size = 7 - i / 2;
				mid(last, Skin.HIDE, -size / 2F, 0, size, size, 8);
			}
			int bulb = part(last, Joint.STING, 0, 0, 7, 0.6F, 0, 0, 0, 6);
			mid(bulb, Skin.HIDE, -4, 0, 7, 7, 7);
			mid(bulb, Skin.THORN, -1, 6, 2, 2, 8);
		}
	}

	private void crab() {
		int w = girth(34), h = girth(13), legs = 9;
		int torso = part(-1, Joint.PULSE, 0, GROUND - legs, 0);
		mid(torso, Skin.SHELL, -h + 2, -11, w, h - 3, 22);
		mid(torso, Skin.HIDE, -1, -9, w - 5, 4, 18);
		back(torso, -h + 2, -10, 20, w);
		for (int side = -1; side <= 1; side += 2) {
			for (int i = 0; i < 3; i++) {
				int leg = part(torso, Joint.CRAWL, side * (w / 2F - 4), 0, -4 + i * 6, 0, side * (0.35F - i * 0.4F), side * -0.35F, side, i * 2.1F + (side > 0 ? 0 : 2.1F));
				box(leg, Skin.LIMB, side > 0 ? 0 : -14, -2, -2, 14, 4, 4);
				int shin = part(leg, Joint.STILL, side * 13, 0, 0, 0, 0, side * 1.3F, side, 0);
				box(shin, Skin.LIMB, side > 0 ? 0 : -14, -1.5F, -1.5F, 14, 3, 3);
			}
			int arm = part(torso, Joint.ARM, side * (w / 2F - 3), -2, -8, 0, side * -0.35F, side * -0.2F, side, side);
			box(arm, Skin.LIMB, side > 0 ? 0 : -12, -2.5F, -2.5F, 12, 5, 5);
			int hand = part(arm, Joint.STILL, side * 11, 0, 0, 0, side * 1.0F, 0, side, 0);
			pincer(hand, side, side > 0 ? between(14, 19) : 14);
		}
		int skull = head(torso, 0, -3, -9, 16, 7, 5, 0);
		mid(skull, Skin.MOUTH, 1, -5.6F, 7, 2, 1);
		tails(torso, -2, 10, 4, 0.1F);
	}

	private void tentacled() {
		int w = girth(22), arms = between(7, 9);
		int middle = part(-1, Joint.STILL, 0, GROUND - 13, 0);
		mid(middle, Skin.HIDE, -4, -8, 17, 8, 16);
		for (int i = 0; i < arms; i++) {
			double angle = (i + 0.5) * Math.PI * 2 / arms;
			int last = part(middle, Joint.TENTACLE, (float) Math.sin(angle) * 7, 1, (float) Math.cos(angle) * 7, 0.62F, (float) angle, 0, 0, i);
			box(last, Skin.LIMB, -3, -2, -1, 6, 6, 13);
			for (int j = 1; j < 4; j++) {
				last = part(last, Joint.TENTACLE, 0, 0, 11, j == 1 ? 0.1F : -0.42F, 0, 0, 0, i + j * 0.7F);
				int size = 6 - j;
				box(last, Skin.LIMB, -size / 2F, -1, 0, size, size, 12);
			}
		}
		// The body behind the eyes hangs back like a sack.
		int skull = head(middle, 0, -8, 5, 17, 14, 14, 0);
		int sack = part(skull, Joint.PULSE, 0, -8, -6, -0.45F, 0, 0, 0, 0);
		mid(sack, Skin.HIDE, -20, -5, w, 21, girth(19));
		mid(sack, Skin.HIDE, -24, -2, w * 2 / 3, 5, girth(13));
		back(sack, -18, 0, 16, w);
		tails(sack, -8, girth(19) - 6, 4, 0.8F);
	}

	private void blob() {
		int w = girth(29);
		int mass = part(-1, Joint.PULSE, 0, GROUND, 0);
		// Each layer is two boxes across each other, which makes it look round.
		int[][] layers = {{4, 5, 5}, {8, 13, 9}, {4, 21, 9}, {-4, 27, 7}, {-13, 31, 5}};
		for (int[] layer : layers) {
			int wide = Math.max(6, w + layer[0]), narrow = Math.max(4, wide - 8);
			mid(mass, Skin.HIDE, -layer[1], -narrow / 2F, wide, layer[2], narrow);
			mid(mass, Skin.HIDE, -layer[1] + 0.05F, -wide / 2F, narrow, layer[2], wide);
		}
		back(mass, -29, -w / 3F, w * 2 / 3F, w);
		for (int i = 0; i < 5; i++) {
			int size = between(8, 12);
			double angle = i * Math.PI * 2 / 5 + dice.nextDouble();
			int lump = part(mass, Joint.PULSE, (float) Math.sin(angle) * w * 0.5F, -between(5, 16), (float) Math.cos(angle) * w * 0.5F, 0, (float) angle, 0, 0, i + 1);
			box(lump, Skin.HIDE, -size / 2F, -size / 2F, -size / 2F, size, size, size);
		}
		int face = part(mass, Joint.STILL, 0, -15, -w / 2F - 2);
		eyes(face, -1, 0, w - 8, 9);
		mid(face, Skin.MOUTH, 4, -2.6F, between(9, 17), 4, 1);
		horns(face, w / 3F, -13, w / 3F, w / 4F);
		mouth(face, 5, 0, 12);
		int number = form.tails();
		if (number > 0) tails(mass, -4, w / 2F + 2, 4, 0);
	}

	// --- Parts --------------------------------------------------------------------------------------------------------

	/** @param snout how far the mouth stands out, or 0 if it has another kind of mouth */
	private int head(int parent, float x, float y, float z, int w, int h, int d, int snout) { return head(parent, x, y, z, w, h, d, snout, 0); }

	private int head(int parent, float x, float y, float z, int w, int h, int d, int snout, float tilt) {
		int skull = part(parent, Joint.HEAD, x, y, z, tilt, 0, 0, 0, 0);
		mid(skull, Skin.HIDE, -h * 0.7F, -d, w, h, d);
		float face = -d;
		if (snout > 0) {
			int wide = Math.max(4, w * 6 / 10), high = Math.max(3, h * 4 / 10);
			float top = h * 0.3F - high;
			mid(skull, Skin.HIDE, top - 1, -d - snout, wide, high - 1, snout);
			int jaw = part(skull, Joint.JAW, 0, h * 0.3F - 2, -d + 3);
			mid(jaw, Skin.HIDE, 0, -snout - 2, wide - 1, 2, snout + 2);
			mid(jaw, Skin.MOUTH, -0.6F, -snout - 1.5F, wide - 2, 1, snout + 1);
			for (int side = -1; side <= 1; side += 2) {
				for (int i = 0; i < 2; i++) box(skull, Skin.THORN, side * (wide / 2F - 1) - 0.5F, h * 0.3F - 2.5F, -d - snout + 0.5F + i * 3, 1, 2, 1);
			}
		}
		eyes(skull, form.shape() == Shape.WORM ? -h * 0.7F + 3 : -h * 0.7F + h * (snout > 0 ? 0.3F : 0.38F), face, w, h);
		horns(skull, w / 2F, -h * 0.7F, -d / 2F, -d + 2);
		mouth(skull, h * 0.1F, face - snout, w);
		return skull;
	}

	/** In one or two rows on the front of a head. */
	private void eyes(int head, float y, float z, int w, int h) {
		int number = form.eyes();
		if (number == 0) return;
		int size = number == 1 ? Math.max(4, w / 3) : number <= 4 ? Math.max(2, w / 5) : 2;
		if (number == 1 || number == 3) box(head, Skin.EYE, -size / 2F, y - size / 2F - (number == 3 ? size : 0), z - 1, size, size, 1);
		int pairs = number / 2;
		for (int i = 0; i < pairs; i++) {
			int row = pairs > 2 ? i % 2 : i;
			float out = pairs > 2 ? w * (i < 2 ? 0.14F : 0.36F) : w * (0.3F - row * 0.06F);
			for (int side = -1; side <= 1; side += 2) box(head, Skin.EYE, side * out - size / 2F, y - size / 2F - row * (size + 1) + (pairs > 1 ? 1 : 0), z - 1, size, size, 1);
		}
	}

	/** @param front where a single horn stands */
	private void horns(int head, float half, float top, float z, float front) {
		int number = form.horns();
		if (number == 1) horn(head, 0, top + 1, front, 0, 0.75F);
		for (int i = 0; i < number / 2; i++) {
			for (int side = -1; side <= 1; side += 2) horn(head, side * (half - 2 - i), top + 1 + i * 3, z + i * 4, side, 0.25F + i * 0.5F);
		}
	}

	private void horn(int head, float x, float y, float z, int side, float lean) {
		int length = form.hornStyle() == HornStyle.SHORT ? 4 : form.hornStyle() == HornStyle.STRAIGHT ? 9 : 6, joints = form.hornStyle() == HornStyle.SHORT ? 1 : form.hornStyle() == HornStyle.SPIRAL ? 5
			: form.hornStyle() == HornStyle.CURVED ? 4 : 2;
		int last = -1;
		for (int i = 0; i < joints; i++) {
			int size = Math.max(1, 4 - i * (joints > 3 ? 1 : 2) + (joints == 5 && i > 0 ? 1 : 0));
			boolean first = i == 0;
			last = switch (form.hornStyle()) {
				case STRAIGHT, SHORT -> part(first ? head : last, Joint.STILL, first ? x : 0, first ? y : -length + 1, first ? z : 0, first ? lean : 0, 0, first ? side * 0.45F : 0, side, 0);
				case CURVED -> part(first ? head : last, Joint.STILL, first ? x : 0, first ? y : -length + 1, first ? z : 0, first ? side == 0 ? 0.5F : -0.2F : side == 0 ? -0.35F : 0.4F, 0, first ? side * 0.9F : side * -0.3F, side, 0);
				case SPIRAL -> part(first ? head : last, Joint.STILL, first ? x : 0, first ? y : -length + 1, first ? z : 0, first ? side == 0 ? 0.6F : -0.5F : side == 0 ? -0.8F : -0.95F, 0, first ? side * 0.9F : side * 0.3F, side, 0);
			};
			box(last, Skin.HORN, -size / 2F, -length, -size / 2F, size, length, size);
		}
	}

	private void mouth(int head, float y, float z, int w) {
		switch (form.mouth()) {
			case PLAIN -> { }
			case MANDIBLES -> {
				for (int side = -1; side <= 1; side += 2) {
					int blade = part(head, Joint.JAW, side * w * 0.36F, y + 1, z + 1, 0, side * -0.35F, 0, side, 0);
					box(blade, Skin.HORN, -1.5F, -1.5F, -9, 3, 3, 10);
					int tip = part(blade, Joint.STILL, 0, 0, -8, 0, side * 0.9F, 0, side, 0);
					box(tip, Skin.HORN, -1, -1, -7, 2, 2, 7);
				}
			}
			case TRUNK -> {
				int last = head;
				for (int i = 0; i < 5; i++) {
					last = part(last, Joint.TENTACLE, 0, i == 0 ? y : 5.5F, i == 0 ? z : 0, i == 0 ? -0.75F : i < 3 ? 0.28F : -0.35F, 0, 0, 0, i * 0.5F);
					int size = 6 - i / 2;
					box(last, Skin.LIMB, -size / 2F, -1, -size / 2F, size, 7, size);
				}
			}
			case TUSKS -> {
				for (int side = -1; side <= 1; side += 2) {
					int root = part(head, Joint.STILL, side * w * 0.3F, y + 2, z + 1, -0.7F, 0, side * -0.25F, side, 0);
					box(root, Skin.THORN, -1.5F, 0, -1.5F, 3, 6, 3);
					int tip = part(root, Joint.STILL, 0, 5, 0, -1.0F, 0, 0, side, 0);
					box(tip, Skin.THORN, -1, 0, -1, 2, 7, 2);
				}
			}
			case PROBOSCIS -> {
				int root = part(head, Joint.STILL, 0, y, z, 0.3F, 0, 0, 0, 0);
				mid(root, Skin.LIMB, -1.5F, -9, 3, 3, 9);
				mid(root, Skin.THORN, -0.5F, -18, 1, 1, 9);
			}
		}
	}

	private void fangs(int head, int d, int length) {
		for (int side = -1; side <= 1; side += 2) {
			int fang = part(head, Joint.JAW, side * 3, 1, -d + 1, 0, side * -0.1F, 0, side, 0);
			box(fang, Skin.LIMB, -1.5F, -1, -2.5F, 3, 4, 3);
			box(fang, Skin.THORN, -0.5F, 3, -2, 1, length - 1, 1);
		}
	}

	/** Bends towards the middle, where it opens. */
	private void pincer(int hand, int side, int length) {
		box(hand, Skin.SHELL, side > 0 ? 0 : -length / 2F, -4, -4, length / 2, 8, 8);
		float from = length / 2F - 1;
		int upper = part(hand, Joint.STILL, side * from, 0, -2, 0, side * 0.25F, 0, side, 0);
		box(upper, Skin.HORN, side > 0 ? 0 : -length * 0.7F, -2.5F, -2, (int) (length * 0.7F), 5, 3);
		int lower = part(hand, Joint.JAW, side * from, 0, 2, 0, side * -0.25F, 0, side * 2, 0);
		box(lower, Skin.HORN, side > 0 ? 0 : -length * 0.7F, -2.5F, -1, (int) (length * 0.7F), 5, 3);
	}

	/** @param droop how far they hang, in radians */
	private void tails(int parent, float y, float z, int joints, float droop) {
		int number = form.tails();
		boolean stings = form.attack() == Attack.STING;
		for (int t = 0; t < number; t++) {
			float side = t - (number - 1) / 2F;
			int last = parent, thick = number > 1 ? 5 : 7;
			for (int i = 0; i < joints; i++) {
				boolean first = i == 0;
				last = part(last, Joint.TAIL, first ? side * 5 : 0, first ? y : 0, first ? z : 8, first ? -droop : droop / joints, first ? side * 0.45F : 0, 0, side, i * 0.6F + t);
				int size = Math.max(2, thick - i * (thick - 2) / Math.max(1, joints - 1));
				mid(last, form.cover() == Cover.HAIR && form.stuff() == Stuff.FLESH && i == joints - 1 ? Skin.WING : Skin.HIDE, -size / 2F, 0, size, size, 9);
			}
			if (stings) {
				mid(last, Skin.HIDE, -2.5F, 7, 5, 5, 5);
				mid(last, Skin.THORN, -1, 12, 2, 2, 7);
			}
		}
	}

	private void wings() {
		boolean insect = form.wings() == Wings.LACY;
		int span = form.shape() == Shape.BIRD ? 21 : insect ? 24 : 19, deep = insect ? 11 : 19;
		float y = backY + 1, z = backZ + backLength * 0.25F;
		for (int side = -1; side <= 1; side += 2) {
			for (int pair = 0; pair < (insect ? 2 : 1); pair++) {
				int wing = part(trunk, Joint.WING, side * Math.max(2, backWidth / 2 - 2), y, z + pair * 6, 0, side * (pair * -0.35F), side * -0.35F, side, pair * 0.7F);
				if (insect) {
					box(wing, Skin.WING, side > 0 ? 0 : -span, 0, -2, span, 0, deep);
					continue;
				}
				box(wing, Skin.LIMB, side > 0 ? 0 : -span, -1.5F, -1.5F, span, 3, 3);
				box(wing, Skin.WING, side > 0 ? 0 : -span, 0, 0, span, 0, deep);
				int tip = part(wing, Joint.WINGTIP, side * span, 0, 0, 0, 0, side * 0.2F, side, 0);
				box(tip, Skin.LIMB, side > 0 ? 0 : -span, -1, -1, span, 2, 2);
				box(tip, Skin.WING, side > 0 ? 0 : -span, 0, 0, span, 0, deep);
			}
		}
	}

	private void shell() {
		int w = (int) (backWidth + 5), d = Math.max(14, (int) backLength), h = Math.max(4, w / 5);
		int house = part(trunk, Joint.STILL, 0, backY, backZ + backLength / 2);
		mid(house, Skin.SHELL, -h + 3, -d / 2F, w, h, d);
		mid(house, Skin.SHELL, -h * 2 + 4, -d / 2F + 2, w * 3 / 4, h, d - 5);
		if (d > 18) mid(house, Skin.SHELL, -h * 2 + 1, -d / 2F + 5, w / 2, 3, d - 12);
	}

	private void spines() {
		int number = Math.clamp((int) (backLength / 4.5), 3, 7);
		int raised = part(trunk, Joint.STILL, 0, backY - (form.back() == Back.SHELL ? 6 : 0), backZ);
		for (int i = 0; i < number; i++) {
			int length = 5 + (int) (8 * Math.sin((i + 1) * Math.PI / (number + 1)));
			int spine = part(raised, Joint.STILL, 0, 1, (i + 0.5F) * backLength / number, -0.4F, 0, 0, 0, 0);
			mid(spine, Skin.HORN, -length, -1.5F, 2, length, 3);
			mid(spine, Skin.HORN, -length - 3, -0.5F, 1, 3, 1);
		}
	}
}
