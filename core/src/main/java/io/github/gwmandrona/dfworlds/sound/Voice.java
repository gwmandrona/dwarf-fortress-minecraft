package io.github.gwmandrona.dfworlds.sound;

import java.util.Random;

/**
 * What can be heard in the mod's music and sounds. Each one is worked out from scratch, so the mod carries no recordings.
 */
public enum Voice {
	/** A plucked gut string over a wooden body. */
	LUTE {
		@Override
		float[] play(Note note, Random random) {
			double f = note.frequency();
			float[] out = string(f, ring(f, 3.4), note, 0.45 + 0.5 * note.force(), 0.17, 0.3, random);
			body(out, 118, 0.7);
			body(out, 245, 0.6);
			return scale(out, 0.9);
		}
	},
	/** Softer, and rings for longer. */
	HARP {
		@Override
		float[] play(Note note, Random random) {
			double f = note.frequency();
			float[] out = string(f, ring(f, 4.5), note, 0.2 + 0.3 * note.force(), 0.38, 0.22, random);
			body(out, 190, 0.5);
			return scale(out, 1.1);
		}
	},
	/** A wooden flute. */
	FLUTE {
		@Override
		float[] play(Note note, Random random) {
			double[] partials = {1, 0.32, 0.16, 0.05, 0.03};
			float[] out = blown(note, random, partials, 0.045, 0.09, 0.0045, 5.1, 0.35);
			breath(out, note, random, 0.035);
			return scale(out, 0.42);
		}
	},
	/** A bowed string that holds one note. */
	DRONE {
		@Override
		float[] play(Note note, Random random) {
			double f = note.frequency();
			double[] partials = new double[(int) Math.min(18, 4500 / f)];
			for (int k = 1; k <= partials.length; k++) partials[k - 1] = (0.8 + 0.4 * random.nextDouble()) / Math.pow(k, 1.25);
			return scale(blown(note, random, partials, 0.35, 0.5, 0.0012, 4.3, 0), 0.24);
		}
	},
	/** Four low voices that hum the same note. */
	CHOIR {
		@Override
		float[] play(Note note, Random random) {
			float[] sum = null;
			for (int singer = 0; singer < 4; singer++) {
				double detune = (random.nextDouble() - 0.5) * 0.22;
				Note own = new Note(note.voice(), note.start(), note.length(), note.pitch() + detune, note.force(), note.pan());
				double f = own.frequency();
				double[] partials = new double[(int) Math.min(26, 3200 / f)];
				for (int k = 1; k <= partials.length; k++) {
					// The throat is an "oo", somewhere between open and closed.
					partials[k - 1] = (formant(f * k, 330, 95) + 0.5 * formant(f * k, 780, 130) + 0.07 * formant(f * k, 2300, 260) + 0.02) / Math.pow(k, 0.55);
				}
				float[] one = blown(own, random, partials, 0.16 + 0.06 * random.nextDouble(), 0.24, 0.005, 4.6 + random.nextDouble(), 0.15);
				sum = sum == null ? one : add(sum, one);
			}
			return scale(sum, 0.17);
		}
	},
	/** A long horn of brass or bone. The harder it is blown, the brighter it gets. */
	HORN {
		@Override
		float[] play(Note note, Random random) {
			return brass(note, random, 0.42, 0.055);
		}
	},
	/** The same, blown until it rasps. */
	WAR_HORN {
		@Override
		float[] play(Note note, Random random) {
			float[] out = brass(note, random, 0.19, 0.03);
			double growl = 0;
			for (int i = 0; i < out.length; i++) {
				growl += 2 * Math.PI * (27 + 3 * Math.sin(i * 0.0004)) / RATE;
				out[i] = (float) Math.tanh(1.9 * out[i] * (1 + 0.33 * Math.sin(growl)));
			}
			return scale(out, 0.75);
		}
	},
	/** A small drum of skin on a frame. */
	TABOR {
		@Override
		float[] play(Note note, Random random) {
			return drum(note, random, 0.32, 0.45, 0.16);
		}
	},
	/** A big one that is felt more than heard. */
	WAR_DRUM {
		@Override
		float[] play(Note note, Random random) {
			return drum(note, random, 0.85, 0.3, 0.1);
		}
	},
	/** Little discs of metal, shaken. */
	JINGLE {
		@Override
		float[] play(Note note, Random random) {
			double[] ratios = {1, 1.21, 1.47, 1.83, 2.02}, loud = {1, 0.8, 0.7, 0.5, 0.5};
			return scale(struck(3900, ratios, loud, 0.09, 0.5, 0.22, note.force(), random), 0.3);
		}
	},
	/** Small bells in the wind. */
	CHIME {
		@Override
		float[] play(Note note, Random random) {
			double[] ratios = {1, 2.76, 5.4, 8.93}, loud = {1, 0.42, 0.2, 0.08};
			return scale(struck(note.frequency(), ratios, loud, 2.2, 0.85, 3, note.force(), random), 0.5);
		}
	},
	/** The bell of a temple. */
	BELL {
		@Override
		float[] play(Note note, Random random) {
			double[] ratios = {0.5, 1, 1.2, 1.5, 2, 2.51, 2.66, 3.01, 4.17}, loud = {0.55, 0.8, 0.6, 0.3, 0.9, 0.3, 0.25, 0.3, 0.16};
			return scale(struck(note.frequency(), ratios, loud, 4.2, 0.75, 7, note.force(), random), 0.34);
		}
	},
	/** Hammer on hot iron on an anvil. */
	ANVIL {
		@Override
		float[] play(Note note, Random random) {
			double[] ratios = {1, 1.58, 2.24, 2.92, 3.76, 4.7}, loud = {0.8, 1, 0.6, 0.45, 0.3, 0.2};
			float[] out = struck(note.frequency(), ratios, loud, 0.42, 0.5, 0.9, note.force(), random);
			burst(out, random, 0.012, 0.6 * note.force(), 0.5);
			return scale(out, 0.42);
		}
	},
	/** Mugs of clay that meet over a table. */
	MUG {
		@Override
		float[] play(Note note, Random random) {
			double[] ratios = {1, 1.71, 2.6, 3.3}, loud = {1, 0.6, 0.35, 0.2};
			float[] out = struck(note.frequency(), ratios, loud, 0.055, 0.4, 0.2, note.force(), random);
			burst(out, random, 0.006, 0.5 * note.force(), 0.3);
			return scale(out, 0.5);
		}
	},
	/** A drop that falls into a pool. */
	DRIP {
		@Override
		float[] play(Note note, Random random) {
			float[] out = new float[(int) (0.22 * RATE)];
			double phase = 0, f = note.frequency();
			for (int i = 0; i < out.length; i++) {
				double t = (double) i / RATE;
				phase += 2 * Math.PI * f * (1 + 1.1 * (1 - Math.exp(-t * 28))) / RATE;
				out[i] = (float) (Math.sin(phase) * Math.exp(-t * 34) * Math.min(1, t * 700) * note.force());
			}
			return scale(out, 0.5);
		}
	},
	/** One person who says a few words that nobody can make out. */
	TALKER {
		@Override
		float[] play(Note note, Random random) {
			return scale(talk(note, random), 0.5);
		}
	},
	/** Air that moves. */
	WIND {
		@Override
		float[] play(Note note, Random random) {
			float[] out = new float[(int) (note.length() * RATE)];
			double f = note.frequency(), low = 0, band = 0, drift = random.nextDouble() * 6;
			for (int i = 0; i < out.length; i++) {
				double t = (double) i / RATE, x = t / note.length();
				double gust = f * (1 + 0.35 * Math.sin(drift + t * 0.7) + 0.2 * Math.sin(drift * 2 + t * 1.9));
				double k = 2 * Math.sin(Math.PI * gust / RATE);
				low += k * band;
				double high = random.nextDouble() * 2 - 1 - low - 0.22 * band;
				band += k * high;
				out[i] = (float) (band * Math.sin(Math.PI * x) * Math.sin(Math.PI * x) * note.force());
			}
			return scale(out, 0.35);
		}
	};

