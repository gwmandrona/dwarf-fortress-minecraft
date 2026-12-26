package io.github.gwmandrona.dfworlds.monster;

import java.util.Arrays;

/** Moves the parts of a body. All of it follows from what the monster does and how long it has done so. */
public final class Poser {
	/** Ticks that a plain blow takes, and the one at which it lands. */
	public static final int BLOW = 15, BLOW_LANDS = 6;
	/** What each part turns by, in the order of {@link #offsets}. */
	private static final int Y = 1, Z = 2, XR = 3, YR = 4, ZR = 5, XS = 6, YS = 7, ZS = 8;
	private static final float PI = (float) Math.PI;
	/** The order in which the heads of a hydra give up. The one in the middle holds out longest. */
	private static final int[] FALLS = {1, 4, 3, 6, 2, 5, 0};
	private static final float[] LOWER_LIMP = {1, 1, 0.8F, 0.35F, 0, 0}, UPPER_LIMP = {1.25F, 1.25F, 1, 0.5F, 0.1F, 0};

	/**
	 * What decides on the pose. Times are in ticks, angles in radians.
	 *
	 * @param stride how far it has walked, and speed from 0 to 1
	 * @param yaw    where it looks, seen from where its body points. The second head of an ettin has its own.
	 * @param blow   ticks since it began to strike, or -1
	 * @param blows  how often it has struck, so that it takes turns between its arms or heads
	 * @param move   what else it does, or null
	 * @param aloft  1 while it flies
	 * @param heads  how many heads of a hydra still hold themselves up
	 * @param blind  1 while something is in its eye
	 */
	public record State(float age, float stride, float speed, float yaw, float yaw2, float pitch, float blow, int blows, Move move, float time, float aloft, float heads, float blind,
			boolean alive) {}

	private final Body body;
	private final float[][] offsets;
	private State now;

	public Poser(Body body) {
		this.body = body;
		offsets = new float[body.parts().size()][9];
	}

	/** For each part: x, y, z, its three turns, and its three scales, to be added to how it was made. Scales are to be multiplied. */
	public float[][] pose(State state) {
		now = state;
		for (float[] part : offsets) {
			Arrays.fill(part, 0);
			part[XS] = part[YS] = part[ZS] = 1;
		}
		switch (body.breed()) {
			case DRAGON -> dragon();
			case HYDRA -> hydra();
			case ROC -> roc();
			default -> giant();
		}
		return offsets;
	}

	// --- Helpers ------------------------------------------------------------------------------------------------------

	private void turn(String name, float x, float y, float z) {
		int part = body.find(name);
		if (part < 0) return;
		offsets[part][XR] += x;
		offsets[part][YR] += y;
		offsets[part][ZR] += z;
	}

	private void shift(String name, float y, float z) {
		int part = body.find(name);
		if (part < 0) return;
		offsets[part][Y] += y;
		offsets[part][Z] += z;
	}

	private void scale(String name, float x, float y, float z) {
		int part = body.find(name);
		if (part < 0) return;
		offsets[part][XS] *= x;
		offsets[part][YS] *= y;
		offsets[part][ZS] *= z;
	}

	private static float sin(double angle) { return (float) Math.sin(angle); }

	/** From 0 before one time to 1 after another, without a jerk. */
	private static float ease(float time, float from, float to) {
		float part = Math.clamp((time - from) / (to - from), 0, 1);
		return part * part * (3 - 2 * part);
	}

	/** Up between the first two times, and down again between the last two. */
	private static float hold(float time, float from, float up, float down, float to) { return ease(time, from, up) - ease(time, down, to); }

	private boolean does(Move move) { return now.move == move; }

	/** The blow as a wave that is highest when it lands. */
	private float strike() { return now.blow < 0 ? 0 : hold(now.blow, 1, BLOW_LANDS, BLOW_LANDS + 1, BLOW); }

	/** What it does just before: drawing back. */
	private float windup() { return now.blow < 0 ? 0 : hold(now.blow, 0, 3, 3, BLOW_LANDS); }

	private float sway(double speed, double phase) { return now.alive ? sin(now.age * speed + phase) : 0; }

