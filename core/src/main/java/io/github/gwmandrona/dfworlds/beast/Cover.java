package io.github.gwmandrona.dfworlds.beast;

import java.util.List;

/** What a beast of flesh has on the outside. */
public enum Cover {
	SCALES("scaly", "scales", true, "jagged", "overlapping", "blocky", "set far apart", "oily"),
	FEATHERS("feathered", "feathers", true, "patchy", "downy", "long and wavy", "matted"),
	HAIR("hairy", "hair", false, "very curly", "shaggy", "matted", "short and even"),
	SKIN("", "skin", false, "leathery", "warty", "glossy", "wrinkled"),
	CHITIN("", "exoskeleton", false, "waxy", "leathery", "knobby", "polished");

	private final String adjective;
	private final String noun;
	private final boolean many;
	private final List<String> textures;

	Cover(String adjective, String noun, boolean many, String... textures) {
		this.adjective = adjective;
		this.noun = noun;
		this.many = many;
		this.textures = List.of(textures);
	}

	/** Said of a beast that does not usually have this, or empty if it needs no saying. */
	public String adjective() { return adjective; }
	public String noun() { return noun; }
	/** True for scales, which are, and false for skin, which is. */
	public boolean isMany() { return many; }
	List<String> textures() { return textures; }
}