	private static final int RATE = Recording.RATE;

	/** One wave, looked up instead of worked out: choirs and horns need millions of them. */
	private static final float[] WAVE = new float[8192];
	private static final double PER_TURN = WAVE.length / (2 * Math.PI);

	static {
		for (int i = 0; i < WAVE.length; i++) WAVE[i] = (float) Math.sin(i / PER_TURN);
	}

	private static double sine(double phase) {
		return WAVE[(int) (phase * PER_TURN) & WAVE.length - 1];
	}

	/** The sound of one note alone. It may be longer than the note. */
	abstract float[] play(Note note, Random random);

	// --- Strings -----------------------------------------------------------------------------------------------------

	/** High strings fall silent sooner. */
	private static double ring(double frequency, double seconds) {
		return seconds * Math.pow(Math.min(1.6, 220 / frequency), 0.55);
	}

	/**
	 * The shape of the plucked string goes around in a loop as long as the string, and loses its edge on the way (Karplus and Strong, 1983).
	 *
	 * @param bright how sharp the pluck is, from 0 to 1
	 * @param where  where it is plucked, as a part of its length
	 * @param damp   how quickly high sounds are lost, up to 0.5
	 */
	private static float[] string(double frequency, double ring, Note note, double bright, double where, double damp, Random random) {
		double period = RATE / frequency - damp;
		int whole = (int) (period - 0.2);
		double part = period - whole, all = (1 - part) / (1 + part);
		double keep = Math.pow(10, -3 * RATE / frequency / (ring * RATE));
		double[] plucked = new double[whole];
		// A string pulled aside at one point holds these waves. Pulled harder, the high ones are louder.
		double fall = 1.75 - 1.1 * bright, power = 0;
		int waves = (int) Math.min(40, 9000 / frequency);
		for (int k = 1; k <= waves; k++) {
			double loud = Math.sin(Math.PI * k * where) / Math.pow(k, fall) * (0.85 + 0.3 * random.nextDouble()), phase = random.nextDouble() * 2 * Math.PI;
			for (int i = 0; i < whole; i++) plucked[i] += loud * sine(phase + 2 * Math.PI * k * i / whole);
		}
		for (int i = 0; i < whole; i++) {
			plucked[i] += 0.12 * bright * (random.nextDouble() * 2 - 1);
			power += plucked[i] * plucked[i] / whole;
		}
		double level = 0.3 * note.force() / Math.sqrt(power + 1e-9);
		for (int i = 0; i < whole; i++) plucked[i] *= level;

		double held = note.length() + 0.06;
		float[] out = new float[(int) (Math.min(ring * 1.1, held + 0.5) * RATE)];
		double before = 0, allIn = 0, allOut = 0;
		for (int i = 0, at = 0; i < out.length; i++, at = at + 1 == whole ? 0 : at + 1) {
			double now = plucked[at];
			double lost = keep * ((1 - damp) * now + damp * before);
			before = now;
			allOut = all * (lost - allOut) + allIn;
			allIn = lost;
			plucked[at] = allOut;
			double t = (double) i / RATE;
			out[i] = (float) (now * Math.min(1, i / 24.0) * (t < held ? 1 : Math.exp(-(t - held) * 11)));
		}
		return fadeEnd(out, 0.03);
	}

