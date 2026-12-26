package io.github.gwmandrona.dfworlds.machine;

/** What a screw pump does with the water or lava below it. */
public enum PumpMode {
	STREAM("Stream", "It pours out in front while the pump runs, and stops with it."),
	FILL("Fill", "It fills the basin in front, up to the height of the pump."),
	DRAIN("Drain", "It empties what is below, layer by layer.");

	private final String title;
	private final String effect;

	PumpMode(String title, String effect) {
		this.title = title;
		this.effect = effect;
	}

	public String title() {
		return title;
	}

	public String effect() {
		return effect;
	}

	public PumpMode next() {
		return values()[(ordinal() + 1) % values().length];
	}
}