	private void fourLegs(float swing) {
		for (String name : new String[] {"fr", "fl", "hr", "hl"}) {
			float phase = now.stride + (name.equals("fr") || name.equals("hl") ? 0 : PI);
			float leg = sin(phase + PI / 2) * swing * now.speed, lift = Math.max(0, -sin(phase)) * 0.55F * now.speed;
			turn("leg." + name, leg - lift * 0.4F, 0, 0);
			turn("shin." + name, lift, 0, 0);
			turn("foot." + name, -leg - lift * 0.6F, 0, 0);
		}
		shift("body", sin(now.stride * 2) * 0.5F * now.speed, 0);
	}

	private void breathe(String part) {
		float breath = sway(0.07, 0) * 0.012F;
		scale(part, 1 + breath, 1 + breath * 0.7F, 1);
	}

	// --- Those on four legs -------------------------------------------------------------------------------------------

	private void dragon() {
		fourLegs(0.5F);
		breathe("belly");
		float strike = strike(), windup = windup(), time = now.time;
		for (int i = 0; i < 6; i++) turn("neck" + i, sway(0.05, i * 0.5) * 0.012F, now.yaw / 8 + sway(0.04, i * 0.6) * 0.015F, 0);
		turn("head", now.pitch * 0.7F, now.yaw / 4, 0);
		turn("jaw", (sway(0.07, 1) + 1) * 0.02F, 0, 0);
		for (int i = 0; i < 11; i++) turn("tail" + i, sway(0.04, i * 0.4) * 0.01F, sway(0.05, -i * 0.45) * 0.045F + sin(now.stride - i * 0.4) * 0.05F * now.speed, 0);
		// The neck draws back like a bow, and shoots forward and down.
		turn("neck0", strike * 0.5F - windup * 0.3F, 0, 0);
		turn("neck1", strike * 0.3F - windup * 0.2F, 0, 0);
		turn("neck3", -strike * 0.1F + windup * 0.25F, 0, 0);
		turn("neck4", -strike * 0.2F + windup * 0.2F, 0, 0);
		turn("neck5", -strike * 0.2F, 0, 0);
		turn("jaw", now.blow < 0 ? 0 : hold(now.blow, 1, 5, 6, 8) * 0.75F, 0, 0);
		if (does(Move.FIRE)) {
			float inhale = hold(time, 0, 16, 18, 23), blow = hold(time, 18, 23, 54, 60);
			turn("neck0", -inhale * 0.42F + blow * 0.3F, 0, 0);
			turn("neck1", -inhale * 0.2F + blow * 0.12F, 0, 0);
			turn("neck3", inhale * 0.22F, 0, 0);
			turn("neck4", inhale * 0.3F, 0, 0);
			turn("head", inhale * 0.15F - blow * 0.12F, blow * sin(time * 0.35) * 0.05F, 0);
			turn("jaw", inhale * 0.1F + blow * 0.72F, 0, 0);
			scale("chest", 1 + inhale * 0.07F, 1 + inhale * 0.04F, 1);
		}
		if (does(Move.TAIL)) {
			// Once around itself, with the tail behind.
			float coil = hold(time, 0, 12, 13, 17), spin = ease(time, 13, 25), whip = hold(time, 13, 17, 21, 28);
			turn("body", 0, coil * 0.45F - spin * 2 * PI, 0);
			for (int i = 0; i < 11; i++) turn("tail" + i, i < 2 ? -coil * 0.06F : 0.01F, -coil * 0.11F + whip * 0.09F, 0);
			for (int i = 0; i < 6; i++) turn("neck" + i, 0, coil * 0.12F - whip * 0.1F, 0);
			shift("body", whip * 2, 0);
		}
	}