	/** Adds what a wooden body gives back at one of its own pitches. */
	private static void body(float[] out, double frequency, double share) {
		double r = Math.exp(-Math.PI * 45 / RATE), a = 2 * r * Math.cos(2 * Math.PI * frequency / RATE), b = -r * r, gain = (1 - r * r) / 2;
		double one = 0, two = 0, inOne = 0, inTwo = 0;
		for (int i = 0; i < out.length; i++) {
			double in = out[i], y = gain * (in - inTwo) + a * one + b * two;
			inTwo = inOne;
			inOne = in;
			two = one;
			one = y;
			out[i] += (float) (share * y);
		}
	}

	// --- Wind and voices ---------------------------------------------------------------------------------------------

	private static double formant(double frequency, double middle, double width) {
		double d = (frequency - middle) / width;
		return 1 / (1 + d * d);
	}

	/**
	 * A held note made of plain waves.
	 *
	 * @param sway  how far the pitch swings, as a share of it, {@code speed} times a second once the note has settled
	 * @param scoop half steps below the note where it begins
	 */
	private static float[] blown(Note note, Random random, double[] partials, double attack, double release, double sway, double speed, double scoop) {
		float[] out = new float[(int) ((note.length() + release * 4) * RATE)];
		double[] phases = new double[partials.length];
		for (int k = 0; k < phases.length; k++) phases[k] = random.nextDouble() * 2 * Math.PI;
		double total = 0, f = note.frequency(), turn = random.nextDouble() * 6, waver = 0;
		for (double p : partials) total += p * p;
		total = Math.sqrt(total) * 1.2;
		for (int i = 0; i < out.length; i++) {
			double t = (double) i / RATE;
			waver += 0.0006 * (random.nextDouble() - 0.5 - waver * 0.4);
			double settled = Math.min(1, Math.max(0, (t - 0.18) * 3));
			double pitch = f * (1 + sway * settled * Math.sin(turn + 2 * Math.PI * speed * t) + waver * 0.06) * (1 - scoop * 0.058 * Math.exp(-t * 28));
			double loud = (1 - Math.exp(-t / attack * 2.2)) * (t < note.length() ? 1 : Math.exp(-(t - note.length()) / release * 2));
			double sum = 0;
			for (int k = 0; k < partials.length; k++) {
				if (pitch * (k + 1) > RATE * 0.45) break;
				phases[k] += 2 * Math.PI * pitch * (k + 1) / RATE;
				// High parts come in later, as they do when someone begins to blow.
				sum += partials[k] * sine(phases[k]) * (k == 0 ? 1 : loud);
			}
			out[i] = (float) (sum / total * loud * note.force());
		}
		return fadeEnd(out, 0.02);
	}

