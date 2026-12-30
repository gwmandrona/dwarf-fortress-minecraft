package io.github.gwmandrona.dfworlds.smithing;

/** What a smith makes to order. Saved by name, so never rename one. */
public enum Arms {
	SWORD("sword", "sword", 2),
	AXE("battle axe", "axe", 3),
	SPEAR("spear", "spear", 1),
	PICK("pick", "pickaxe", 3),
	HELM("helm", "helmet", 5),
	BREASTPLATE("breastplate", "chestplate", 8),
	DAGGER("dagger", "dagger", 1),
	GREATSWORD("greatsword", "greatsword", 4),
	HAMMER("war hammer", "war_hammer", 5),
	HALBERD("halberd", "halberd", 3),
	FLAIL("flail", "flail", 2);

	private final String title;
	private final String item;
	private final int bars;

	Arms(String title, String item, int bars) {
		this.title = title;
		this.item = item;
		this.bars = bars;
	}

	public String title() {
		return title;
	}

	/** The end of the Minecraft item's id. */
	String item() {
		return item;
	}

	public boolean isArmor() {
		return this == HELM || this == BREASTPLATE;
	}

	public boolean isWeapon() {
		return !isArmor() && this != PICK;
	}

	/** Both hands are on it, so none is left for a shield. */
	public boolean isTwoHanded() {
		return this == GREATSWORD || this == HALBERD;
	}

	/** As many as it takes on a crafting table. */
	public int bars() {
		return bars;
	}
}
