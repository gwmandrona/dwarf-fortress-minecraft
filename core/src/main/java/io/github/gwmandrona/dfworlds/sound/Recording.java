package io.github.gwmandrona.dfworlds.sound;

/** Sound that is ready to play. With two channels, left and right take turns. */
public record Recording(short[] samples, int channels) {
	/** Samples in a second, for each channel. */
	public static final int RATE = 32_000;

	public double seconds() {
		return (double) samples.length / channels / RATE;
	}
}
