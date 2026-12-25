package io.github.gwmandrona.dfworlds.season;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** The snow and ice that winter brought to one chunk, so that spring can take away just that. */
final class Snow {
	private static final int LOWEST = -2048;
	static final Codec<Snow> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("depth").forGetter(s -> s.depth),
		Codec.INT_STREAM.fieldOf("blocks").forGetter(s -> s.blocks.intStream())
	).apply(i, Snow::new));

	/** What {@link Snowfall} last made of this chunk: 0 is bare, 1 a usual winter and 2 a hard one. */
	int depth;
	/** Where the snow and ice is. */
	final IntOpenHashSet blocks = new IntOpenHashSet();

	Snow() {
	}

	private Snow(int depth, IntStream blocks) {
		this.depth = depth;
		blocks.forEach(this.blocks::add);
	}

	static int key(BlockPos pos) {
		return pos.getY() - LOWEST << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15;
	}

	static BlockPos pos(ChunkPos chunk, int key) {
		return new BlockPos(chunk.getMinBlockX() + (key & 15), (key >> 8) + LOWEST, chunk.getMinBlockZ() + (key >> 4 & 15));
	}
}
