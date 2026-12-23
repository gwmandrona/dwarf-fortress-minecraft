package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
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
	 * True if trees, boulders and other growth may not put {@code state} here. It is asked for each block they place, on
	 * world generation threads, so it has to be quick.
	 */
	default boolean reserves(BlockPos pos, BlockState state, DfWorld world, SurfaceHeight ground) {
		return false;
	}

	/** True if no tree, boulder or other large growth may start here. A tree is left out whole, not cut off. */
	default boolean staysClear(BlockPos pos, DfWorld world, SurfaceHeight ground) {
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

		static boolean reserve(BlockPos pos, BlockState state, DfWorld world, SurfaceHeight ground) {
			for (ChunkDecorator decorator : ALL) {
				if (decorator.reserves(pos, state, world, ground)) return true;
			}
			return false;
		}

		static boolean stayClear(BlockPos pos, DfWorld world, SurfaceHeight ground) {
			for (ChunkDecorator decorator : ALL) {
				if (decorator.staysClear(pos, world, ground)) return true;
			}
			return false;
		}
	}
}
