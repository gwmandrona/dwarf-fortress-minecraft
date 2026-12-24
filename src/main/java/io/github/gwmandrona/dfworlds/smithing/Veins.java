package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Puts the mod's ores into land that was made before the mod had any. Each chunk gets them once, a while after it is
 * loaded, and only where the rock is still as it was made: never in place of anything a player put there.
 */
public final class Veins {
	/** Raise this if there are new ores again. */
	private static final int NOW = 1;
	private static final AttachmentType<Integer> DONE = AttachmentRegistry.createPersistent(Metals.id("ores"), Codec.INT);

	private record Search(ChunkPos chunk, CompletableFuture<List<DfTerrain.NewOre>> ores) {
	}

	/** One chunk at a time is worked out on another thread, so that loading a lot of old land slows nothing down. */
	private static final class Work {
		private final Deque<ChunkPos> waiting = new ArrayDeque<>();
		private Search now;
	}

	private static final Map<ServerLevel, Work> WORK = new HashMap<>();

	private Veins() {
	}

	static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, isNew) -> {
			if (!(level.getChunkSource().getGenerator() instanceof DfChunkGenerator)) {
				return;
			}
			if (isNew) {
				chunk.setAttached(DONE, NOW);
			} else if (!isDone(chunk)) {
				WORK.computeIfAbsent(level, l -> new Work()).waiting.add(chunk.getPos());
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Work work = WORK.get(level);
			if (work != null) {
				tick(level, work);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WORK.clear());
	}

	static boolean isDone(LevelChunk chunk) {
		return chunk.getAttachedOrElse(DONE, 0) >= NOW;
	}

	private static void tick(ServerLevel level, Work work) {
		if (work.now != null) {
			if (!work.now.ores.isDone()) {
				return;
			}
			Search found = work.now;
			work.now = null;
			LevelChunk chunk = level.getChunkSource().getChunkNow(found.chunk.x(), found.chunk.z());
			// It comes back when the chunk does.
			if (chunk != null && !isDone(chunk)) {
				place(level, chunk, found.ores.join());
			}
		}
		while (!work.waiting.isEmpty() && work.now == null) {
			ChunkPos next = work.waiting.poll();
			LevelChunk chunk = level.getChunkSource().getChunkNow(next.x(), next.z());
			if (chunk != null && !isDone(chunk)) {
				work.now = new Search(next, search(level, next));
			}
		}
	}

	private static CompletableFuture<List<DfTerrain.NewOre>> search(ServerLevel level, ChunkPos chunk) {
		DfTerrain terrain = ((DfChunkGenerator) level.getChunkSource().getGenerator()).export().terrain();
		return CompletableFuture.supplyAsync(() -> terrain.newOres(chunk.x(), chunk.z()), Util.backgroundExecutor());
	}

	static void place(ServerLevel level, LevelChunk chunk, List<DfTerrain.NewOre> ores) {
		DfChunkGenerator generator = (DfChunkGenerator) level.getChunkSource().getGenerator();
		for (DfTerrain.NewOre ore : ores) {
			BlockPos pos = new BlockPos(ore.x(), ore.y(), ore.z());
			BlockState now = DfChunkGenerator.stateOf(ore.now());
			if (chunk.getBlockState(pos) == DfChunkGenerator.stateOf(ore.before()) && !EverydaySkills.isWorked(level, pos) && !generator.keepsOut(pos, now)) {
				level.setBlock(pos, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		chunk.setAttached(DONE, NOW);
	}
}
