package io.github.gwmandrona.dfworlds.wilds;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Works out which blocks of a chunk have to change for its land to look as it should. It starts from what was there before
 * {@link Landscape} changed anything, and gives the same answer every time. It leaves out everything near what somebody built.
 */
final class Makeover {
	/** One block to change, unless it is no longer what it was when this was worked out. */
	record Step(int key, BlockState before, BlockState from, BlockState to) {
	}

	private enum Kind { OPEN, PLANT, SOIL, GROUND, LOG, LEAVES, BUILT }

	/** Blocks from the ground up in which anything can change, and that are searched for buildings. */
	private static final int HIGHEST = 48, DEEPEST = 3;
	private static final List<TagKey<Block>> GROUND = List.of(BlockTags.BASE_STONE_OVERWORLD, BlockTags.SAND, BlockTags.ORES, BlockTags.BADLANDS_TERRACOTTA, BlockTags.SNOW, BlockTags.ICE);
	private static final Set<Block> MORE_GROUND = Set.of(Blocks.GRAVEL, Blocks.CLAY, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CALCITE, Blocks.BASALT, Blocks.SMOOTH_BASALT,
		Blocks.DRIPSTONE_BLOCK, Blocks.BLACKSTONE, Blocks.SOUL_SOIL, Blocks.PACKED_MUD, Blocks.MAGMA_BLOCK, Metals.TIN_ORE, Metals.DEEPSLATE_TIN_ORE);
	private static final Set<Block> PLANTS = Set.of(Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.SUGAR_CANE, Blocks.CACTUS, Blocks.MOSS_CARPET, Blocks.PALE_MOSS_CARPET,
		Blocks.PALE_HANGING_MOSS, Blocks.HANGING_ROOTS, Blocks.BAMBOO, Blocks.BEE_NEST, Blocks.MUSHROOM_STEM, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MANGROVE_ROOTS,
		Blocks.PUMPKIN, Blocks.MELON, Blocks.COCOA, Blocks.CREAKING_HEART, Blocks.LILY_PAD, Blocks.SWEET_BERRY_BUSH, Blocks.FIREFLY_BUSH);
	private static final Map<Block, Kind> KINDS = new ConcurrentHashMap<>();

	private final ServerLevel level;
	private final LevelChunk chunk;
	private final Ledger ledger;
	private final Look look;
	private final DfTerrain.Redrawn land;
	/** What tells how the land was made, or null for the first land, where nothing natural looks like a building. */
	private final DfTerrain terrain;
	private final boolean[] kept;
	private final Int2ObjectMap<BlockState> wanted = new Int2ObjectOpenHashMap<>();
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

	/** Every chunk around this one has to be loaded. */
	Makeover(ServerLevel level, LevelChunk chunk, Ledger ledger, Look look, DfTerrain.Redrawn land) {
		this.level = level;
		this.chunk = chunk;
		this.ledger = ledger;
		this.look = look;
		this.land = land;
		terrain = ExportTerrain.of(level).map(ExportTerrain::terrain).filter(made -> !made.isFirstLand()).orElse(null);
		kept = findBuilt();
	}

	/** True where somebody built something near, so that the land stays as it is. */
	boolean isKept(int x, int z) {
		return kept[(z & 15) * 16 + (x & 15)];
	}

	// --- What stays as it is -----------------------------------------------------------------------------------------

	private boolean[] findBuilt() {
		int west = chunk.getPos().getMinBlockX(), north = chunk.getPos().getMinBlockZ(), margin = DfTerrain.MARGIN;
		boolean[] near = new boolean[256];
		for (int dz = -margin; dz < 16 + margin; dz++) {
			for (int dx = -margin; dx < 16 + margin; dx++) {
				if (!isBuiltOn(west + dx, north + dz)) continue;
				for (int z = Math.max(0, dz - margin); z <= Math.min(15, dz + margin); z++) {
					for (int x = Math.max(0, dx - margin); x <= Math.min(15, dx + margin); x++) near[z * 16 + x] = true;
				}
			}
		}
		return near;
	}

