package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Adds something to each new chunk once its ground and water are in place, before trees and plants. It runs on world
 * generation threads, several chunks at a time, and may only write blocks inside the chunk it is given.
 */
@FunctionalInterface
public interface ChunkDecorator {
	/** {@code ground} answers for any column of the world, whether or not its chunk exists yet. */
	void decorate(ChunkAccess chunk, DfWorld world, SurfaceHeight ground);

	/**
	 * True for blocks that trees, boulders and other growth have to leave alone. It is asked for each block they place, on
	 * world generation threads, so it has to be quick.
	 */
	default boolean reserves(BlockPos pos, DfWorld world, SurfaceHeight ground) {
		return false;
	}

	/** Call while the mod starts. Decorators run in the order they were registered. */
	static void register(ChunkDecorator decorator) {
		Registered.ALL.add(decorator);
	}

	/** Holds the list, because everything declared in an interface is public. */
	final class Registered {
		private static final List<ChunkDecorator> ALL = new CopyOnWriteArrayList<>();

		private Registered() {
		}

		static void decorate(ChunkAccess chunk, DfWorld world, SurfaceHeight ground) {
			for (ChunkDecorator decorator : ALL) {
				decorator.decorate(chunk, world, ground);
			}
		}

		static boolean reserve(BlockPos pos, DfWorld world, SurfaceHeight ground) {
			for (ChunkDecorator decorator : ALL) {
				if (decorator.reserves(pos, world, ground)) return true;
			}
			return false;
		}
	}
}