	private void hydra() {
		fourLegs(0.45F);
		breathe("chest");
		for (int i = 0; i < 9; i++) turn("tail" + i, 0, sway(0.06, -i * 0.5) * 0.05F + sin(now.stride - i * 0.4) * 0.05F * now.speed, 0);
		int up = Math.clamp((int) Math.ceil(now.heads), 1, 7);
		for (int h = 0; h < 7; h++) {
			float limp = Math.clamp(FALLS[h] + 1 - now.heads, 0, 1), awake = 1 - limp;
			float strike = FALLS[h] == now.blows % up ? strike() : 0, windup = FALLS[h] == now.blows % up ? windup() : 0, rear = 0;
			if (does(Move.FRENZY)) {
				rear = hold(now.time, h * 0.8F, 14 + h * 0.8F, 46, 52);
				float beat = now.time - Move.FRENZY.warning() - h % 3 * 2 + 4;
				float bite = beat < 0 || now.time > 48 ? 0 : hold(beat % Move.FRENZY_BITE, 0, 3, 4, 8);
				strike = Math.max(strike, bite);
				rear *= 1 - bite;
			}
			strike *= awake;
			boolean upper = h % 2 == 1;
			for (int i = 0; i < 6; i++) {
				String neck = "neck" + h + "." + i;
				Body.Part made = body.parts().get(body.find(neck));
				float[] fallen = upper ? UPPER_LIMP : LOWER_LIMP;
				float hang = fallen[i] - (i == 0 ? 0 : fallen[i - 1]) - made.xr();
				turn(neck, hang * limp, 0, 0);
				// They weave in and out like snakes, each in its own time.
				turn(neck, awake * sway(0.05 + h * 0.004, h * 1.9 + i * 0.6) * 0.05F, awake * (sway(0.043 + h * 0.003, h * 2.3 + i * 0.5) * 0.06F + now.yaw / 9), 0);
				turn(neck, awake * (i == 0 ? -rear * 0.35F - windup * 0.3F + strike * (upper ? 0.65F : 0.4F) : i == 1 ? strike * 0.15F - rear * 0.1F : (rear + windup) * 0.12F - strike * 0.12F), 0, 0);
			}
			turn("head" + h, awake * (now.pitch * 0.6F + sway(0.09, h) * 0.05F) + limp * 0.1F, awake * now.yaw / 5, limp * (h % 2 == 0 ? 0.5F : -0.4F));
			turn("jaw" + h, awake * (Math.max(0, sway(0.06, h * 2.1)) * 0.12F + strike * 0.5F * (strike < 0.95F ? 1 : 0.3F) + rear * 0.45F) + limp * 0.3F, 0, 0);
		}
	}

	private void roc() {
		float strike = strike(), windup = windup(), time = now.time, aloft = now.aloft;
		float gust = does(Move.GUST) ? hold(time, 0, 10, 28, 34) : 0, open = Math.max(aloft, gust);
		boolean dives = does(Move.SNATCH) && time > Move.SNATCH.warning();
		for (int i = 0; i < 3; i++) turn("neck" + i, sway(0.06, i) * 0.015F, now.yaw / 6, 0);
		turn("head", now.pitch * 0.7F, now.yaw / 2 + (now.alive && now.speed < 0.1F ? Math.round(sin(now.age * 0.021)) * 0.12F : 0), 0);
		turn("neck0", strike * 0.75F - windup * 0.35F + aloft * 0.55F, 0, 0);
		turn("neck1", strike * 0.3F + aloft * 0.15F, 0, 0);
		turn("head", -strike * 0.35F - aloft * 0.95F, 0, 0);
		turn("jaw", windup * 0.4F + gust * 0.35F + (does(Move.SNATCH) ? hold(time, 0, 6, 20, 28) * 0.5F : 0), 0, 0);
		// Lies level in the air, and rears up for a gust.
		turn("body", aloft * (dives ? 0.15F : 0.3F) - gust * 0.25F, 0, 0);
		shift("body", -gust * 2, 0);
		float flap = now.age * 0.42F, beat = (time - 18) * 2 * PI / 6;
		for (int side = -1; side <= 1; side += 2) {
			String name = side < 0 ? "r" : "l";
			float fold = 1 - open;
			turn("wing." + name, -fold * PI / 2 * 0.96F, -side * fold * PI / 2 * 0.97F, 0);
			turn("fore." + name, 0, 0, side * fold * 0.05F);
			scale("wing." + name, 1 - fold * 0.4F, 1, 1 - fold * 0.15F);
			float stroke = gust > 0 ? time < 18 ? -0.95F * gust : -sin(beat + PI / 2) * 0.9F * gust : sin(flap) * 0.6F * aloft;
			float late = gust > 0 ? time < 18 ? -0.35F * gust : -sin(beat + PI / 2 - 0.8) * 0.4F * gust : sin(flap - 0.9) * 0.35F * aloft;
			turn("wing." + name, 0, 0, side * stroke);
			turn("fore." + name, 0, 0, side * (late + aloft * 0.1F));
			turn("hand." + name, 0, 0, side * late * 0.8F);
			float phase = now.stride + (side > 0 ? 0 : PI), step = sin(phase) * 0.6F * now.speed * (1 - aloft);
			turn("leg." + name, step - (dives ? 0.95F : -0.75F) * aloft + gust * 0.25F, 0, 0);
			turn("shin." + name, Math.max(0, sin(phase + 1.6)) * 0.5F * now.speed * (1 - aloft) + (dives ? 0.1F : 0.4F) * aloft, 0, 0);
			turn("foot." + name, -step * 0.8F + aloft * (dives ? 0.5F : 1.1F), 0, 0);
		}
	}

