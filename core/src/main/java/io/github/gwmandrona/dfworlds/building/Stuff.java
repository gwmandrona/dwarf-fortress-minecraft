package io.github.gwmandrona.dfworlds.building;

/**
 * What a block of a building is for. The first group looks different for each people and region, so a building is drawn
 * once and can be made of anything. The rest are things that look the same everywhere.
 */
public enum Stuff {
	AIR(false),
	/** Rough stone, for foundations and the foot of walls. */
	BASE(true),
	/** Dressed stone. */
	STONE(true),
	/** Carved stone, for whatever should catch the eye. Its {@link Shape#FULL} form is an engraving. */
	CARVED(true),
	/** Another stone, for bands, frames and pillars. */
	TRIM(true),
	/** What fills the walls between beams. */
	PLASTER(true),
	/** A trunk. Its side says where it points. */
	BEAM(true),
	/** The same without bark. */
	TIMBER(true),
	/** Planks for walls and furniture, and everything that is sawn from them. */
	PLANKS(true),
	/** What people walk on indoors. */
	FLOOR(true),
	ROOF(true),
	/** The edge and the ridge of a roof. */
	RIDGE(true),
	GLASS(false),
	/** Wool or carpet in the color of the house. */
	CLOTH(true),
	/** The same in the color of the people. */
	COLORS(true),
	LEAVES(false),
	/** Leaves with something bright among them. */
	BLOSSOM(false),
	/** What the streets are made of. */
	PAVING(true),
	/** Earth with grass on it, or whatever covers the ground there. */
	TURF(true),
	EARTH(true),
	RUBBLE(true),
	SCORCHED(true),
	OVERGROWN(true),
	/** Gives light and looks like a part of the wall. */
	GLOW(true),

	BED(false), TABLE(true), FURNACE(true),
	/** A fire behind a grate, which makes no smoke in the room. */
	HEARTH(true), SMOKER(true), FORGE(true), ANVIL(false), GRINDSTONE(false), SMITHING(true), SAW(false),
	LOOM(true), MAPS(true), FLETCHING(true), COMPOST(false), CAULDRON(false), BARREL(true), STILL(false), SHELF(true),
	/** Holds books that can be taken out. */
	BOOKCASE(true),
	LECTERN(false), ALTAR(true), GRAVE(true), POT(false), PLANT(false), HAY(true), CAKE(false), BELL(false),
	LANTERN(false), SOUL_LANTERN(false), CHAIN(false), CANDLE(false), TORCH(false), CAMPFIRE(false), SOUL_FIRE(false), LADDER(false), BARS(false), COBWEB(false), VINE(false),
	BANNER(false), SKULL(false), BONE(true), GOLD(true), IRON(true), IRON_DOOR(false), WATER(false), LAVA(false),
	FARMLAND(true), CROP(false), FLOWER(false), GRASS(false), PUMPKIN(true), SCARECROW(true), MUD(true), MUSHROOM(true), STEM(true),
	/** The metal of a colossus, green with age. */
	BRONZE(true),
	/** A sheet of paper on a board, which can be written on. */
	NOTICE(false),
	/** The wheel of a ship. Whoever steers looks to its side. */
	HELM(false),
	/** Shoots to its side. */
	BALLISTA(false);

	/** True if a full block of it is a wall that things can lean on. */
	public final boolean solid;

	Stuff(boolean solid) { this.solid = solid; }
}
