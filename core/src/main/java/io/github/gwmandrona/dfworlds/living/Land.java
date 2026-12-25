package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.WorldTile;

/** Tells where a new village can stand, by block position. */
@FunctionalInterface
public interface Land {
	/** Nobody founds anything. */
	Land NONE = (x, z) -> false;

	boolean isGood(int x, int z);

	/** As far as the world map tells. Whoever knows the real ground should ask that too. */
	static Land of(DfWorld world) {
		WorldScale scale = WorldScale.of(world);
		return (x, z) -> {
			Coord at = scale.tileAt(x, z);
			if (at.x() < 0 || at.y() < 0 || at.x() >= world.width() || at.y() >= world.height()) return false;
			WorldTile tile = world.tile(at.x(), at.y());
			return !tile.biome().isOcean() && !tile.lake() && !tile.biome().isLake() && tile.biome() != Biome.MOUNTAIN && tile.biome() != Biome.GLACIER;
		};
	}
}