	private static void breath(float[] out, Note note, Random random, double share) {
		double low = 0, band = 0, k = 2 * Math.sin(Math.PI * Math.min(5000, note.frequency() * 2.1) / RATE);
		for (int i = 0; i < out.length; i++) {
			double t = (double) i / RATE;
			low += k * band;
			band += k * (random.nextDouble() * 2 - 1 - low - 0.5 * band);
			double loud = (share + 0.1 * Math.exp(-t * 32)) * Math.min(1, t * 120) * (t < note.length() ? 1 : Math.exp(-(t - note.length()) * 25));
			out[i] += (float) (band * loud * note.force());
		}
	}

	/** @param dull how fast its higher parts grow quiet */
	private static float[] brass(Note note, Random random, double dull, double attack) {
		double f = note.frequency();
		int count = (int) Math.min(24, 9000 / f);
		float[] out = new float[(int) ((note.length() + 0.35) * RATE)];
		double[] phases = new double[count];
		double turn = random.nextDouble() * 6, waver = 0, drop = Math.exp(-dull * 0.5);
		for (int i = 0; i < out.length; i++) {
			double t = (double) i / RATE;
			waver += 0.0009 * (random.nextDouble() - 0.5 - waver * 0.4);
			double swell = Math.min(1, 0.72 + 0.28 * t / Math.max(0.3, note.length()));
			double loud = (1 - Math.exp(-t / attack)) * swell * (t < note.length() ? 1 : Math.exp(-(t - note.length()) * 15));
			double pitch = f * (1 + 0.003 * Math.sin(turn + 2 * Math.PI * 4.7 * t) * Math.min(1, t) + waver * 0.09) * (1 - 0.045 * Math.exp(-t * 24));
			// Louder is brighter.
			double each = Math.exp(-dull / (0.25 + 0.75 * loud * note.force())), part = 1, sum = 0;
			for (int k = 0; k < count; k++) {
				phases[k] += 2 * Math.PI * pitch * (k + 1) / RATE;
				sum += part * (k == 0 ? 0.75 : 1) * sine(phases[k] + k * 0.6);
				part *= each;
			}
			out[i] = (float) (sum * Math.sqrt(1 - each * each) * loud * note.force() * (1 - drop * 0.1));
		}
		return scale(fadeEnd(out, 0.02), 0.6);
	}

	/** Vowels of a voice that change several times a second, with short gaps, dulled as if by distance. */
	private static float[] talk(Note note, Random random) {
		double[][] vowels = {{700, 1150}, {480, 1700}, {320, 2100}, {480, 900}, {340, 800}, {560, 1300}};
		float[] out = new float[(int) (note.length() * RATE)];
		double f = note.frequency(), phase = 0, first = 500, second = 1200, wantFirst = 500, wantSecond = 1200, tilt = random.nextDouble();
		double[] a = new double[2], b = new double[2];
		double loud = 0, want = 0, smooth = 0, held = 0, deep = 0;
		int next = 0;
		boolean gap = true;
		for (int i = 0; i < out.length; i++) {
			if (i >= next) {
				gap = !gap && random.nextInt(3) > 0;
				double[] vowel = vowels[random.nextInt(vowels.length)];
				wantFirst = vowel[0];
				wantSecond = vowel[1];
				want = gap ? 0 : 0.5 + 0.5 * random.nextDouble();
				tilt = random.nextDouble();
				next = i + (int) (RATE * (gap ? 0.03 + 0.09 * random.nextDouble() : 0.09 + 0.14 * random.nextDouble()));
			}
			double t = i / (double) out.length;
			loud += 0.0028 * (want - loud);
			first += 0.0012 * (wantFirst - first);
			second += 0.0012 * (wantSecond - second);
			double pitch = f * (1.12 - 0.22 * t + 0.1 * (tilt - 0.5) + 0.05 * Math.sin(i * 0.0011));
			phase += pitch / RATE;
			phase -= Math.floor(phase);
			double source = phase < 0.6 ? Math.sin(Math.PI * phase / 0.6) - 0.6 : -0.6;
			source += 0.05 * (random.nextDouble() - 0.5);
			// Lips let through what changes, not what stands still.
			double sharp = 3 * (source - 0.93 * held);
			held = source;
			double one = resonate(a, sharp, first, 90), two = resonate(b, sharp, second, 130);
			smooth += 0.45 * (one + 0.7 * two - smooth);
			deep += 0.055 * (smooth - deep);
			out[i] = (float) ((smooth - deep) * loud * note.force() * Math.min(1, Math.min(i, out.length - i) / 800.0));
		}
		return out;
	}

