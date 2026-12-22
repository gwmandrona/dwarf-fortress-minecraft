package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * The rock under the world, from the mod's own DFHack script. Tiles share profiles, because Dwarf Fortress gives a whole
 * area the same layers.
 *
 * @param profiles     each one lists its layers from the surface down
 * @param profileOfTile the number of each tile's profile, row by row. It can be outside the list if the game had none.
 */
public record RockLayers(List<List<Layer>> profiles, List<Integer> profileOfTile) {
	public RockLayers {
		profiles = profiles.stream().map(List::copyOf).toList();
		profileOfTile = List.copyOf(profileOfTile);
	}

	/**
	 * @param type   the game's name for the kind of layer, such as SEDIMENTARY or SOIL_SAND
	 * @param stone  the id of its stone or soil, such as LIMESTONE
	 * @param top    height of its highest level, counted down from 0 at the surface
	 * @param bottom height of its lowest level
	 */
	public record Layer(String type, String stone, int top, int bottom, List<Vein> veins) {
		public Layer {
			veins = List.copyOf(veins);
		}

		public boolean isSoil() {
			return type.startsWith("SOIL");
		}

		public int thickness() {
			return Math.max(1, top - bottom + 1);
		}
	}

	/**
	 * @param stone     the id of the ore, gem or other stone
	 * @param shape     VEIN, CLUSTER, CLUSTER_SMALL or CLUSTER_ONE
	 * @param nestedIn  the number of the vein in the same layer that this one lies inside, or -1
	 * @param frequency how common it is among those of the same shape
	 */
	public record Vein(String stone, String shape, int nestedIn, int frequency) {
	}
}
