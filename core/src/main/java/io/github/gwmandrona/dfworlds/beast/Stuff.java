package io.github.gwmandrona.dfworlds.beast;

import java.util.List;

/** What a beast is made of, how that holds up in a fight, and what is left of it. */
public enum Stuff {
	FLESH(1, Weakness.NONE, "flesh"),
	STONE(1.05, Weakness.PICK, "granite", "basalt", "obsidian", "marble", "slate", "gneiss", "chert", "sandstone", "limestone", "rhyolite", "gabbro", "stone", "rock"),
	METAL(1.15, Weakness.MACE, "copper", "iron", "bronze", "silver", "brass", "steel", "gold", "lead", "tin", "zinc", "nickel", "metal"),
	GEM(0.9, Weakness.MACE, "ruby", "emerald", "sapphire", "amethyst", "garnet", "jade", "opal", "topaz", "diamond", "quartz", "turquoise", "gem"),
	GLASS(0.75, Weakness.MACE, "glass", "green glass", "clear glass", "crystal glass"),
	ICE(0.9, Weakness.FIRE, "ice"),
	SNOW(0.6, Weakness.FIRE, "snow"),
	SALT(0.75, Weakness.PICK, "salt", "rock salt"),
	COAL(0.8, Weakness.PICK, "coal", "lignite", "charcoal"),
	AMBER(0.85, Weakness.PICK, "amber"),
	CORAL(0.85, Weakness.PICK, "coral"),
	MUD(0.85, Weakness.NONE, "mud", "clay"),
	FILTH(0.75, Weakness.NONE, "grime and filth", "grime", "filth", "vomit", "muck"),
	ASH(0.5, Weakness.NONE, "ash"),
	WATER(0.65, Weakness.NONE, "water"),
	STEAM(0.5, Weakness.NONE, "steam", "smoke", "mist", "shadow"),
	FLAME(0.6, Weakness.WATER, "flame", "fire");

	/** What hurts it more than anything else. */
	public enum Weakness { NONE, PICK, MACE, FIRE, WATER }

	private final double health;
	private final Weakness weakness;
	private final List<String> matters;

	Stuff(double health, Weakness weakness, String... matters) {
		this.health = health;
		this.weakness = weakness;
		this.matters = List.of(matters);
	}

	/** How much it can take, compared with flesh. */
	public double health() { return health; }
	public Weakness weakness() { return weakness; }
	/** What exactly it may be, such as "obsidian". */
	public List<String> matters() { return matters; }

	/** Blades and arrows do little to these. */
	public boolean isHard() { return this == STONE || this == METAL || this == GEM; }
	/** These have no firm surface. */
	public boolean isLoose() { return this == MUD || this == FILTH || this == ASH || this == WATER || this == STEAM || this == SNOW || this == FLAME; }
	/** Arrows fly right through these. The other loose ones have a weakness that takes a bow or a bottle to use. */
	public boolean letsArrowsThrough() { return isLoose() && weakness == Weakness.NONE; }
	/** True if one can see through it. */
	public boolean isClear() { return this == GLASS || this == ICE || this == WATER || this == STEAM; }
	/** Nothing of it burns or bleeds, so fire does it no harm. */
	public boolean isFireproof() { return this == FLAME || this == METAL || this == STONE; }
}
