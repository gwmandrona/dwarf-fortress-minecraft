package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.ArrayDeque;
import java.util.ArrayList;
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
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Puts the mod's ores, and the trees and plants of its caverns, into land that was made before the mod had any. Each chunk
 * gets them once, a while after it is loaded, and only where the land is still as it was made: never in place of anything
 * a player put there. Nothing grows in a chunk that someone has dug or built in, or in the light of a torch.
 */
public final class Veins {
	private static final int ORES = 1;
	private static final int GROWTH = 2;
	/** Zinc, nickel, bismuth, silver, lead and platinum. */
	private static final int LATE_ORES = 3;
	/** Raise this if there is something new again, and look for it in {@link #search}. */
	private static final int NOW = LATE_ORES;
	/** The caverns have some light of their own. A torch gives more near it. */
	private static final int TORCHLIGHT = 9;
	private static final AttachmentType<Integer> DONE = AttachmentRegistry.createPersistent(Metals.id("ores"), Codec.INT);

	private record Search(ChunkPos chunk, CompletableFuture<List<DfTerrain.Change>> changes) {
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

	/** False while land from before may still get ores, trees and plants. */
	public static boolean isDone(LevelChunk chunk) {
		return chunk.getAttachedOrElse(DONE, 0) >= NOW;
	}

	private static void tick(ServerLevel level, Work work) {
		if (work.now != null) {
			if (!work.now.changes.isDone()) {
				return;
			}
			Search found = work.now;
			work.now = null;
			LevelChunk chunk = level.getChunkSource().getChunkNow(found.chunk.x(), found.chunk.z());
			// It comes back when the chunk does.
			if (chunk != null && !isDone(chunk)) {
				place(level, chunk, found.changes.join());
			}
		}
		while (!work.waiting.isEmpty() && work.now == null) {
			ChunkPos next = work.waiting.poll();
			LevelChunk chunk = level.getChunkSource().getChunkNow(next.x(), next.z());
			if (chunk != null && !isDone(chunk)) {
				work.now = new Search(next, search(level, next, chunk.getAttachedOrElse(DONE, 0)));
			}
		}
	}

	/** @param had what the chunk has got before */
	private static CompletableFuture<List<DfTerrain.Change>> search(ServerLevel level, ChunkPos chunk, int had) {
		DfTerrain terrain = ((DfChunkGenerator) level.getChunkSource().getGenerator()).export().terrain();
		return CompletableFuture.supplyAsync(() -> {
			List<DfTerrain.Change> changes = new ArrayList<>();
			if (had < ORES) {
				changes.addAll(terrain.newOres(chunk.x(), chunk.z()));
			}
			if (had < GROWTH) {
				changes.addAll(terrain.newGrowth(chunk.x(), chunk.z()));
			}
			if (had < LATE_ORES) {
				changes.addAll(terrain.lateOres(chunk.x(), chunk.z()));
			}
			return changes;
		}, Util.backgroundExecutor());
	}

	static void place(ServerLevel level, LevelChunk chunk, List<DfTerrain.Change> changes) {
		DfChunkGenerator generator = (DfChunkGenerator) level.getChunkSource().getGenerator();
		boolean settled = EverydaySkills.isAnyWorked(chunk);
		for (DfTerrain.Change change : changes) {
			BlockPos pos = new BlockPos(change.x(), change.y(), change.z());
			BlockState now = DfChunkGenerator.stateOf(change.now());
			boolean growth = change.before() == io.github.gwmandrona.dfworlds.terrain.Block.AIR;
			if (growth && (settled || level.getBrightness(LightLayer.BLOCK, pos) >= TORCHLIGHT || !now.canSurvive(level, pos))) {
				continue;
			}
			if (chunk.getBlockState(pos) == DfChunkGenerator.stateOf(change.before()) && !EverydaySkills.isWorked(level, pos) && !generator.keepsOut(pos, now)) {
				level.setBlock(pos, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
		chunk.setAttached(DONE, NOW);
	}
}