	// --- Those on two legs --------------------------------------------------------------------------------------------

	private void giant() {
		float time = now.time, dazed = does(Move.DAZED) ? hold(time, 0, 5, 60, 70) : 0;
		boolean charges = does(Move.CHARGE) && time >= Move.CHARGE.warning();
		float reach = charges ? 0.95F : 0.6F, pace = Math.max(now.speed, charges ? 0.9F : 0);
		boolean hoofed = body.breed() == Breed.MINOTAUR;
		breathe("chest");
		for (int side = -1; side <= 1; side += 2) {
			String name = side < 0 ? "r" : "l";
			float phase = now.stride * (charges ? 1.4F : 1) + (side > 0 ? 0 : PI), leg = sin(phase + PI / 2) * reach * pace, lift = Math.max(0, -sin(phase)) * (hoofed ? -0.3F : 0.8F) * pace;
			turn("leg." + name, leg - Math.abs(lift) * 0.3F, 0, 0);
			turn("shin." + name, lift, 0, 0);
			turn("foot." + name, -leg * 0.6F - lift * 0.5F, 0, 0);
			turn("arm." + name, -leg * 0.55F + sway(0.06, side) * 0.02F, 0, side * -(0.02F + sway(0.05, side) * 0.015F));
			turn("fore." + name, -Math.abs(leg) * 0.2F, 0, 0);
		}
		shift("body", Math.abs(sin(now.stride)) * -0.9F * pace, 0);
		turn("chest", 0, sin(now.stride + PI / 2) * 0.09F * pace, 0);
		// Cloth and hair give way to the legs.
		for (int i = 0; i < body.parts().size(); i++) {
			switch (body.parts().get(i).name()) {
				case "kilt.f" -> offsets[i][XR] -= 0.34F * pace + sway(0.08, i) * 0.02F;
				case "kilt.b" -> offsets[i][XR] += 0.3F * pace + sway(0.08, i) * 0.02F;
				case "lock" -> offsets[i][XR] += sin(now.stride * 2 + i) * 0.05F * pace + sway(0.07, i) * 0.015F;
				default -> { }
			}
		}
		for (int i = 0; i < 4; i++) turn("tail" + i, 0, sway(0.09, i * 0.6) * 0.16F, sway(0.07, i) * 0.05F);
		turn("head", now.pitch * 0.7F, now.yaw * 0.75F, 0);
		turn("head2", now.pitch * 0.7F, now.yaw2 * 0.75F, 0);
		turn("neck", 0, now.yaw * 0.2F, 0);

		if (now.blow >= 0) {
			boolean left = switch (body.breed()) {
				case CYCLOPS -> true;
				case COLOSSUS, ETTIN -> now.blows % 2 == 1;
				default -> false;
			};
			if (body.breed() == Breed.COLOSSUS || body.breed() == Breed.CYCLOPS) punch(left ? 1 : -1, now.blow - BLOW_LANDS);
			else smash(left ? 1 : -1, now.blow - BLOW_LANDS, 1);
			turn("jaw", strike() * 0.3F, 0, 0);
		}
		if (body.breed() == Breed.CYCLOPS) hurl(does(Move.HURL) ? time : -1);
		if (now.move != null) {
			switch (now.move) {
				case SLAM -> {
					float up = hold(time, 0, 18, 20, 24), down = hold(time, 20, 24, 32, 44);
					turn("belly", -up * 0.28F + down * 0.5F, 0, 0);
					turn("chest", -up * 0.15F + down * 0.45F, 0, 0);
					turn("head", up * -0.2F - down * 0.5F, 0, 0);
					for (int side = -1; side <= 1; side += 2) {
						String name = side < 0 ? "r" : "l";
						turn("arm." + name, -up * 2.75F - down * 0.75F, 0, side * up * 0.25F);
						turn("fore." + name, -up * 0.5F + down * 0.25F, 0, 0);
						turn("leg." + name, -down * 0.55F, 0, 0);
						turn("shin." + name, down * 0.95F, 0, 0);
						turn("foot." + name, -down * 0.4F, 0, 0);
					}
					shift("body", down * 5.5F, 0);
				}
				case SWEEP -> {
					float back = hold(time, 0, 15, 16, 21), out = hold(time, 2, 14, 26, 34), swing = ease(time, 16, 23) - ease(time, 26, 34);
					turn("belly", 0.12F * out, back * 0.5F - swing * 0.55F, 0);
					turn("chest", 0.15F * out, back * 0.7F - swing * 0.75F, 0);
					turn("head", 0, -(back * 1.0F - swing * 1.1F), 0);
					// Held out flat with both hands.
					turn("arm.r", -out * 1.15F, 0, out * 0.45F);
					turn("fore.r", out * 0.25F, 0, 0);
					turn("weapon.r", out * 0.35F, 0, 0);
					turn("arm.l", -out * 0.9F, 0, out * 0.4F);
					turn("fore.l", -out * 0.6F, 0, 0);
					turn("leg.r", out * 0.3F, 0, out * 0.12F);
					turn("leg.l", -out * 0.3F, 0, -out * 0.12F);
					turn("shin.l", out * 0.3F, 0, 0);
				}
				case KICK -> {
					float back = hold(time, 0, 8, 9, 12), kick = hold(time, 9, 12, 15, 26);
					turn("leg.l", back * 0.75F - kick * 1.5F, 0, 0);
					turn("shin.l", back * 0.9F + kick * 0.05F, 0, 0);
					turn("foot.l", kick * 0.35F, 0, 0);
					turn("belly", back * 0.12F - kick * 0.32F, 0, 0);
					turn("arm.r", kick * 0.6F, 0, (back + kick) * 0.4F);
					turn("arm.l", kick * 0.5F, 0, -(back + kick) * 0.5F);
				}
				case FLURRY -> {
					smash(-1, time - Move.FLURRY_BLOWS[0], 1);
					smash(1, time - Move.FLURRY_BLOWS[1], 1);
					smash(-1, time - Move.FLURRY_BLOWS[2], 0.65F);
					smash(1, time - Move.FLURRY_BLOWS[2], 0.65F);
					turn("jaw", 0.3F * hold(time, 0, 8, 46, 56), 0, 0);
					turn("jaw2", 0.35F * hold(time, 4, 12, 46, 56), 0, 0);
				}
				case CHARGE -> {
					float low = hold(time, 0, 14, 58, 66), scrape = time < 26 ? hold(time, 2, 6, 22, 26) : 0;
					turn("belly", low * 0.35F, 0, 0);
					turn("chest", low * 0.35F, 0, 0);
					turn("neck", low * 0.1F, 0, 0);
					turn("head", low * (0.05F - now.pitch * 0.7F), -now.yaw * 0.75F * low, 0);
					turn("arm.r", low * 0.75F, 0, low * 0.35F);
					turn("arm.l", low * 0.6F, 0, -low * 0.35F);
					turn("leg.l", scrape * (0.15F + sin(time * 0.75) * 0.5F), 0, 0);
					turn("shin.l", scrape * 0.35F, 0, 0);
				}
				default -> { }
			}
		}
		if (dazed > 0) {
			turn("belly", dazed * 0.18F, 0, sin(now.age * 0.16) * 0.1F * dazed);
			turn("chest", dazed * 0.2F, 0, 0);
			turn("head", dazed * (0.3F + sin(now.age * 0.3) * 0.12F), dazed * sin(now.age * 0.22) * 0.3F, dazed * sin(now.age * 0.3 + 1.5) * 0.2F);
			turn("arm.l", dazed * -1.6F, 0, dazed * 0.45F);
			turn("fore.l", dazed * -1.3F, 0, 0);
		}
		if (now.blind > 0) {
			turn("arm.l", now.blind * -1.9F, 0, now.blind * 0.75F);
			turn("fore.l", now.blind * -1.25F, 0, 0);
			turn("head", now.blind * -0.2F, now.blind * sin(now.age * 0.5) * 0.35F, 0);
			turn("arm.r", now.blind * -0.7F, 0, now.blind * (0.5F + sin(now.age * 0.35) * 0.4F));
			turn("jaw", now.blind * 0.35F, 0, 0);
		}
	}

