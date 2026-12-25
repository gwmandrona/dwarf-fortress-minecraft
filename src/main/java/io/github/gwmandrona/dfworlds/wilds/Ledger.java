package io.github.gwmandrona.dfworlds.wilds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Everything that {@link Landscape} has changed in one chunk, so that it can be undone. */
final class Ledger {
	/** @param before what the land had there, and gets back */
	record Entry(BlockState before, BlockState now) {
		/** True unless somebody has changed it since. */
		boolean isAsLeft(BlockState there) {
			return isSame(now, there) || now.getBlock() instanceof LeavesBlock && there.isAir();
		}
	}

	private record Saved(int look, boolean painted, List<BlockState> palette, IntStream entries) {
	}

	private static final int LOWEST = -2048;
	static final Codec<Ledger> CODEC = RecordCodecBuilder.<Saved>create(i -> i.group(
		Codec.INT.fieldOf("look").forGetter(Saved::look),
		Codec.BOOL.optionalFieldOf("painted", false).forGetter(Saved::painted),
		BlockState.CODEC.listOf().fieldOf("palette").forGetter(Saved::palette),
		Codec.INT_STREAM.fieldOf("entries").forGetter(Saved::entries)
	).apply(i, Saved::new)).xmap(Ledger::new, Ledger::save);

	/** What {@link Look#around} said when the chunk was last finished. */
	int look;
	/** Whether any biome is, or was, another than in new land. */
	boolean painted;
	final Int2ObjectMap<Entry> entries = new Int2ObjectOpenHashMap<>();

	Ledger() {
	}

	private Ledger(Saved saved) {
		look = saved.look;
		painted = saved.painted;
		int[] all = saved.entries.toArray();
		for (int i = 0; i + 2 < all.length; i += 3) {
			entries.put(all[i], new Entry(saved.palette.get(all[i + 1]), saved.palette.get(all[i + 2])));
		}
	}

	private Saved save() {
		Map<BlockState, Integer> indexes = new HashMap<>();
		List<BlockState> palette = new ArrayList<>();
		IntStream.Builder all = IntStream.builder();
		entries.int2ObjectEntrySet().forEach(e -> {
			all.add(e.getIntKey());
			for (BlockState state : new BlockState[] {e.getValue().before(), e.getValue().now()}) {
				all.add(indexes.computeIfAbsent(state, s -> {
					palette.add(s);
					return palette.size() - 1;
				}));
			}
		});
		return new Saved(look, painted, palette, all.build());
	}

	/** Leaves keep count of how far their tree is, and grass knows about snow. That makes them no other blocks. */
	static boolean isSame(BlockState one, BlockState other) {
		return one == other || one.getBlock() == other.getBlock() && (one.getBlock() instanceof LeavesBlock || one.hasProperty(BlockStateProperties.SNOWY));
	}

	static int key(int x, int y, int z) {
		return y - LOWEST << 8 | (z & 15) << 4 | x & 15;
	}

	static BlockPos pos(ChunkPos chunk, int key) {
		return new BlockPos(chunk.getMinBlockX() + (key & 15), (key >> 8) + LOWEST, chunk.getMinBlockZ() + (key >> 4 & 15));
	}
}
