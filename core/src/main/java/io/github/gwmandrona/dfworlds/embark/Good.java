package io.github.gwmandrona.dfworlds.embark;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Something a new character can bring along. Nothing here is made of iron but the shield, so finding and working metal is
 * still up to the player.
 */
public enum Good {
	STONE_SWORD(Kind.ARMS, 1, 4, 1),
	STONE_AXE(Kind.ARMS, 1, 5, 1),
	STONE_SPEAR(Kind.ARMS, 1, 4, 1),
	BOW(Kind.ARMS, 1, 7, 1),
	ARROW(Kind.ARMS, 8, 2, 4),
	SHIELD(Kind.ARMS, 1, 8, 1),
	LEATHER_HELMET(Kind.ARMS, 1, 3, 1),
	LEATHER_CHESTPLATE(Kind.ARMS, 1, 6, 1),
	LEATHER_LEGGINGS(Kind.ARMS, 1, 5, 1),
	LEATHER_BOOTS(Kind.ARMS, 1, 3, 1),

	STONE_PICKAXE(Kind.TOOLS, 1, 4, 1),
	STONE_SHOVEL(Kind.TOOLS, 1, 2, 1),
	STONE_HOE(Kind.TOOLS, 1, 2, 1),
	FISHING_ROD(Kind.TOOLS, 1, 4, 1),
	FLINT_AND_STEEL(Kind.TOOLS, 1, 5, 1),
	COMPASS(Kind.TOOLS, 1, 6, 1),

	BREAD(Kind.FOOD, 4, 3, 4),
	COOKED_BEEF(Kind.FOOD, 3, 4, 3),
	APPLE(Kind.FOOD, 4, 2, 4),
	DWARVEN_ALE(Kind.FOOD, "honey_bottle", 3, 3, 2, "Dwarven Ale", "DWARF"),
	LONGLAND_BEER(Kind.FOOD, "honey_bottle", 3, 3, 2, "Longland Beer", "HUMAN"),
	STRAWBERRY_WINE(Kind.FOOD, "honey_bottle", 3, 3, 2, "Strawberry Wine", "ELF"),
	SWAMP_WHISKEY(Kind.FOOD, "honey_bottle", 3, 3, 2, "Swamp Whiskey", "GOBLIN"),
	WHEAT_SEEDS(Kind.FOOD, 8, 2, 2),

	TORCH(Kind.SUPPLIES, 8, 2, 4),
	OAK_LOG(Kind.SUPPLIES, 8, 2, 4),
	COBBLESTONE(Kind.SUPPLIES, 32, 2, 4),
	WHITE_BED(Kind.SUPPLIES, 1, 6, 1),
	OAK_BOAT(Kind.SUPPLIES, 1, 3, 1),
	LEAD(Kind.SUPPLIES, 1, 3, 2),
	EMERALD(Kind.SUPPLIES, 1, 5, 4),

	DOG(Kind.ANIMALS, "wolf_spawn_egg", 1, 15, 1, "Dog", ""),
	CAT(Kind.ANIMALS, "cat_spawn_egg", 1, 8, 1, "Cat", "");

	public enum Kind {
		ARMS("Arms and armor"), TOOLS("Tools"), FOOD("Food and drink"), SUPPLIES("Supplies"), ANIMALS("Animals");

		private final String title;

		Kind(String title) {
			this.title = title;
		}

		public String title() {
			return title;
		}
	}

	private final Kind kind;
	private final String item;
	private final int count;
	private final int price;
	private final int most;
	private final String title;
	private final String people;

	Good(Kind kind, int count, int price, int most) {
		this(kind, null, count, price, most, "", "");
	}

	Good(Kind kind, String item, int count, int price, int most, String title, String people) {
		this.kind = kind;
		this.item = item == null ? name().toLowerCase(Locale.ROOT) : item;
		this.count = count;
		this.price = price;
		this.most = most;
		this.title = title;
		this.people = people;
	}

	public Kind kind() {
		return kind;
	}

	/** Minecraft item id without its namespace. For an animal, the item that pictures it. */
	public String item() {
		return item;
	}

	/** Items in one helping. */
	public int count() {
		return count;
	}

	/** Points for one helping. */
	public int price() {
		return price;
	}

	/** The most helpings one character can bring. */
	public int most() {
		return most;
	}

	/** A name of its own, or an empty string to use Minecraft's. */
	public String title() {
		return title;
	}

	/** @param race creature id in upper case, or an empty string for an outsider */
	public boolean isSoldTo(String race) {
		return people.isEmpty() || people.equals(race);
	}

	public static List<Good> soldTo(String race) {
		return Arrays.stream(values()).filter(good -> good.isSoldTo(race)).toList();
	}
}