	/**
	 * Up over the head, and down.
	 *
	 * @param time ticks since it landed, below zero before
	 * @param lean how much of its body it puts into it
	 */
	private void smash(int side, float time, float lean) {
		String name = side < 0 ? "r" : "l";
		float up = hold(time, -9, -2, -2, 0), down = hold(time, -2, 0, 2, 10);
		turn("arm." + name, -up * 2.35F - down * 0.75F, 0, side * up * 0.12F);
		turn("fore." + name, -up * 0.75F + down * 0.2F, 0, 0);
		turn("weapon." + name, -up * 0.2F - down * 0.12F, 0, 0);
		turn("belly", (-up * 0.1F + down * 0.2F) * lean, 0, 0);
		turn("chest", (-up * 0.08F + down * 0.24F) * lean, side * (-up * 0.25F + down * 0.3F), 0);
		turn("head", -down * 0.25F * lean, side * (up * 0.2F - down * 0.25F), 0);
	}

	private void punch(int side, float time) {
		String name = side < 0 ? "r" : "l";
		float back = hold(time, -6, -2, -2, 0), out = hold(time, -2, 0, 2, 9);
		turn("arm." + name, back * 0.7F - out * 1.45F, 0, side * back * -0.35F);
		turn("fore." + name, -back * 1.4F + out * 0.3F, 0, 0);
		turn("chest", out * 0.15F, side * (-back * 0.45F + out * 0.5F), 0);
		turn("belly", out * 0.12F, side * (-back * 0.15F + out * 0.2F), 0);
		turn("head", 0, side * (back * 0.5F - out * 0.6F), 0);
	}

