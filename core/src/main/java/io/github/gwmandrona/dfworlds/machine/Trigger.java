package io.github.gwmandrona.dfworlds.machine;

/** What a dwarven pressure plate waits for. */
public enum Trigger {
	ENEMIES("Enemies", "Only those who would attack you or your settlers set it off."),
	ANYONE("Anyone", "Everything that walks sets it off."),
	WATER("Water", "Water on it or beside it sets it off."),
	LAVA("Lava", "Lava on it or beside it sets it off.");

	private final String title;
	private final String effect;

	Trigger(String title, String effect) {
		this.title = title;
		this.effect = effect;
	}

	public String title() {
		return title;
	}

	public String effect() {
		return effect;
	}

	public boolean feelsSteps() {
		return this == ENEMIES || this == ANYONE;
	}

	public Trigger next() {
		return values()[(ordinal() + 1) % values().length];
	}
}
