package io.github.gwmandrona.dfworlds.living;

/** The shape of something made in a strange mood. Saved by name, so never rename one. */
public enum Form {
	SWORD("weapon", "sword", "%s_sword"),
	AXE("weapon", "battle axe", "%s_axe"),
	HAMMER("weapon", "war hammer", "mace"),
	PICK("weapon", "pick", "%s_pickaxe"),
	BOW("weapon", "bow", "bow"),
	CROSSBOW("weapon", "crossbow", "crossbow"),
	HELM("helm", "helm", "%s_helmet"),
	BREASTPLATE("armor", "breastplate", "%s_chestplate"),
	SHIELD("shield", "shield", "shield"),
	HOOD("helm", "hood", "leather_helmet"),
	JERKIN("armor", "leather armor", "leather_chestplate"),
	ROBE("armor", "robe", "leather_chestplate"),
	BOOTS("shoes", "low boot", "leather_boots"),
	CROWN("crown", "", "golden_helmet"),
	/** Small things have no use of their own in Minecraft, so all of them are the same plain item with another look. */
	RING("ring", "", ""),
	AMULET("amulet", "", ""),
	FIGURINE("figurine", "", ""),
	GOBLET("goblet", "", ""),
	SCEPTER("scepter", "", "");

	private final String type;
	private final String subtype;
	private final String item;

	Form(String type, String subtype, String item) {
		this.type = type;
		this.subtype = subtype;
		this.item = item;
	}

	/** Dwarf Fortress's item type, and its subtype or an empty string. */
	String type() { return type; }
	String subtype() { return subtype; }

	/** What it is called. */
	public String title() { return this == BOOTS ? "pair of boots" : subtype.isEmpty() ? type : subtype; }

	/** The item id, without a namespace for Minecraft's own, or an empty string for small things that are carried for luck. */
	public String itemOf(String material) {
		String metal = switch (material) {
			case "gold" -> "golden";
			case "copper", "netherite" -> material;
			case "bronze", "steel", "adamantine" -> "dfworlds:" + material;
			default -> "iron";
		};
		return item.formatted(metal);
	}

	public boolean isCharm() { return item.isEmpty(); }
}