	private boolean isBuiltOn(int x, int z) {
		LevelChunk here = level.getChunk(x >> 4, z >> 4);
		Ledger changed = here == chunk ? ledger : here.getAttached(Landscape.LEDGER);
		Column column = land.column(x, z);
		boolean road = column.feature() == Column.Feature.ROAD || column.feature() == Column.Feature.BRIDGE;
		boolean worked = EverydaySkills.isAnyWorked(here);
		int top = Math.min(here.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), column.groundY() + HIGHEST);
		io.github.gwmandrona.dfworlds.terrain.Block[] first = null;
		for (int y = column.groundY() - DEEPEST; y <= top; y++) {
			BlockState state = here.getBlockState(at.set(x, y, z));
			if (state.isAir()) continue;
			Ledger.Entry entry = changed == null ? null : changed.entries.get(Ledger.key(x, y, z));
			if (entry != null && entry.isAsLeft(state)) continue;
			Kind kind = kindOf(state);
			if (terrain != null && !(worked && EverydaySkills.isWorked(level, at)) && (kind == Kind.BUILT || (kind == Kind.SOIL || kind == Kind.GROUND) && y > column.groundY())) {
				// Boulders, pillars of rock and loose stones were there from the start.
				if (first == null) terrain.fill(x, z, column, first = new io.github.gwmandrona.dfworlds.terrain.Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y]);
				BlockState made = DfChunkGenerator.stateOf(first[y - DfTerrain.MIN_Y]);
				// Minecraft mixes veins of other stone into them.
				if (made.is(state.getBlock()) || kind == Kind.GROUND && kindOf(made) == Kind.GROUND) continue;
			}
			if (kind == Kind.BUILT && !(road && (state.is(Blocks.DIRT_PATH) || y <= column.surfaceY()))) return true;
			// Nothing in nature heaps up soil or stone on top of the land.
			if ((kind == Kind.SOIL || kind == Kind.GROUND && !state.is(BlockTags.SNOW) && !state.is(BlockTags.ICE)) && y > column.groundY()) return true;
			if (kind == Kind.LEAVES && state.getValue(LeavesBlock.PERSISTENT) && !state.is(Blocks.FLOWERING_AZALEA_LEAVES)) return true;
			if (worked && (kind == Kind.LOG || kind == Kind.GROUND) && EverydaySkills.isWorked(level, at)) return true;
		}
		return false;
	}

	/** True for what nature does not make. */
	static boolean isBuilt(BlockState state) {
		return kindOf(state) == Kind.BUILT;
	}

	private static Kind kindOf(BlockState state) {
		return KINDS.computeIfAbsent(state.getBlock(), block -> {
			BlockState usual = block.defaultBlockState();
			if (usual.isAir()) return Kind.OPEN;
			if (block instanceof LeavesBlock) return Kind.LEAVES;
			if (usual.is(BlockTags.OVERWORLD_NATURAL_LOGS)) return Kind.LOG;
			if (usual.is(BlockTags.SUBSTRATE_OVERWORLD)) return Kind.SOIL;
			if (GROUND.stream().anyMatch(usual::is) || Metals.isLateOre(block) || MORE_GROUND.contains(block)) return Kind.GROUND;
			if (usual.canBeReplaced() || usual.is(BlockTags.FLOWERS) || PLANTS.contains(block)) return usual.getFluidState().isEmpty() ? Kind.PLANT : Kind.OPEN;
			return Kind.BUILT;
		});
	}

	/** What was there before anything was changed. */
	private BlockState original(int x, int y, int z) {
		BlockState state = chunk.getBlockState(at.set(x, y, z));
		Ledger.Entry entry = ledger.entries.get(Ledger.key(x, y, z));
		return entry != null && entry.isAsLeft(state) ? entry.before() : Seasons.withoutWinter(chunk, at, state);
	}

	// --- What changes ------------------------------------------------------------------------------------------------

	List<Step> steps() {
		int west = chunk.getPos().getMinBlockX(), north = chunk.getPos().getMinBlockZ();
		for (int z = north; z < north + 16; z++) {
			for (int x = west; x < west + 16; x++) {
				if (!isKept(x, z)) dress(x, z, land.column(x, z));
			}
		}
		for (DfTerrain.Change change : land.plants()) {
			if (isKept(change.x(), change.z())) continue;
			BlockState there = original(change.x(), change.y(), change.z()), before = DfChunkGenerator.stateOf(change.before()), now = DfChunkGenerator.stateOf(change.now());
			boolean fits = before.isAir() ? there.isAir() || kindOf(there) == Kind.PLANT && !there.is(BlockTags.LOGS) || kindOf(there) == Kind.LEAVES
				: Ledger.isSame(there, before) || kindOf(before) == Kind.SOIL && kindOf(there) == Kind.SOIL;
			if (!fits) continue;
			want(change.x(), change.y(), change.z(), now);
			// Grass does not stand on tainted soil.
			if (now.is(Blocks.SOUL_SOIL)) clear(change.x(), change.y() + 1, change.z());
		}
		List<Step> steps = new ArrayList<>();
		IntSet keys = new IntOpenHashSet(ledger.entries.keySet());
		keys.addAll(wanted.keySet());
		for (int key : keys) {
			BlockPos pos = Ledger.pos(chunk.getPos(), key);
			if (isKept(pos.getX(), pos.getZ())) continue;
			BlockState before = original(pos.getX(), pos.getY(), pos.getZ()), from = chunk.getBlockState(pos), to = wanted.getOrDefault(key, before);
			if (!Ledger.isSame(from, to)) steps.add(new Step(key, before, from, to));
			// Somebody changed it since, so it is theirs.
			else if (ledger.entries.containsKey(key) && !ledger.entries.get(key).isAsLeft(from)) ledger.entries.remove(key);
		}
		return steps;
	}

	private void want(int x, int y, int z, BlockState state) {
		wanted.put(Ledger.key(x, y, z), state);
	}

	/** Takes a plant away, all of it. */
	private void clear(int x, int y, int z) {
		for (int up = 0; up < 2 && kindOf(original(x, y + up, z)) == Kind.PLANT; up++) want(x, y + up, z, Blocks.AIR.defaultBlockState());
	}

	private void dress(int x, int z, Column column) {
		Coord tile = new Coord(column.tileX(), column.tileY());
		Boolean evil = look.evil().get(tile);
		Look.Marks marks = look.hunted().get(tile);
		if (evil == null && marks == null || column.isWater()) return;
		int ground = column.groundY(), top = Math.min(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), ground + HIGHEST);
		for (int y = ground + 1; y <= top; y++) {
			BlockState was = original(x, y, z), now = was;
			if (was.isAir()) {
				if (marks == Look.Marks.WEBBED && roll(x, y, z, 1) < 0.05 && isByTree(x, y, z)) want(x, y, z, Blocks.COBWEB.defaultBlockState());
				continue;
			}
			if (evil != null) now = evil ? withered(x, y, z, now) : healed(now);
			if (marks != null && !now.isAir()) now = marked(marks, x, y, z, ground, now);
			if (!Ledger.isSame(now, was)) want(x, y, z, now);
			if (Boolean.TRUE.equals(evil) && now.is(Blocks.PALE_OAK_LEAVES) && y > ground + 3 && original(x, y - 1, z).isAir() && roll(x, y, z, 2) < 0.12) {
				want(x, y - 1, z, Blocks.PALE_HANGING_MOSS.defaultBlockState().setValue(HangingMossBlock.TIP, true));
			}
		}
		BlockState soil = original(x, ground, z);
		if (kindOf(soil) != Kind.SOIL) return;
		BlockState now = Boolean.FALSE.equals(evil) && soil.is(Blocks.PALE_MOSS_BLOCK) ? Blocks.MOSS_BLOCK.defaultBlockState() : soil;
		if (Boolean.TRUE.equals(evil)) {
			if (patch(x, z, 9, 0.45, 3)) now = Blocks.PALE_MOSS_BLOCK.defaultBlockState();
			else if (patch(x, z, 7, 0.4, 4)) now = Blocks.COARSE_DIRT.defaultBlockState();
		}
		if (marks != null) now = trampled(marks, x, z, ground, now);
		if (now != soil) want(x, ground, z, now);
	}

	private BlockState withered(int x, int y, int z, BlockState was) {
		return switch (kindOf(was)) {
			case LOG -> as(Blocks.PALE_OAK_LOG, was);
			case LEAVES -> was.is(Blocks.FLOWERING_AZALEA_LEAVES) ? was : roll(x, y, z, 5) < 0.4 ? Blocks.AIR.defaultBlockState() : as(Blocks.PALE_OAK_LEAVES, was);
			// By column, so that both halves of a tall plant go.
			case PLANT -> was.is(BlockTags.FLOWERS) || was.is(Blocks.VINE) || roll(x, 0, z, 6) < 0.35 ? deadPlant(x, y, z, was) : was;
			default -> was;
		};
	}

	private BlockState deadPlant(int x, int y, int z, BlockState was) {
		return kindOf(original(x, y - 1, z)) == Kind.SOIL && roll(x, 0, z, 7) < 0.5 ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.AIR.defaultBlockState();
	}

	private static BlockState healed(BlockState was) {
		if (was.is(Blocks.PALE_OAK_LOG)) return as(Blocks.OAK_LOG, was);
		if (was.is(Blocks.CREAKING_HEART)) return Blocks.OAK_LOG.defaultBlockState();
		if (was.is(Blocks.PALE_OAK_LEAVES)) return as(Blocks.OAK_LEAVES, was);
		return was.is(Blocks.PALE_MOSS_CARPET) || was.is(Blocks.PALE_HANGING_MOSS) ? Blocks.AIR.defaultBlockState() : was;
	}

	private BlockState marked(Look.Marks marks, int x, int y, int z, int ground, BlockState was) {
		Kind kind = kindOf(was);
		boolean struck = isStruck(marks, x, z);
		if (marks == Look.Marks.SCORCHED && struck) {
			return kind == Kind.LEAVES && roll(x, y, z, 9) < 0.8 || kind == Kind.PLANT ? Blocks.AIR.defaultBlockState() : kind == Kind.LOG ? as(Blocks.DARK_OAK_LOG, was) : was;
		}
		if (marks == Look.Marks.POISONED && (kind == Kind.LEAVES && struck && roll(x, y, z, 9) < 0.6 || kind == Kind.PLANT && struck)) return deadPlant(x, y, z, was);
		// As high as it can reach.
		return kind == Kind.LOG && y <= ground + 5 && roll(x, 0, z, 10) < 0.5 ? stripped(was) : was;
	}

	/** Where its breath went. Fire burns whole clearings into a forest, which can be seen from far away. */
	private static boolean isStruck(Look.Marks marks, int x, int z) {
		return marks == Look.Marks.SCORCHED ? patch(x, z, 26, 0.6, 8) : patch(x, z, 11, 0.4, 8);
	}

	private BlockState trampled(Look.Marks marks, int x, int z, int ground, BlockState was) {
		boolean struck = isStruck(marks, x, z);
		if (marks == Look.Marks.SCORCHED && struck) {
			double roll = roll(x, 0, z, 11);
			return (roll < 0.15 ? Blocks.BLACKSTONE : roll < 0.4 ? Blocks.GRAVEL : Blocks.COARSE_DIRT).defaultBlockState();
		}
		if (marks == Look.Marks.POISONED && struck) return Blocks.MYCELIUM.defaultBlockState();
		// What is left of its prey.
		if (roll(x, 0, z, 12) < 0.0025 && original(x, ground + 1, z).isAir()) {
			want(x, ground + 1, z, Blocks.BONE_BLOCK.defaultBlockState().setValue(BlockStateProperties.AXIS, roll(x, 0, z, 13) < 0.5 ? Direction.Axis.X : Direction.Axis.Z));
		}
		if (!patch(x, z, 8, 0.35, 14)) return was;
		// Its claws leave long furrows.
		return Math.floorMod(x + z, 3) == 0 ? Blocks.ROOTED_DIRT.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
	}

	private boolean isByTree(int x, int y, int z) {
		for (Direction side : Direction.values()) {
			int nx = x + side.getStepX(), nz = z + side.getStepZ();
			if (nx >> 4 != chunk.getPos().x() || nz >> 4 != chunk.getPos().z()) continue;
			Kind kind = kindOf(original(nx, y + side.getStepY(), nz));
			if (kind == Kind.LOG || kind == Kind.LEAVES) return true;
		}
		return false;
	}

	/** Another block that lies or hangs the same way. */
	private static BlockState as(Block block, BlockState like) {
		return block.withPropertiesOf(like);
	}

	private static BlockState stripped(BlockState log) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(log.getBlock());
		return BuiltInRegistries.BLOCK.getOptional(id.withPrefix("stripped_")).map(bare -> as(bare, log)).orElse(log);
	}

	// --- Chance that is the same every time ----------------------------------------------------------------------------

	private static double roll(int x, int y, int z, int salt) {
		long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ y * 0x165667B19E3779F9L ^ salt * 0x27D4EB2F165667C5L;
		h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
		h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
		return ((h ^ h >>> 31) >>> 11) * 0x1.0p-53;
	}

	/** True in round spots, of which there is one at most in each square of this size. */
	private static boolean patch(int x, int z, int size, double odds, int salt) {
		int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size);
		if (roll(cx, 1, cz, salt) >= odds) return false;
		double radius = size * (0.25 + 0.25 * roll(cx, 2, cz, salt)), room = size - 2 * radius;
		double dx = x + 0.5 - cx * size - radius - room * roll(cx, 3, cz, salt), dz = z + 0.5 - cz * size - radius - room * roll(cx, 4, cz, salt);
		return dx * dx + dz * dz < radius * radius * (0.7 + 0.5 * roll(x, 5, z, salt));
	}
}
