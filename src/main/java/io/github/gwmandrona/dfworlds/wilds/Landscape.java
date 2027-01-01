package io.github.gwmandrona.dfworlds.wilds;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntBinaryOperator;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Makes land look like what has become of it: withered where evil spread, green again where it was driven out, and torn up
 * where a beast hunts. Everything it does to a chunk is written down there, so the land can go back to what it was. It
 * never touches anything near what somebody built, and it leaves alone what a player changed.
 */
public final class Landscape {
	static final AttachmentType<Ledger> LEDGER = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "shifted_land"), Ledger.CODEC);
	/** A player who is this close sees the land change bit by bit, over this many ticks. */
	private static final double IN_SIGHT = 48;
	private static final int SLOWLY = 1200;
	/** How many chunks are worked out at once, on other threads. */
	private static final int AT_ONCE = 4;
	/** Part of the wild animals that is gone when a beast moves in. */
	private static final float EATEN = 0.7F;
	/** Stands for a look that no land should have. */
	private static final int HALFWAY = -1;
	/** Blocks that somebody has to have built for a place to count as a camp. */
	private static final int CAMP = 8;

	private record Search(ChunkPos chunk, Look look, CompletableFuture<Redone> land) {
	}

	/** @param biomes by height, z and x from the bottom of the level, or null if they stay as they are */
	private record Redone(DfTerrain.Redrawn blocks, Holder<Biome>[] biomes) {
	}

	/** A chunk that changes before the eyes of a player. */
	private static final class Slow {
		final LevelChunk chunk;
		final int look;
		final List<Makeover.Step> left;
		final int pace;

		Slow(LevelChunk chunk, int look, List<Makeover.Step> steps) {
			this.chunk = chunk;
			this.look = look;
			left = steps;
			pace = Math.max(1, SLOWLY / Math.max(1, steps.size()));
		}
	}

	private static final class Work {
		Look look = Look.AS_EXPORTED;
		final LongOpenHashSet loaded = new LongOpenHashSet();
		final Set<ChunkPos> waiting = new HashSet<>();
		final List<Search> searches = new ArrayList<>();
		final List<Slow> slow = new ArrayList<>();
	}

	private static final Map<ServerLevel, Work> WORK = new HashMap<>();

	private Landscape() {
	}

	public static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, isNew) -> {
			if (!(level.getChunkSource().getGenerator() instanceof DfChunkGenerator)) return;
			Work work = workOf(level);
			work.loaded.add(chunk.getPos().pack());
			if (isStale(level, work, chunk)) work.waiting.add(chunk.getPos());
		});
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			Work work = WORK.get(level);
			if (work == null) return;
			work.loaded.remove(chunk.getPos().pack());
			work.waiting.remove(chunk.getPos());
			work.slow.removeIf(slow -> slow.chunk == chunk);
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Work work = WORK.get(level);
			if (work != null) tick(level, work);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WORK.clear());
	}

	private static Work workOf(ServerLevel level) {
		return WORK.computeIfAbsent(level, l -> new Work());
	}

	/** From now on, the land should look like this. Loaded land changes soon, and the rest when somebody comes there. */
	public static void show(ServerLevel level, Look look) {
		if (!(level.getChunkSource().getGenerator() instanceof DfChunkGenerator)) return;
		Work work = workOf(level);
		if (work.look.equals(look)) return;
		work.look = look;
		work.slow.clear();
		work.loaded.forEach(packed -> {
			ChunkPos pos = ChunkPos.unpack(packed);
			LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
			if (chunk != null && isStale(level, work, chunk)) work.waiting.add(pos);
		});
	}

	/** The world tile that the land here belongs to. Tiles have crooked edges. */
	public static Coord tileAt(ServerLevel level, int x, int z) {
		if (level.getChunkSource().getGenerator() instanceof DfChunkGenerator generator) {
			Column column = generator.export().terrain().column(x, z);
			return new Coord(column.tileX(), column.tileY());
		}
		return new Coord(Math.floorDiv(x, WorldScale.DEFAULT_BLOCKS_PER_TILE), Math.floorDiv(z, WorldScale.DEFAULT_BLOCKS_PER_TILE));
	}

	/** True if all land is as exported. */
	static boolean isUnchanged(ServerLevel level) {
		Work work = WORK.get(level);
		return work == null || work.look.equals(Look.AS_EXPORTED);
	}

	/** True if a beast hunts here. */
	public static boolean isHunted(ServerLevel level, Coord tile) {
		Work work = WORK.get(level);
		return work != null && work.look.hunted().containsKey(tile);
	}

	/** True where there is a house or a camp, and not only a torch or two. Looks at loaded land only. */
	public static boolean isSettled(ServerLevel level, BlockPos middle, int reach) {
		int built = 0;
		for (int x = middle.getX() - reach; x <= middle.getX() + reach; x++) {
			for (int z = middle.getZ() - reach; z <= middle.getZ() + reach; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				if (chunk == null) continue;
				BlockPos top = new BlockPos(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
				BlockState state = chunk.getBlockState(top);
				if (Makeover.isBuilt(state) && !isWild(level, chunk, top, state) && ++built >= CAMP) return true;
			}
		}
		return false;
	}

	/** True for what looks made by people, but is a trace of a beast, or loose stone that lies around on mountains and moors. */
	private static boolean isWild(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState state) {
		Ledger ledger = chunk.getAttached(LEDGER);
		Ledger.Entry entry = ledger == null ? null : ledger.entries.get(Ledger.key(pos.getX(), pos.getY(), pos.getZ()));
		if (entry != null && entry.isAsLeft(state)) return !Makeover.isBuilt(entry.before());
		return (state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)) && !EverydaySkills.isWorked(level, pos)
			&& ExportTerrain.of(level).filter(made -> !made.terrain().isFirstLand()).isPresent();
	}

	/** True for blocks that nature does not make, such as planks, farmland and torches. */
	public static boolean isMadeByPeople(BlockState state) {
		return Makeover.isBuilt(state);
	}

	/** True once this chunk looks as it should. */
	public static boolean isDone(ServerLevel level, LevelChunk chunk) {
		return !isStale(level, workOf(level), chunk);
	}

	private static boolean isStale(ServerLevel level, Work work, LevelChunk chunk) {
		Ledger ledger = chunk.getAttached(LEDGER);
		if (ledger == null && work.look.evil().isEmpty() && work.look.hunted().isEmpty()) return false;
		return (ledger == null ? 0 : ledger.look) != lookAt(level, work.look, chunk.getPos());
	}

	private static int lookAt(ServerLevel level, Look look, ChunkPos chunk) {
		DfWorld world = ((DfChunkGenerator) level.getChunkSource().getGenerator()).export().world();
		return look.around(WorldScale.of(world).tileAt(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ()));
	}

	private static void tick(ServerLevel level, Work work) {
		for (Iterator<Slow> i = work.slow.iterator(); i.hasNext();) {
			Slow slow = i.next();
			if (level.getGameTime() % slow.pace != 0) continue;
			int count = Math.max(1, slow.left.size() * slow.pace / SLOWLY + 1);
			for (int n = 0; n < count && !slow.left.isEmpty(); n++) take(level, slow.chunk, slow.left.removeLast());
			if (slow.left.isEmpty()) {
				finish(slow.chunk, slow.look);
				i.remove();
			}
		}
		// One chunk a tick is enough, and nobody notices.
		Search ready = work.searches.stream().filter(s -> s.land.isDone()).findFirst().orElse(null);
		if (ready != null) {
			work.searches.remove(ready);
			LevelChunk chunk = level.getChunkSource().getChunkNow(ready.chunk.x(), ready.chunk.z());
			if (chunk != null && isStale(level, work, chunk)) {
				if (ready.look != work.look || !isSurrounded(level, ready.chunk)) work.waiting.add(ready.chunk);
				else change(level, work, chunk, ready.land.join());
			}
		}
		if (work.waiting.isEmpty() || work.searches.size() >= AT_ONCE || level.getGameTime() % 5 != 0) return;
		Look look = work.look;
		work.waiting.stream().filter(pos -> isSurrounded(level, pos)).sorted(Comparator.comparingDouble(pos -> toPlayer(level, pos))).limit(AT_ONCE - work.searches.size()).toList()
			.forEach(pos -> {
				work.waiting.remove(pos);
				LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
				if (!isStale(level, work, chunk)) return;
				Ledger ledger = chunk.getAttached(LEDGER);
				boolean paints = ledger != null && ledger.painted || !look.evil().isEmpty() && look.evil().keySet().stream().anyMatch(tile -> isBeside(level, tile, pos));
				work.searches.add(new Search(pos, look, CompletableFuture.supplyAsync(() -> redo(level, pos, look, paints), Util.backgroundExecutor())));
			});
	}

	private static boolean isBeside(ServerLevel level, Coord tile, ChunkPos chunk) {
		Coord at = WorldScale.of(((DfChunkGenerator) level.getChunkSource().getGenerator()).export().world()).tileAt(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
		return Math.abs(tile.x() - at.x()) <= 1 && Math.abs(tile.y() - at.y()) <= 1;
	}

	private static Redone redo(ServerLevel level, ChunkPos pos, Look look, boolean paints) {
		DfChunkGenerator generator = (DfChunkGenerator) level.getChunkSource().getGenerator();
		DfTerrain terrain = generator.export().terrain();
		IntBinaryOperator evilness = evilness(terrain, look);
		DfTerrain.Redrawn land = terrain.redraw(pos.x(), pos.z(), evilness);
		if (!paints) return new Redone(land, null);
		// The same way as Minecraft smooths the edges of biomes in new land, so that old land gets back what it had.
		BiomeManager smooth = new BiomeManager((quartX, quartY, quartZ) -> {
			int x = QuartPos.toBlock(quartX) + 2, y = QuartPos.toBlock(quartY) + 2, z = QuartPos.toBlock(quartZ) + 2;
			Column column = land.column(x, z);
			String usual = terrain.biomeAt(x, y, z, column);
			// The caverns below keep theirs.
			return generator.biome(usual.equals(column.biome()) ? terrain.biomeIf(x, z, column, evilness.applyAsInt(column.tileX(), column.tileY())) : usual);
		}, BiomeManager.obfuscateSeed(level.getSeed()));
		@SuppressWarnings("unchecked")
		Holder<Biome>[] biomes = new Holder[256 * level.getHeight()];
		for (int i = 0; i < biomes.length; i++) {
			biomes[i] = smooth.getBiome(pos.getMinBlockX() + (i & 15), level.getMinY() + (i >> 8), pos.getMinBlockZ() + (i >> 4 & 15));
		}
		return new Redone(land, biomes);
	}

	private static IntBinaryOperator evilness(DfTerrain terrain, Look look) {
		return (x, y) -> look.evilness(x, y, terrain::exportedEvilness);
	}

	private static boolean isSurrounded(ServerLevel level, ChunkPos pos) {
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				if (level.getChunkSource().getChunkNow(pos.x() + dx, pos.z() + dz) == null) return false;
			}
		}
		return true;
	}

	private static double toPlayer(ServerLevel level, ChunkPos pos) {
		return level.players().stream().mapToDouble(p -> Math.hypot(p.getX() - pos.getMiddleBlockX(), p.getZ() - pos.getMiddleBlockZ())).min().orElse(Double.MAX_VALUE);
	}

	private static void change(ServerLevel level, Work work, LevelChunk chunk, Redone land) {
		Ledger ledger = chunk.getAttachedOrCreate(LEDGER, Ledger::new);
		Makeover makeover = new Makeover(level, chunk, ledger, work.look, land.blocks);
		List<Makeover.Step> steps = makeover.steps();
		if (land.biomes != null) paint(level, chunk, ledger, land.biomes, makeover);
		int look = lookAt(level, work.look, chunk.getPos());
		if (toPlayer(level, chunk.getPos()) < IN_SIGHT && !steps.isEmpty()) {
			Collections.shuffle(steps);
			// Should this stop halfway, the land is neither what it was nor what it should be.
			ledger.look = HALFWAY;
			work.slow.add(new Slow(chunk, look, steps));
			return;
		}
		steps.forEach(step -> take(level, chunk, step));
		if (isHuntedNow(work.look, land.blocks)) scatter(level, chunk);
		finish(chunk, look);
	}

	private static void finish(LevelChunk chunk, int look) {
		Ledger ledger = chunk.getAttached(LEDGER);
		ledger.look = look;
		if (look == 0 && ledger.entries.isEmpty()) chunk.removeAttached(LEDGER);
		chunk.markUnsaved();
	}

	private static void take(ServerLevel level, LevelChunk chunk, Makeover.Step step) {
		BlockPos pos = Ledger.pos(chunk.getPos(), step.key());
		if (!Ledger.isSame(chunk.getBlockState(pos), step.from())) return;
		Ledger ledger = chunk.getAttached(LEDGER);
		BlockState to = step.to();
		if (Ledger.isSame(to, step.before())) ledger.entries.remove(step.key());
		else ledger.entries.put(step.key(), new Ledger.Entry(step.before(), to));
		level.setBlock(pos, to, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
		chunk.markUnsaved();
	}

	/** Gives the land the color of what it is now. */
	private static void paint(ServerLevel level, LevelChunk chunk, Ledger ledger, Holder<Biome>[] biomes, Makeover makeover) {
		boolean[] changed = {false};
		chunk.fillBiomes((x, y, z) -> {
			Holder<Biome> now = chunk.getBiome(x, y, z);
			if (makeover.isKept(x, z)) return now;
			Holder<Biome> wanted = biomes[y - level.getMinY() << 8 | (z & 15) << 4 | x & 15];
			changed[0] |= !wanted.equals(now);
			return wanted;
		});
		if (!changed[0]) return;
		ledger.painted = true;
		chunk.markUnsaved();
		level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
	}

	private static boolean isHuntedNow(Look look, DfTerrain.Redrawn land) {
		Column middle = land.column(land.chunkX() * 16 + 8, land.chunkZ() * 16 + 8);
		return look.hunted().containsKey(new Coord(middle.tileX(), middle.tileY()));
	}

	/** Most wild animals have fled or been eaten. Those that belong to somebody are still there. */
	private static void scatter(ServerLevel level, LevelChunk chunk) {
		if (!CreatureModule.isDfLevel(level)) return;
		ChunkPos pos = chunk.getPos();
		AABB area = new AABB(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(), pos.getMaxBlockX() + 1, level.getMaxY(), pos.getMaxBlockZ() + 1);
		level.getEntitiesOfClass(Animal.class, area, Wildlife::isGame).forEach(animal -> {
			if (level.getRandom().nextFloat() < EATEN) animal.discard();
		});
	}
}
