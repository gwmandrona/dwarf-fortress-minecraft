package io.github.gwmandrona.dfworlds.embark;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Something a new character can bring along. Nothing here is made of iron but the shield, so finding and working metal is
 * still up to the player.
 */
public enum Good {
	STONE_SWORD(Kind.ARMS, 1, 4, 1, "A quick weapon that hits several enemies at once."),
	STONE_AXE(Kind.ARMS, 1, 5, 1, "Hits hard but slowly. Also fells trees."),
	STONE_SPEAR(Kind.ARMS, 1, 4, 1, "Strikes from farther away than a sword."),
	BOW(Kind.ARMS, 1, 7, 1, "Strikes from afar. Useless without arrows."),
	ARROW(Kind.ARMS, 8, 2, 4, "For the bow. You can pick up those that miss."),
	SHIELD(Kind.ARMS, 1, 8, 1, "Stops blows from the front while you raise it."),
	LEATHER_HELMET(Kind.ARMS, 1, 3, 1, "A little protection. Leather is light armor."),
	LEATHER_CHESTPLATE(Kind.ARMS, 1, 6, 1, "The best protection you can start with."),
	LEATHER_LEGGINGS(Kind.ARMS, 1, 5, 1, "Some protection for a middling price."),
	LEATHER_BOOTS(Kind.ARMS, 1, 3, 1, "A little protection. Also for deep snow."),

	STONE_PICKAXE(Kind.TOOLS, 1, 4, 1, "Digs stone, coal and iron. You start mining at once."),
	STONE_SHOVEL(Kind.TOOLS, 1, 2, 1, "Digs dirt, sand and gravel quickly."),
	STONE_HOE(Kind.TOOLS, 1, 2, 1, "Turns soil into a field for seeds."),
	FISHING_ROD(Kind.TOOLS, 1, 4, 1, "Catches food anywhere there is water."),
	FLINT_AND_STEEL(Kind.TOOLS, 1, 5, 1, "Lights a fire. Careful in wooden towns."),
	COMPASS(Kind.TOOLS, 1, 6, 1, "Points to where this world begins."),

	BREAD(Kind.FOOD, 4, 3, 4, "Plain food that keeps you going."),
	COOKED_BEEF(Kind.FOOD, 3, 4, 3, "The most filling food here."),
	APPLE(Kind.FOOD, 4, 2, 4, "A cheap snack. Not very filling."),
	DWARVEN_ALE(Kind.FOOD, "honey_bottle", 3, 3, 2, "Dwarven Ale", "DWARF", "The drink of home. Feeds you and cures poison."),
	LONGLAND_BEER(Kind.FOOD, "honey_bottle", 3, 3, 2, "Longland Beer", "HUMAN", "The drink of home. Feeds you and cures poison."),
	STRAWBERRY_WINE(Kind.FOOD, "honey_bottle", 3, 3, 2, "Strawberry Wine", "ELF", "The drink of home. Feeds you and cures poison."),
	SWAMP_WHISKEY(Kind.FOOD, "honey_bottle", 3, 3, 2, "Swamp Whiskey", "GOBLIN", "The drink of home. Feeds you and cures poison."),
	WHEAT_SEEDS(Kind.FOOD, 8, 2, 2, "Sow them near water and make bread later."),

	TORCH(Kind.SUPPLIES, 8, 2, 4, "Light for caves. Keeps monsters from appearing."),
	OAK_LOG(Kind.SUPPLIES, 8, 2, 4, "Wood for tools, a table or a first shelter."),
	COBBLESTONE(Kind.SUPPLIES, 32, 2, 4, "Stone for walls, a furnace or more tools."),
	WHITE_BED(Kind.SUPPLIES, 1, 6, 1, "Sleep through the night, and return here if you die."),
	OAK_BOAT(Kind.SUPPLIES, 1, 3, 1, "Crosses rivers and lakes quickly."),
	LEAD(Kind.SUPPLIES, 1, 3, 2, "Leads an animal along behind you."),
	COINS(Kind.SUPPLIES, "dfworlds:silver_coin", 3, 5, 4, "", "", "Money. It buys anything townspeople sell."),

	DOG(Kind.ANIMALS, "wolf_spawn_egg", 1, 15, 1, "Dog", "", "Follows you and fights at your side."),
	CAT(Kind.ANIMALS, "cat_spawn_egg", 1, 8, 1, "Cat", "", "Follows you and scares creepers away.");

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
	private final String about;

	/** @param about at most two lines on the embark screen, which holds about 24 letters in each */
	Good(Kind kind, int count, int price, int most, String about) {
		this(kind, null, count, price, most, "", "", about);
	}

	Good(Kind kind, String item, int count, int price, int most, String title, String people, String about) {
		this.kind = kind;
		this.item = item == null ? name().toLowerCase(Locale.ROOT) : item;
		this.count = count;
		this.price = price;
		this.most = most;
		this.title = title;
		this.people = people;
		this.about = about;
	}

	public Kind kind() {
		return kind;
	}

	/** Item id, without a namespace for Minecraft's own. For an animal, the item that pictures it. */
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

	/** What it is good for. */
	public String about() {
		return about;
	}

	/** @param race creature id in upper case, or an empty string for an outsider */
	public boolean isSoldTo(String race) {
		return people.isEmpty() || people.equals(race);
	}

	public static List<Good> soldTo(String race) {
		return Arrays.stream(values()).filter(good -> good.isSoldTo(race)).toList();
	}
}
