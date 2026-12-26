package io.github.gwmandrona.dfworlds.sound;

/**
 * One note of a {@link Piece}.
 *
 * @param start  in seconds
 * @param length in seconds, until it is let go. Strings and drums ring on by themselves.
 * @param pitch  in half steps, 60 is middle C and 69 is 440 Hz. For things without a pitch, higher means smaller.
 * @param force  how hard it is played, from 0 to 1
 * @param pan    from -1, left, to 1, right
 */
public record Note(Voice voice, double start, double length, double pitch, double force, double pan) {
	public double frequency() {
		return 440 * Math.pow(2, (pitch - 69) / 12);
	}
}
