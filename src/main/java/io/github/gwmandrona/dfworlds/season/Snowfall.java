package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import it.unimi.dsi.fastutil.longs.Long2BooleanLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Lays snow over one level in winter and takes it away again in spring. Snow only goes where there is air, and only what
 * came with winter goes with it, so nothing that somebody built is ever lost. Land near a player changes bit by bit.
 */
final class Snowfall {
	static final AttachmentType<Snow> SNOW = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "winter_snow"), Snow.CODEC);
	/** A player who is this close watches the snow come and go, over this many ticks. */
	private static final double IN_SIGHT = 160;
	private static final int SLOWLY = 3600;
	/** Ticks between two changes of one chunk. Each makes the game draw a part of the land again. */
	private static final int PAUSE = 60;
	/** Chunks that change at once in one tick, where nobody looks yet. */
	private static final int AT_ONCE = 3;
	/** While snow falls, a spot this far from each player gets new snow in every tick. */
	private static final int AROUND = 48;
	/** Light that keeps snow away, as in Minecraft. */
	private static final int TOO_BRIGHT = 10;
	/** Ice grows this far from the shore, and stays this far from what somebody built. */
	private static final int SHORE = 2, BUILT = 4;
	private static final int DEEPEST = 3;
	/** Neither neighbors nor drops: the snow has to come and go without a sound. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/** A chunk that changes before the eyes of a player. */
	private static final class Slow {
		final LevelChunk chunk;
		final int depth;
		/** Columns if snow falls, and else keys of blocks. */
		final List<Integer> left;
		final int all;
		int ticks;

		Slow(LevelChunk chunk, int depth, List<Integer> left) {
			this.chunk = chunk;
			this.depth = depth;
			this.left = left;
			all = left.size();
			Collections.shuffle(left);
		}
	}

	private final ServerLevel level;
	/** How deep the snow should be in the chunk around a position. */
	private final ToIntFunction<ChunkPos> wanted;
	private final LongOpenHashSet loaded = new LongOpenHashSet();
	/** Chunks to look at, and whether they were just loaded. */
	private final Long2BooleanLinkedOpenHashMap waiting = new Long2BooleanLinkedOpenHashMap();
	private final List<Slow> slow = new ArrayList<>();

	Snowfall(ServerLevel level, ToIntFunction<ChunkPos> wanted) {
		this.level = level;
		this.wanted = wanted;
	}

	void loaded(LevelChunk chunk) {
		loaded.add(chunk.getPos().pack());
		waiting.put(chunk.getPos().pack(), true);
	}

	void unloaded(LevelChunk chunk) {
		loaded.remove(chunk.getPos().pack());
		waiting.remove(chunk.getPos().pack());
		slow.removeIf(s -> s.chunk == chunk);
	}

	/** Has every chunk looked at again, because it is another time of the year. */
	void turn() {
		slow.clear();
		loaded.forEach(pos -> waiting.putIfAbsent(pos, false));
	}

	/** True once this chunk looks as it should. */
	boolean isDone(LevelChunk chunk) {
		return !waiting.containsKey(chunk.getPos().pack()) && slow.stream().noneMatch(s -> s.chunk == chunk);
	}

	void tick() {
		for (Iterator<Slow> i = slow.iterator(); i.hasNext();) {
			Slow now = i.next();
			now.ticks++;
			if (Math.floorMod(now.ticks + now.chunk.getPos().x() * 7 + now.chunk.getPos().z() * 23, PAUSE) != 0 && now.ticks < SLOWLY) continue;
			while (!now.left.isEmpty() && now.all - now.left.size() < (long) now.all * now.ticks / SLOWLY) step(now.chunk, now.depth, now.left.removeLast());
			if (!now.left.isEmpty()) continue;
			finish(now.chunk, now.depth);
			i.remove();
		}
		int changed = 0, looked = 0;
		for (var i = waiting.long2BooleanEntrySet().iterator(); i.hasNext() && changed < AT_ONCE && looked < 64; looked++) {
			var next = i.next();
			ChunkPos pos = ChunkPos.unpack(next.getLongKey());
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
			if (chunk == null) {
				// On its way out, but it may come back without being loaded again.
				next.setValue(true);
				continue;
			}
			Snow snow = chunk.getAttached(SNOW);
			int depth = wanted.applyAsInt(pos);
			if (depth == (snow == null ? 0 : snow.depth)) {
				i.remove();
				continue;
			}
			if (!isSurrounded(pos)) continue;
			boolean arrived = next.getBooleanValue();
			i.remove();
			changed++;
			change(chunk, snow, depth, !arrived && isInSight(pos));
		}
		// Those that wait for their neighbors go to the back of the line.
		if (looked == 64 && changed == 0) for (int n = Math.min(64, waiting.size()); n > 0; n--) waiting.getAndMoveToLast(waiting.firstLongKey());
	}

	private void change(LevelChunk chunk, Snow snow, int depth, boolean slowly) {
		if (snow == null) chunk.setAttached(SNOW, snow = new Snow());
		// Deep snow in place of a thin layer, or the other way round, is laid over it.
		List<Integer> steps = new ArrayList<>();
		if (depth == 0) snow.blocks.forEach(steps::add);
		else for (int column = 0; column < 256; column++) steps.add(column);
		if (slowly && !steps.isEmpty()) {
			slow.add(new Slow(chunk, depth, steps));
			return;
		}
		steps.forEach(step -> step(chunk, depth, step));
		finish(chunk, depth);
	}

	private void step(LevelChunk chunk, int depth, int step) {
		if (depth == 0) melt(chunk, step);
		else cover(chunk, depth, chunk.getPos().getMinBlockX() + (step & 15), chunk.getPos().getMinBlockZ() + (step >> 4));
	}

	private void finish(LevelChunk chunk, int depth) {
		if (depth == 0) chunk.removeAttached(SNOW);
		else chunk.getAttachedOrCreate(SNOW, Snow::new).depth = depth;
		chunk.markUnsaved();
	}

	private void melt(LevelChunk chunk, int key) {
		Snow snow = chunk.getAttached(SNOW);
		if (snow == null || !snow.blocks.remove(key)) return;
		BlockPos pos = Snow.pos(chunk.getPos(), key);
		BlockState state = chunk.getBlockState(pos);
		if (state.is(Blocks.ICE)) {
			level.setBlock(pos, Blocks.WATER.defaultBlockState(), QUIETLY);
		} else if (state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS) <= DEEPEST) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			whiten(pos.below(), false);
		}
		chunk.markUnsaved();
	}

	/** Snow falls on one column, or its water freezes. */
	private void cover(LevelChunk chunk, int depth, int x, int z) {
		BlockPos top = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1, z);
		if (!Seasons.hasWinter(level.getBiome(top)) || Seasons.isColdAllYear(level, top) || level.getBrightness(LightLayer.BLOCK, top) >= TOO_BRIGHT) return;
		Snow snow = chunk.getAttachedOrCreate(SNOW, Snow::new);
		BlockState there = chunk.getBlockState(top);
		// Snow that lies there already gets deeper, if winter brought it.
		if (there.is(Blocks.SNOW) ? !snow.blocks.contains(Snow.key(top)) : !there.isAir()) return;
		BlockPos below = top.below();
		BlockState ground = chunk.getBlockState(below);
		if (ground.is(Blocks.WATER) && ground.getFluidState().isSource()) {
			if (isByShore(below) && !isNearBuilding(below)) {
				level.setBlock(below, Blocks.ICE.defaultBlockState(), QUIETLY);
				snow.blocks.add(Snow.key(below));
				chunk.markUnsaved();
			}
			return;
		}
		BlockState layer = Blocks.SNOW.defaultBlockState();
		// Nothing lies on the ice, so that one can see where it is.
		if (ground.is(Blocks.ICE) || !layer.canSurvive(level, top)) return;
		boolean open = depth > 1 && !Landscape.isMadeByPeople(ground) && !ground.is(net.minecraft.tags.BlockTags.LEAVES);
		layer = layer.setValue(SnowLayerBlock.LAYERS, open ? 2 + Math.floorMod(x / 3 * 31 + z / 3 * 17, 2) : 1);
		if (there == layer) return;
		level.setBlock(top, layer, QUIETLY);
		whiten(below, true);
		snow.blocks.add(Snow.key(top));
		chunk.markUnsaved();
	}

	private void whiten(BlockPos pos, boolean white) {
		BlockState ground = level.getBlockState(pos);
		if (ground.hasProperty(BlockStateProperties.SNOWY)) level.setBlock(pos, ground.setValue(BlockStateProperties.SNOWY, white), QUIETLY);
	}

	private boolean isByShore(BlockPos water) {
		if (level.getBiome(water).is(net.minecraft.tags.BiomeTags.IS_OCEAN)) return false;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			for (int out = 1; out <= SHORE; out++) {
				BlockState there = level.getBlockState(water.relative(side, out));
				if (there.getFluidState().isEmpty() && !there.is(Blocks.ICE)) return true;
			}
		}
		return false;
	}

	/** Wells, moats and the water by a field stay open. */
	private boolean isNearBuilding(BlockPos water) {
		for (BlockPos pos : BlockPos.betweenClosed(water.offset(-BUILT, -1, -BUILT), water.offset(BUILT, 2, BUILT))) {
			if (Landscape.isMadeByPeople(level.getBlockState(pos))) return true;
		}
		return false;
	}

	/** Fresh snow while it is snowing, also where somebody cleared it away. */
	void snow() {
		for (ServerPlayer player : level.players()) {
			int x = player.getBlockX() + level.getRandom().nextInt(2 * AROUND + 1) - AROUND, z = player.getBlockZ() + level.getRandom().nextInt(2 * AROUND + 1) - AROUND;
			ChunkPos pos = new ChunkPos(x >> 4, z >> 4);
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
			Snow snow = chunk == null ? null : chunk.getAttached(SNOW);
			if (snow != null && snow.depth > 0 && snow.depth == wanted.applyAsInt(pos) && isSurrounded(pos)) cover(chunk, snow.depth, x, z);
		}
	}

	private boolean isSurrounded(ChunkPos pos) {
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				if (level.getChunkSource().getChunkNow(pos.x() + dx, pos.z() + dz) == null) return false;
			}
		}
		return true;
	}

	private boolean isInSight(ChunkPos pos) {
		return level.players().stream().anyMatch(p -> Math.hypot(p.getX() - pos.getMiddleBlockX(), p.getZ() - pos.getMiddleBlockZ()) < IN_SIGHT);
	}

	/** What will be there again in spring, for whoever writes down how the land is. */
	static BlockState withoutWinter(LevelChunk chunk, BlockPos pos, BlockState there) {
		if (!there.is(Blocks.SNOW) && !there.is(Blocks.ICE)) return there;
		Snow snow = chunk.getAttached(SNOW);
		if (snow == null || !snow.blocks.contains(Snow.key(pos))) return there;
		return there.is(Blocks.ICE) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
	}
}
