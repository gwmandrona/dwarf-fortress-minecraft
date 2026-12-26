package io.github.gwmandrona.dfworlds.sound;

import java.util.Random;

/** Plays a {@link Piece} and records it. This takes a moment, so do it away from the game's own thread. */
public final class Studio {
	private static final int RATE = Recording.RATE;
	/** Lengths of the echoes, in samples at this rate. No two share a divisor, so they never fall together. */
	private static final int[] ECHOES = {809, 863, 929, 983, 1031, 1087, 1129, 1171};
	private static final int[] SCATTER = {401, 319, 247, 163};
	/** The right ear hears the echoes a little later. */
	private static final int APART = 17;
	/** How loud a recording is on the whole, so that no piece is louder than the others. */
	private static final double LOUDNESS = 0.12;
	/** Peaks above this are pressed together, and none gets past 1. */
	private static final double KNEE = 0.6;
	/** How far the highest peak may go past 1 before that. */
	private static final double PRESSED = 1.5;

	private Studio() {
	}

	/**
	 * @param channels 1 for something that is heard from one place, 2 for music all around
	 * @param seed     small differences between two notes. The same seed gives the same recording.
	 */
	public static Recording record(Piece piece, int channels, long seed) {
		int length = (int) (piece.seconds() * RATE);
		// A loop is played twice, and the second time is kept: by then it has its own echoes in it.
		int rounds = piece.loops() ? 2 : 1;
		float[][] dry = new float[channels][length];
		Random random = new Random(seed);
		for (Note note : piece.notes()) {
			float[] sound = note.voice().play(note, new Random(random.nextLong()));
			int start = (int) (note.start() * RATE);
			for (int c = 0; c < channels; c++) {
				double side = channels == 1 ? 1 : Math.sqrt(1 + (c == 0 ? -note.pan() : note.pan()));
				float[] into = dry[c];
				for (int i = 0; i < sound.length; i++) {
					int at = start + i;
					if (at >= length) {
						if (!piece.loops()) break;
						at %= length;
					}
					if (at >= 0) into[at] += (float) (sound[i] * side);
				}
			}
		}
		float[][] mixed = new float[channels][];
		double loudest = 1e-6, power = 1e-9;
		for (int c = 0; c < channels; c++) {
			mixed[c] = echo(dry[c], piece.room(), c * APART, rounds);
			for (float s : mixed[c]) {
				loudest = Math.max(loudest, Math.abs(s));
				power += s * s / length / channels;
			}
		}
		short[] samples = new short[length * channels];
		double gain = Math.min(PRESSED / loudest, LOUDNESS / Math.sqrt(power));
		int fade = piece.loops() ? 0 : Math.min(length, RATE / 2);
		for (int i = 0; i < length; i++) {
			double end = length - i < fade ? (double) (length - i) / fade : 1;
			for (int c = 0; c < channels; c++) samples[i * channels + c] = (short) Math.round(press(mixed[c][i] * gain) * end * Short.MAX_VALUE);
		}
		return new Recording(samples, channels);
	}

	private static double press(double s) {
		double over = Math.abs(s) - KNEE;
		return over <= 0 ? s : Math.signum(s) * (KNEE + (1 - KNEE) * 0.98 * Math.tanh(over / (1 - KNEE)));
	}

	/** Eight echoes side by side, then four that scatter them (Schroeder's reverberator, with Moorer's damping). */
	private static float[] echo(float[] dry, Piece.Room room, int apart, int rounds) {
		float[] wet = new float[dry.length];
		for (int length : ECHOES) {
			double[] line = new double[length + apart];
			double dull = 0;
			for (int round = 0, at = 0; round < rounds; round++) {
				boolean last = round == rounds - 1;
				for (int i = 0; i < dry.length; i++) {
					double out = line[at];
					dull += (1 - room.damping) * (out - dull);
					line[at] = dry[i] + dull * room.feedback;
					if (last) wet[i] += (float) out;
					if (++at == line.length) at = 0;
				}
			}
		}
		for (int length : SCATTER) {
			double[] line = new double[length + apart];
			for (int round = 0, at = 0; round < rounds; round++) {
				boolean last = round == rounds - 1;
				for (int i = 0; i < wet.length; i++) {
					double held = line[at], in = wet[i];
					line[at] = in + held * 0.5;
					if (last) wet[i] = (float) (held - in);
					if (++at == line.length) at = 0;
				}
			}
		}
		// Without this, low notes pile up into a rumble.
		double low = 0;
		if (rounds > 1) for (float s : wet) low += 0.03 * (s - low);
		for (int i = 0; i < dry.length; i++) {
			low += 0.03 * (wet[i] - low);
			wet[i] = (float) (dry[i] + (wet[i] - low) * room.wet * 0.4);
		}
		return wet;
	}
}
