package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.building.Decay;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.building.Waterfront;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.ship.Harbor;
import io.github.gwmandrona.dfworlds.ship.Harbors;
import io.github.gwmandrona.dfworlds.terrain.ChunkDecorator;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Builds the harbors: together with the land, or later in land that was made before there were any. What somebody built
 * is left alone.
 */
public final class Harborside {
	private static final AttachmentType<Boolean> DONE = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "harbor"), Codec.BOOL);
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	/** Blocks next to the quay where the ground is brought to its height, step by step. */
	private static final int BANK = 9;
	private static final int SEA = Harbor.LEVEL - 1, CLEAR = 14, TALL = 40;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState();

	/** One harbor with its drawing, by chunk. */
	private record Works(Harbor harbor, Look look, Map<Long, Map<BlockPos, BlockState>> blocks) {}

	/** The harbors up to 6 blocks from a chunk, and whether the road to one may pass as near. */
	private record Around(List<Harbor> harbors, boolean road) {}

	/** All of one world. */
	private static final class Coast {
		final StoryLevel story;
		final DfTerrain terrain;
		final Harbors harbors;
		final Map<Integer, Works> works = new ConcurrentHashMap<>();
		/** What is around the chunks that were asked for lately. Every leaf that grows asks for it. */
		private final Map<Long, Around> around = new ConcurrentHashMap<>();

		Coast(StoryLevel story, DfTerrain terrain) {
			this.story = story;
			this.terrain = terrain;
			harbors = new Harbors(story.places().stream().map(p -> new Harbors.Town(p.site(), p.centerX(), p.centerZ(), p.plan().radius())).toList(), terrain::column,
				(x, z) -> !story.scarsIn(x >> 4, z >> 4).isEmpty());
		}

		List<Harbor> in(ChunkPos chunk, int margin) {
			return harbors.near(chunk.getMinBlockX() - margin, chunk.getMinBlockZ() - margin, chunk.getMaxBlockX() + margin, chunk.getMaxBlockZ() + margin);
		}

		Around around(BlockPos pos) {
			ChunkPos chunk = ChunkPos.containing(pos);
			Around known = around.get(chunk.pack());
			if (known == null) {
				if (around.size() > 4096) around.clear();
				known = new Around(in(chunk, 6), onRoad(this, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 20, true) != null);
				around.put(chunk.pack(), known);
			}
			return known;
		}

		Works works(Harbor harbor) { return works.computeIfAbsent(harbor.site(), id -> draw(harbor)); }

		private Works draw(Harbor harbor) {
			StoryLevel.PlacedSite place = story.place(harbor.site()).orElseThrow();
			Look look = place.plan().look() != null ? place.plan().look() : TownPlan.lookOf(story.history(), place.site());
			Decay decay = Drawings.decay(SiteFate.lookOf(story.history(), place.site()));
			Drawing drawing = Waterfront.draw(look, harbor, decay);
			Rotation turned = Rotation.values()[harbor.quarter()];
			Map<Long, Map<BlockPos, BlockState>> blocks = new HashMap<>();
			Masonry.lay(look, drawing, (x, y, z) -> new BlockPos(harbor.worldX(x, z), Harbor.LEVEL + y, harbor.worldZ(x, z)), turned,
				(pos, state) -> blocks.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), k -> new HashMap<>()).put(pos, state));
			return new Works(harbor, look, blocks);
		}
	}

	/** Reads and writes one chunk, whether or not it is part of a level already. */
	private interface Site {
		BlockState get(BlockPos pos);

		void set(BlockPos pos, BlockState state);
	}

	private static final Map<StoryLevel, Coast> COASTS = new ConcurrentHashMap<>();
	private static final Map<ServerLevel, Deque<ChunkPos>> WAITING = new HashMap<>();

	private Harborside() {}

	static void init() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> COASTS.clear());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			COASTS.clear();
			WAITING.clear();
		});
		ChunkDecorator.register(new ChunkDecorator() {
			@Override
			public void decorate(ChunkAccess chunk, DfWorld world, SurfaceHeight ground) {
				if (!(ground instanceof DfTerrain terrain)) return;
				Coast coast = coastOf(world, terrain);
				Site site = new Site() {
					@Override
					public BlockState get(BlockPos pos) { return chunk.getBlockState(pos); }

					@Override
					public void set(BlockPos pos, BlockState state) { chunk.setBlockState(pos, state); }
				};
				for (Harbor harbor : coast.in(chunk.getPos(), BANK)) build(coast, coast.works(harbor), chunk.getPos(), site, false);
				roads(coast, chunk.getPos(), site);
				chunk.setAttached(DONE, true);
			}

			@Override
			public boolean reserves(BlockPos pos, BlockState state, DfWorld world, SurfaceHeight ground) {
				if (!(ground instanceof DfTerrain terrain)) return false;
				Coast coast = coastOf(world, terrain);
				ChunkPos chunk = ChunkPos.containing(pos);
				for (Harbor harbor : coast.around(pos).harbors) {
					Map<BlockPos, BlockState> blocks = coast.works(harbor).blocks.get(chunk.pack());
					if (blocks != null && blocks.containsKey(pos)) return true;
				}
				return false;
			}

			@Override
			public boolean staysClear(BlockPos pos, DfWorld world, SurfaceHeight ground) {
				if (!(ground instanceof DfTerrain terrain)) return false;
				Coast coast = coastOf(world, terrain);
				Around around = coast.around(pos);
				for (Harbor harbor : around.harbors) {
					if (!harbor.touches(pos.getX() - 6, pos.getZ() - 6, pos.getX() + 6, pos.getZ() + 6)) continue;
					int[] at = harbor.local(pos.getX(), pos.getZ());
					if (Math.abs(at[0]) <= harbor.basinHalf() + 3 && at[1] >= -harbor.back() - 4 && at[1] <= harbor.basinEnd() || harbor.isChannel(at[0], at[1])) return true;
				}
				return around.road && onRoad(coast, pos.getX(), pos.getZ(), 3) != null;
			}
		});
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, isNew) -> {
			if (!chunk.hasAttached(DONE) && ExportTerrain.isExport(level)) WAITING.computeIfAbsent(level, k -> new ArrayDeque<>()).add(chunk.getPos());
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Deque<ChunkPos> waiting = WAITING.get(level);
			if (waiting == null) return;
			for (int i = 0; i < 40 && !waiting.isEmpty(); i++) if (later(level, waiting.poll())) return;
		});
	}

	/** Adds harbors to land from before there were any. True if that was some work. */
	static boolean later(ServerLevel level, ChunkPos pos) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
		Coast coast = chunk == null ? null : coastOf(level).orElse(null);
		if (coast == null) return false;
		chunk.setAttached(DONE, true);
		List<Harbor> harbors = coast.in(pos, BANK);
		boolean road = hasRoad(coast, pos);
		if (harbors.isEmpty() && !road) return false;
		if (harbors.stream().anyMatch(harbor -> isInUse(chunk, harbor))) return true;
		Site site = new Site() {
			@Override
			public BlockState get(BlockPos at) { return chunk.getBlockState(at); }

			@Override
			public void set(BlockPos at, BlockState state) { level.setBlock(at, state, QUIETLY); }
		};
		for (Harbor harbor : harbors) build(coast, coast.works(harbor), pos, site, true);
		roads(coast, pos, site);
		return true;
	}

	/** True if somebody built something where the quay should be. */
	private static boolean isInUse(LevelChunk chunk, Harbor harbor) {
		ChunkPos pos = chunk.getPos();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) {
			for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
				int[] local = harbor.local(x, z);
				if (!harbor.isQuay(local[0], local[1]) && !(Math.abs(local[0]) <= harbor.half() && local[1] > 0 && local[1] <= harbor.pierEnd())) continue;
				int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = SEA - 3; y <= top; y++) {
					BlockState state = chunk.getBlockState(at.set(x, y, z));
					if (Landscape.isMadeByPeople(state) && !Commons.PAVING.contains(state.getBlock())) return true;
				}
			}
		}
		return false;
	}

	static Optional<Coast> coastOf(ServerLevel level) { return ExportTerrain.of(level).map(export -> coastOf(export.world(), export.terrain())); }

	private static Coast coastOf(DfWorld world, DfTerrain terrain) {
		StoryLevel story = StoryModule.storyOf(world, terrain);
		return COASTS.computeIfAbsent(story, s -> new Coast(s, terrain));
	}

	/** All harbors of this level, or null if it was not made from an export. */
	public static Harbors harbors(ServerLevel level) { return coastOf(level).map(coast -> coast.harbors).orElse(null); }

	// --- Ground ------------------------------------------------------------------------------------------------------

	private static void build(Coast coast, Works works, ChunkPos chunk, Site out, boolean late) {
		Harbor harbor = works.harbor;
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				int[] at = harbor.local(x, z);
				if (harbor.isQuay(at[0], at[1])) quay(coast, works.look, x, z, out, late);
				else if (harbor.isBasin(at[0], at[1]) || harbor.isChannel(at[0], at[1])) dig(coast, harbor, at, x, z, out, late);
				else bank(coast, harbor, at, x, z, out, late);
			}
		}
		Map<BlockPos, BlockState> blocks = works.blocks.get(chunk.pack());
		if (blocks != null) blocks.forEach((pos, state) -> out.set(pos, wet(pos, state)));
	}

	/** Air in a drawing is water where the sea is, and what can hold water does. */
	private static BlockState wet(BlockPos pos, BlockState state) {
		if (pos.getY() > SEA) return state;
		if (state.isAir()) return WATER;
		var wet = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
		return state.hasProperty(wet) ? state.setValue(wet, true) : state;
	}

	private static void quay(Coast coast, Look look, int x, int z, Site out, boolean late) {
		Column column = coast.terrain.column(x, z);
		BlockState fill = look.region() == Region.SAND ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
		for (int y = Math.min(column.groundY() - 1, SEA); y <= SEA; y++) out.set(new BlockPos(x, y, z), fill);
		clear(x, z, Harbor.LEVEL + 1, Math.max(column.groundY(), Harbor.LEVEL) + (late ? TALL : CLEAR), out);
	}

	private static void clear(int x, int z, int from, int to, Site out) {
		for (int y = from; y <= to; y++) {
			BlockPos pos = new BlockPos(x, y, z);
			if (!out.get(pos).isAir()) out.set(pos, AIR);
		}
	}

	private static void dig(Coast coast, Harbor harbor, int[] at, int x, int z, Site out, boolean late) {
		Column column = coast.terrain.column(x, z);
		// The sides slope up to the sea floor, not in a straight line.
		int side = (harbor.isBasin(at[0], at[1]) ? harbor.basinHalf() : Harbor.CHANNEL) - Math.abs(at[0]);
		int bottom = Harbor.BOTTOM + Math.max(0, 3 - (int) Math.floor(side * 0.8 + 1.4 * Math.sin(at[1] * 0.55 + Math.signum(at[0])) + Math.sin(at[1] * 0.23)));
		if (column.groundY() > bottom) {
			for (int y = bottom + 1; y <= SEA; y++) out.set(new BlockPos(x, y, z), WATER);
			out.set(new BlockPos(x, bottom, z), Math.floorMod(x * 31 + z * 17, 5) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.SAND.defaultBlockState());
			out.set(new BlockPos(x, bottom - 1, z), Blocks.SANDSTONE.defaultBlockState());
		}
		if (column.groundY() > SEA) clear(x, z, SEA + 1, column.groundY() + (late ? TALL : CLEAR), out);
	}

	/** Slopes the land beside the quay, so that it neither towers over it nor falls away from it. */
	private static void bank(Coast coast, Harbor harbor, int[] at, int x, int z, Site out, boolean late) {
		int beside = Math.max(Math.abs(at[0]) - harbor.half(), Math.max(-harbor.back() - at[1], at[1] - Harbor.EDGE));
		if (beside > BANK || beside < 1 || coast.story.isOnPlot(x, z)) return;
		Column column = coast.terrain.column(x, z);
		int ground = column.groundY(), highest = Harbor.LEVEL + beside / 2 + (beside + 1) / 2, lowest = Harbor.LEVEL - beside / 2;
		BlockState top = out.get(new BlockPos(x, ground, z));
		if (ground > highest) {
			clear(x, z, highest + 1, ground + (late ? TALL : CLEAR), out);
			out.set(new BlockPos(x, highest, z), top);
		} else if (!column.isWater() && ground < lowest) {
			for (int y = ground; y < lowest; y++) out.set(new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState());
			out.set(new BlockPos(x, lowest, z), top);
		}
	}

	// --- The road to the town ----------------------------------------------------------------------------------------

	/** The harbor whose road passes this close to a place, or null. */
	private static Harbor onRoad(Coast coast, int x, int z, double margin) { return onRoad(coast, x, z, margin, false); }

	/** @param inTown whether the part that the town's own streets replace counts too */
	private static Harbor onRoad(Coast coast, int x, int z, double margin, boolean inTown) {
		for (StoryLevel.PlacedSite place : coast.story.places()) {
			if (!Harbors.mayHave(place.site()) || place.distance(x, z) > place.plan().radius() + 330 + (inTown ? margin : 0)) continue;
			Harbor harbor = coast.harbors.of(place.site().id()).orElse(null);
			if (harbor == null) continue;
			double fromX = harbor.worldX(0, -harbor.back()), fromZ = harbor.worldZ(0, -harbor.back()), dx = place.centerX() - fromX, dz = place.centerZ() - fromZ;
			double part = Math.clamp(((x - fromX) * dx + (z - fromZ) * dz) / (dx * dx + dz * dz), 0, 1);
			// It bends a little, as roads do.
			double bend = Math.sin(part * Math.PI * 2) * Math.min(7, Math.hypot(dx, dz) / 16), length = Math.hypot(dx, dz);
			double off = Math.hypot(x - fromX - part * dx + dz / length * bend, z - fromZ - part * dz - dx / length * bend);
			if (off <= 1.6 + margin && (inTown || !place.plan().underground() ? place.distance(x, z) > place.plan().radius() - 8 : place.distance(x, z) > 9)) return harbor;
		}
		return null;
	}

	private static boolean hasRoad(Coast coast, ChunkPos chunk) { return onRoad(coast, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), 12) != null; }

	private static void roads(Coast coast, ChunkPos chunk, Site out) {
		if (!hasRoad(coast, chunk)) return;
		for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
			for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
				Harbor harbor = onRoad(coast, x, z, 0);
				if (harbor == null || coast.story.isOnPlot(x, z)) continue;
				int[] at = harbor.local(x, z);
				if (harbor.isQuay(at[0], at[1]) || Math.max(Math.abs(at[0]) - harbor.half(), Math.max(-harbor.back() - at[1], at[1] - Harbor.EDGE)) <= BANK && Math.abs(coast.terrain.column(x, z).groundY() - Harbor.LEVEL) > 4) continue;
				Column column = coast.terrain.column(x, z);
				Look look = coast.works(harbor).look;
				int y = Math.max(column.groundY(), column.waterY());
				BlockPos pos = new BlockPos(x, y, z);
				if (Landscape.isMadeByPeople(out.get(pos)) || column.feature() == Column.Feature.ROAD || column.feature() == Column.Feature.BRIDGE) continue;
				if (column.isWater()) out.set(pos.above(), Masonry.state(look, io.github.gwmandrona.dfworlds.building.Brick.of(io.github.gwmandrona.dfworlds.building.Stuff.PLANKS, io.github.gwmandrona.dfworlds.building.Shape.SLAB)));
				else if (look.pick(x * 7 + z * 131, 12) > 1) out.set(pos, Commons.paving(look, x, z));
			}
		}
	}
}
