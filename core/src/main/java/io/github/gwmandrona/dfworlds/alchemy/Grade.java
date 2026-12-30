package io.github.gwmandrona.dfworlds.alchemy;

/** How clean a brew is, which depends on how well the fire was kept. Saved by name, so never rename one. */
public enum Grade {
	CRUDE("Crude", 0.6), PLAIN("Plain", 1), FINE("Fine", 1.25), PURE("Pure", 1.5);

	private final String title;
	private final double lasts;

	Grade(String title, double lasts) {
		this.title = title;
		this.lasts = lasts;
	}

	public String title() { return title; }

	/** How long it works, compared to a plain one. */
	public double lasts() { return lasts; }
}
