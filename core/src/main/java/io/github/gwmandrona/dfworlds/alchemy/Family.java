package io.github.gwmandrona.dfworlds.alchemy;

/** Kinds of substances. All of one kind share one essence in a world, their nature. Saved by name, so never rename one. */
public enum Family {
	FLOWERS("Flowers", "poppy"), FUNGI("Fungi", "red_mushroom"), HERBS("Herbs and seeds", "wheat_seeds"), STONES("Stones", "amethyst_shard"),
	METALS("Metals", "iron_nugget"), BEASTS("Parts of beasts", "feather"), REMAINS("Remains", "bone"), WATERS("From the water", "kelp");

	private final String title;
	private final String sign;

	Family(String title, String sign) {
		this.title = title;
		this.sign = sign;
	}

	public String title() { return title; }

	/** The item that stands for all of them. */
	public String sign() { return sign; }
}
