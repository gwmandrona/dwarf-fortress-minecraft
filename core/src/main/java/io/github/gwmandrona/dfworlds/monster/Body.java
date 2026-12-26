package io.github.gwmandrona.dfworlds.monster;

import java.util.*;

/**
 * The parts of a legendary monster, each with its boxes. It is measured like Minecraft's own models: 16 to a block, y grows
 * downwards, the ground is at 24, and the monster looks towards negative z. Its right is at negative x.
 *
 * @param parts a part always comes after the one it hangs on
 */
public record Body(Breed breed, int twist, List<Part> parts, Map<String, Integer> names) {
	public static final int GROUND = 24;

	/** What a box is covered with. */
	public enum Grain {
		SCALES, /** Broad plates across a belly. */ SCUTES, SKIN, FUR, /** Plumage that lies on a body. */ DOWN, /** One long feather, seen from above. */ QUILL,
		HORN, BRONZE, IRON, WOOD, LEATHER, HAIR, TOOTH, GUMS, STONE, /** Looks forward and shines in the dark. */ EYE, /** The same to both sides. */ SIDE_EYE
	}

	/** Width, height and depth are whole numbers, because each counts pixels. */
	public record Box(Grain grain, int color, float x, float y, float z, int w, int h, int d) {}

	/**
	 * @param parent index of the part it hangs on, or -1
	 * @param x      where it turns, seen from its parent
	 */
	public record Part(String name, int parent, float x, float y, float z, float xr, float yr, float zr, List<Box> boxes) {}

	/** Always the same for the same monster. */
	public static Body of(Breed breed, int twist) { return new Sculptor(breed, twist).sculpt(); }

	/** The stone that a cyclops throws, around its own middle. */
	public static Body boulder() { return Sculptor.ofBoulder(); }

	/** The index of a part, or -1 if this kind has none like that. */
	public int find(String name) { return names.getOrDefault(name, -1); }
}
