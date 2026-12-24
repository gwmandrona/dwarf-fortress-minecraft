package io.github.gwmandrona.dfworlds.cavern;

import java.util.List;
import java.util.stream.Stream;

/**
 * The animal peoples of the caverns. Dwarf Fortress lets them live in any layer, but here each keeps to those that suit it.
 *
 * @see Tribe
 */
public enum CavernPeople {
	RODENT("Rodent Man", "Rodent Men", 0.85, 18, false, 0, 0, "It twitches its whiskers", "oak_planks", "hay_block", "bread"),
	BAT("Bat Man", "Bat Men", 0.9, 18, false, 0, 1, "It chirps, and its ears turn towards you", "spruce_planks", "gray_wool", "glow_berries"),
	CAVE_SWALLOW("Cave Swallow Man", "Cave Swallow Men", 0.9, 18, false, 0, 1, "It trills, and cocks its head", "mud_bricks", "birch_planks", "wheat_seeds"),
	AMPHIBIAN("Amphibian Man", "Amphibian Men", 1, 22, false, 0, 1, "It croaks, deep in its throat", "packed_mud", "moss_block", "cod"),
	ANT("Antman", "Antmen", 0.9, 24, false, 1, 1, "It taps you with its feelers", "coarse_dirt", "packed_mud", "sugar"),
	CAVE_FISH("Cave Fish Man", "Cave Fish Men", 1, 20, false, 1, 2, "It gapes, and turns its blind face to you", "prismarine_bricks", "dark_prismarine", "cod"),
	OLM("Olm Man", "Olm Men", 1, 22, false, 1, 2, "It wheezes, and sways from side to side", "calcite", "bone_block", "salmon"),
	REPTILE("Reptile Man", "Reptile Men", 1.1, 28, false, 2, 2, "It hisses, and shows its teeth", "deepslate_bricks", "bone_block", "beef"),
	/** Their bites and darts are poisonous. */
	SERPENT("Serpent Man", "Serpent Men", 1.1, 26, true, 2, 2, "It tastes the air with its tongue", "nether_bricks", "crimson_planks", "chicken");

	private final String singular;
	private final String plural;
	private final double height;
	private final int health;
	private final boolean poisonous;
	private final int highest;
	private final int deepest;
	private final String gesture;
	private final String wall;
	private final String roof;
	private final String treat;

	CavernPeople(String singular, String plural, double height, int health, boolean poisonous, int highest, int deepest, String gesture, String wall, String roof,
			String treat) {
		this.singular = singular;
		this.plural = plural;
		this.height = height;
		this.health = health;
		this.poisonous = poisonous;
		this.highest = highest;
		this.deepest = deepest;
		this.gesture = gesture;
		this.wall = wall;
		this.roof = roof;
		this.treat = treat;
	}

	public String singular() { return singular; }
	public String plural() { return plural; }
	public double height() { return height; }
	public int health() { return health; }
	public boolean isPoisonous() { return poisonous; }
	/** What it does while a player does not understand it yet. A sentence without its full stop. */
	public String gesture() { return gesture; }
	/** Minecraft's name for what their huts are made of. */
	public String wall() { return wall; }
	public String roof() { return roof; }
	/** Minecraft's name for the food they like best. */
	public String treat() { return treat; }
	public boolean livesIn(int layer) { return layer >= highest && layer <= deepest; }

	public static List<CavernPeople> in(int layer) {
		return Stream.of(values()).filter(people -> people.livesIn(layer)).toList();
	}
}