	private static double resonate(double[] state, double in, double frequency, double width) {
		double r = 1 - Math.PI * width / RATE;
		double y = in * (1 - r) * 2.2 + 2 * r * Math.cos(2 * Math.PI * frequency / RATE) * state[0] - r * r * state[1];
		state[1] = state[0];
		state[0] = y;
		return y;
	}

	// --- Things that are hit -----------------------------------------------------------------------------------------

	private static float[] drum(Note note, Random random, double ring, double slap, double bend) {
		double f = note.frequency();
		double[] ratios = {1, 1.59, 2.14, 2.65}, loud = {1, 0.42, 0.2, 0.1};
		float[] out = new float[(int) (ring * 1.6 * RATE)];
		double[] phases = new double[ratios.length];
		double smooth = 0;
		for (int i = 0; i < out.length; i++) {
			double t = (double) i / RATE, bent = 1 + bend * note.force() * 2 * Math.exp(-t * 30), sum = 0;
			for (int k = 0; k < ratios.length; k++) {
				phases[k] += 2 * Math.PI * f * ratios[k] * bent / RATE;
				sum += loud[k] * Math.sin(phases[k]) * Math.exp(-t * 4.6 / ring * (1 + 1.1 * k));
			}
			smooth += 0.32 * (random.nextDouble() * 2 - 1 - smooth);
			sum += slap * (0.4 + note.force()) * smooth * Math.exp(-t * 75);
			out[i] = (float) (sum * Math.min(1, i / 20.0) * note.force());
		}
		return scale(fadeEnd(out, 0.05), 0.75);
	}

	/**
	 * Something hard that rings.
	 *
	 * @param ring  seconds until its lowest part is a third as loud
	 * @param fall  how much sooner the higher parts go quiet, less than 1
	 * @param until seconds that are worked out
	 */
	private static float[] struck(double frequency, double[] ratios, double[] loud, double ring, double fall, double until, double force, Random random) {
		float[] out = new float[(int) (until * RATE)];
		for (int k = 0; k < ratios.length; k++) {
			double f = frequency * ratios[k] * (1 + 0.004 * (random.nextDouble() - 0.5));
			if (f > RATE * 0.45) break;
			double fade = Math.exp(-1 / (ring * Math.pow(fall, k) * RATE)), level = loud[k] * force * Math.pow(0.55 + 0.45 * force, k);
			// Two almost equal pitches beat against each other, as in any metal that is not quite round.
			double step = 2 * Math.PI * f / RATE, other = step * 1.0011, phase = random.nextDouble() * 6;
			for (int i = 0; i < out.length; i++, level *= fade) out[i] += (float) (level * (0.7 * Math.sin(step * i) + 0.3 * Math.sin(other * i + phase)));
		}
		for (int i = 0; i < 16; i++) out[i] *= i / 16F;
		return fadeEnd(out, until / 4);
	}

	private static void burst(float[] out, Random random, double seconds, double loud, double smoothing) {
		double smooth = 0;
		for (int i = 0; i < out.length && i < seconds * 5 * RATE; i++) {
			smooth += smoothing * (random.nextDouble() * 2 - 1 - smooth);
			out[i] += (float) (smooth * loud * Math.exp(-i / (seconds * RATE)));
		}
	}

	// --- Buffers -----------------------------------------------------------------------------------------------------

	private static float[] add(float[] one, float[] other) {
		float[] longer = one.length >= other.length ? one : other, shorter = longer == one ? other : one;
		for (int i = 0; i < shorter.length; i++) longer[i] += shorter[i];
		return longer;
	}

	private static float[] scale(float[] out, double by) {
		for (int i = 0; i < out.length; i++) out[i] *= (float) by;
		return out;
	}

	/** So that nothing ends in a click. */
	private static float[] fadeEnd(float[] out, double seconds) {
		int count = Math.min(out.length, (int) (seconds * RATE));
		for (int i = 0; i < count; i++) out[out.length - 1 - i] *= (float) i / count;
		return out;
	}
}