	/** @param time ticks since it bent down for a stone, or -1 */
	private void hurl(float time) {
		boolean holds = time > 8 && time < Move.HURL.warning();
		scale("boulder", holds ? 1 : 0, holds ? 1 : 0, holds ? 1 : 0);
		if (time < 0) return;
		float bent = hold(time, 0, 8, 9, 17), up = hold(time, 9, 20, 24, 28), thrown = hold(time, 24, 28, 32, 44);
		turn("belly", bent * 0.55F - up * 0.35F + thrown * 0.25F, up * 0.25F - thrown * 0.2F, 0);
		turn("chest", bent * 0.4F - up * 0.3F + thrown * 0.3F, up * 0.3F - thrown * 0.35F, 0);
		turn("head", -bent * 0.4F + up * 0.45F - thrown * 0.3F, -up * 0.45F + thrown * 0.4F, 0);
		turn("arm.r", -bent * 0.7F - up * 2.6F - thrown * 1.3F, 0, up * 0.2F);
		turn("fore.r", bent * 0.3F - up * 0.35F + thrown * 0.3F, 0, 0);
		turn("arm.l", -bent * 0.8F - up * 1.2F + thrown * 0.6F, 0, -up * 0.35F);
		for (String name : new String[] {"r", "l"}) {
			turn("leg." + name, -bent * 0.55F, 0, 0);
			turn("shin." + name, bent * 0.95F, 0, 0);
			turn("foot." + name, -bent * 0.4F, 0, 0);
		}
		shift("body", bent * 4.5F, 0);
	}
}
