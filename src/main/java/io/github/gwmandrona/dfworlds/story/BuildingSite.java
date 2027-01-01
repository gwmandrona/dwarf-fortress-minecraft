package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Stuff;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * One house or stretch of wall that a town adds, as a list of steps that is always the same. Only what nature put there
 * makes way for it. A place where someone dug or built is refused before the first step.
 */
final class BuildingSite {
	enum Ground { FREE, TAKEN,
		/** Not all of it is loaded. */
		UNKNOWN }

	/** What is put down together, such as both halves of a door. */
	private record Step(Map<BlockPos, BlockState> blocks) {}

	/** No drops, and nothing falls off before its own turn. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** Open space above the roof. */
	private static final int HEADROOM = 2;
	/** Nobody builds this close to what somebody else built. */
	private static final int MARGIN = 2;
	private static final int STEEPEST = 4;
	/** For buildings that take up this many columns, because hardly any ground is level all the way. */
	private static final int STEEPEST_LARGE = 8, LARGE = 400;
	/** Lies around in the wild and is no part of a tree or of plain ground. Nobody clears it unless they are paid to. */
	private static final Set<Block> WILD = Set.of(Blocks.MOSSY_COBBLESTONE, Blocks.BEE_NEST, Blocks.SWEET_BERRY_BUSH, Blocks.PALE_HANGING_MOSS, Blocks.PALE_MOSS_CARPET, Blocks.MOSS_CARPET,
		Blocks.PALE_MOSS_BLOCK, Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.PODZOL, Blocks.SOUL_SOIL, Blocks.SOUL_SAND, Blocks.DIRT_PATH, Blocks.COBWEB);
	private static final int LARGEST_TREE = 256, WIDEST_TREE = 4;

	private final StoryLevel story;
	private final List<BlockPos> columns = new ArrayList<>();
	private final List<Step> steps = new ArrayList<>();
	private final int margin, top;
	/** The first step that adds something. */
	private final int firstBlock;
	private final BlockPos low, high, door;
	/** True if the owner of the land wants it. Then more has to make way. */
	private boolean ordered;
	/** What was in the way when somebody last looked, or null. */
	private BlockPos obstacle;

	/** @param placed a house that is not there yet */
	static BuildingSite house(StoryLevel story, StoryLevel.PlacedPlot placed) {
		TownPlan.Plot plot = placed.plot();
		int hx = plot.width() / 2, hz = plot.depth() / 2;
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Drawing drawing = plot.look() == null ? null : Drawings.whole(plot);
		BlockState foundation = drawing != null ? Masonry.state(plot.look(), Brick.of(Stuff.BASE)) : Palette.of(story, placed.place()).foundation().defaultBlockState();
		List<BlockPos> columns = new ArrayList<>();
		int highest = placed.floorY();
		for (int dx = -hx; dx <= hx; dx++) {
			for (int dz = -hz; dz <= hz; dz++) {
				BlockPos floor = placed.at(dx, 0, dz);
				columns.add(floor);
				int ground = story.ground().at(floor.getX(), floor.getZ());
				highest = Math.max(highest, ground);
				boolean yard = drawing != null && drawing.get(dx, 0, dz) == null;
				for (int y = ground + 1; y < floor.getY(); y++) blocks.put(floor.atY(y), yard ? Masonry.state(plot.look(), Brick.of(Stuff.EARTH)) : foundation);
				if (yard && ground < floor.getY()) blocks.put(floor, Masonry.state(plot.look(), Brick.of(Stuff.TURF)));
			}
		}
		TownPlacer.blocks(placed, Palette.of(story, placed.place()), SiteFate.Kind.STANDING, blocks::put);
		int top = Math.max(highest, placed.floorY() + plot.height() + Builder.roofHeight(plot)) + HEADROOM;
		BuildingSite site = new BuildingSite(story, columns, blocks, placed.floorY() + 1, top, MARGIN, placed.at(0, 1, hz + 2));
		Map<BlockPos, BlockState> way = new LinkedHashMap<>();
		if (plot.use() == TownPlan.Use.TENT) Doorsteps.blocksAtTent(story, placed, way::put);
		else Doorsteps.blocks(story, placed, way::put);
		way.forEach((pos, state) -> site.steps.add(new Step(Map.of(pos, state))));
		return site;
	}

	/** The same for a house that a player wants on their own land. */
	static BuildingSite order(StoryLevel story, StoryLevel.PlacedPlot placed) {
		BuildingSite site = house(story, placed);
		site.ordered = true;
		return site;
	}

	static BuildingSite wall(StoryLevel story, StoryLevel.PlacedSite place, int rings, int stretch) {
		Map<BlockPos, BlockState> blocks = wallBlocks(story, place, rings, stretch, false);
		Set<Long> seen = new HashSet<>();
		List<BlockPos> columns = blocks.keySet().stream().filter(p -> seen.add(p.atY(0).asLong())).toList();
		int lowest = columns.stream().mapToInt(p -> story.ground().at(p.getX(), p.getZ())).min().orElse(0), top = blocks.keySet().stream().mapToInt(BlockPos::getY).max().orElse(0);
		BlockPos start = columns.isEmpty() ? new BlockPos(place.centerX(), place.gateY(), place.centerZ()) : columns.get(columns.size() / 2);
		// Those who build it stand inside.
		BlockPos inside = start.offset(2 * Integer.signum(place.centerX() - start.getX()), 1, 2 * Integer.signum(place.centerZ() - start.getZ()));
		return new BuildingSite(story, columns, blocks, lowest + 1, top + HEADROOM, 0, inside);
	}

	/** One stretch of a town's wall, as it stands or as it is after the town fell. */
	static Map<BlockPos, BlockState> wallBlocks(StoryLevel story, StoryLevel.PlacedSite place, int rings, int stretch, boolean fallen) {
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Palette palette = Palette.of(story, place);
		int cx = place.centerX(), cz = place.centerZ();
		Look look = place.plan().look();
		if (look != null) {
			TownWall.build(look, rings, stretch, fallen, (x, z) -> story.ground().at(cx + x, cz + z), (x, z) -> story.dry().at(cx + x, cz + z),
				(x, y, z, brick) -> blocks.put(new BlockPos(cx + x, y, cz + z), Masonry.state(look, brick)));
			return blocks;
		}
		TownWall.build(rings, stretch, fallen, place.site().id(), (x, z) -> story.ground().at(cx + x, cz + z), (x, z) -> story.dry().at(cx + x, cz + z),
			(x, y, z, part) -> blocks.put(new BlockPos(cx + x, y, cz + z), palette.state(part)));
		return blocks;
	}

	private BuildingSite(StoryLevel story, List<BlockPos> columns, Map<BlockPos, BlockState> blocks, int bottom, int top, int margin, BlockPos door) {
		this.story = story;
		this.columns.addAll(columns);
		this.top = top;
		this.margin = margin;
		this.door = door.atY(story.dry().at(door.getX(), door.getZ()) + 1);
		low = new BlockPos(columns.stream().mapToInt(BlockPos::getX).min().orElse(0), bottom, columns.stream().mapToInt(BlockPos::getZ).min().orElse(0));
		high = new BlockPos(columns.stream().mapToInt(BlockPos::getX).max().orElse(0), top, columns.stream().mapToInt(BlockPos::getZ).max().orElse(0));
		// First the ground is cleared, from the top down.
		for (int y = top; y >= bottom; y--) {
			for (BlockPos column : columns) {
				if (y > story.ground().at(column.getX(), column.getZ()) || margin > 0) steps.add(new Step(Map.of(column.atY(y), AIR)));
			}
		}
		// Cellars are dug from above.
		blocks.entrySet().stream().filter(b -> b.getValue().isAir() && b.getKey().getY() < bottom).map(Map.Entry::getKey).sorted(Comparator.comparingInt((BlockPos p) -> -p.getY()).thenComparingLong(BlockPos::asLong))
			.forEach(pos -> steps.add(new Step(Map.of(pos, AIR))));
		firstBlock = steps.size();
		// Then walls rise, and what hangs on them comes last.
		Comparator<BlockPos> upwards = Comparator.comparingInt((BlockPos p) -> p.getY()).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getX);
		Map<BlockPos, BlockState> solid = new TreeMap<>(upwards), fittings = new TreeMap<>(upwards);
		blocks.forEach((pos, state) -> {
			if (!state.isAir()) (Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) ? solid : fittings).put(pos, state);
		});
		solid.forEach((pos, state) -> steps.add(new Step(Map.of(pos, state))));
		for (Predicate<BlockState> pair : List.<Predicate<BlockState>>of(s -> s.getBlock() instanceof DoorBlock, s -> s.getBlock() instanceof BedBlock)) {
			Map<BlockPos, BlockState> both = new HashMap<>();
			fittings.forEach((pos, state) -> {
				if (pair.test(state)) both.put(pos, state);
			});
			both.keySet().forEach(fittings::remove);
			if (!both.isEmpty()) steps.add(new Step(both));
		}
		fittings.forEach((pos, state) -> steps.add(new Step(Map.of(pos, state))));
	}

	int length() { return steps.size(); }

	/** How many blocks each builder sets in a second. More for a large house, so that a village does not wait for days until it stands. */
	int pace() { return 1 + (length() - firstBlock) / 500; }

	/** How much there is to do until its walls stand halfway. */
	int halfway(ServerLevel level) {
		return (int) IntStream.range(0, (firstBlock + steps.size()) / 2).filter(i -> isOpen(level, i)).count();
	}

	/** In front of it, where people can stand. */
	BlockPos door() { return door; }

	BlockPos middle() { return new BlockPos((low.getX() + high.getX()) / 2, low.getY(), (low.getZ() + high.getZ()) / 2); }

	boolean isLoaded(ServerLevel level) {
		return level.hasChunksAt(low.getX() - MARGIN, low.getZ() - MARGIN, high.getX() + MARGIN, high.getZ() + MARGIN);
	}

	// --- May they build here? ----------------------------------------------------------------------------------------

	/** Where {@link #judge} found something. Nothing if it was only too steep. */
	Optional<BlockPos> obstacle() { return Optional.ofNullable(obstacle); }

	/** Call it before the first step. */
	Ground judge(ServerLevel level, StoryLevel.PlacedSite place) { return judge(level, place, true); }

	/** @param built false for a camp, whose tents count as standing from the first day */
	Ground judge(ServerLevel level, StoryLevel.PlacedSite place, boolean built) {
		if (columns.isEmpty()) return Ground.TAKEN;
		if (!isLoaded(level)) return Ground.UNKNOWN;
		int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
		for (int x = low.getX() - margin; x <= high.getX() + margin; x++) {
			for (int z = low.getZ() - margin; z <= high.getZ() + margin; z++) {
				int surface = story.ground().at(x, z);
				lowest = Math.min(lowest, surface);
				highest = Math.max(highest, surface);
				obstacle = new BlockPos(x, surface, z);
				if (margin > 0 && story.dry().at(x, z) > surface || !isAsNatureMadeIt(level, x, z, surface)) return Ground.TAKEN;
				if (built && (story.isBuilt(new BlockPos(x, surface, z)) || story.isBuilt(new BlockPos(x, surface + 1, z)))) return Ground.TAKEN;
				int atX = x, atZ = z;
				if (story.places().stream().anyMatch(p -> p.site().id() != place.site().id() && p.contains(atX, atZ))) return Ground.TAKEN;
			}
		}
		obstacle = null;
		return margin > 0 && highest - lowest > (columns.size() < LARGE ? STEEPEST : STEEPEST_LARGE) ? Ground.TAKEN : Ground.FREE;
	}

	private boolean isAt(BlockPos pos) {
		obstacle = pos.immutable();
		return false;
	}

	/** Remembers the block if it is not. */
	private boolean isAsNatureMadeIt(ServerLevel level, int x, int z, int surface) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = surface - 1; y <= top; y++) {
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (ordered) {
				if (!state.isAir() && (y > surface || state.hasBlockEntity()) && !mayReplace(level, pos, AIR) || EverydaySkills.isWorked(level, pos)) return isAt(pos);
				// A hut can be made of dirt, too.
				boolean piled = y > surface + 1 && state.isCollisionShapeFullBlock(level, pos) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !WILD.contains(state.getBlock())
					&& !state.is(Blocks.MUSHROOM_STEM) && !state.is(Blocks.RED_MUSHROOM_BLOCK) && !state.is(Blocks.BROWN_MUSHROOM_BLOCK);
				if (piled) return isAt(pos);
				continue;
			}
			boolean full = state.isCollisionShapeFullBlock(level, pos);
			if (y <= surface) {
				if (Commons.PAVING.contains(state.getBlock()) && story.isStreet(pos, 0)) continue;
				if (!full || !Groundwork.isNatural(level, pos, state) || EverydaySkills.isWorked(level, pos)) return isAt(pos);
				// A hut can be made of dirt, too.
				boolean piled = y > surface + 1 && state.isCollisionShapeFullBlock(level, pos) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !WILD.contains(state.getBlock())
					&& !state.is(Blocks.MUSHROOM_STEM) && !state.is(Blocks.RED_MUSHROOM_BLOCK) && !state.is(Blocks.BROWN_MUSHROOM_BLOCK);
				if (piled) return isAt(pos);
				continue;
			}
			if (state.isAir()) continue;
			if (!Groundwork.isNatural(level, pos, state)) return isAt(pos);
			// Earth that is higher than the land was made did not get there by itself.
			boolean grown = !full || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Blocks.MUSHROOM_STEM)
				|| state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK);
			if (!grown) return isAt(pos);
		}
		return true;
	}

	// --- Building ----------------------------------------------------------------------------------------------------

	/** True if this step still has something to do. */
	boolean isOpen(ServerLevel level, int step) {
		return steps.get(step).blocks().entrySet().stream().anyMatch(b -> !level.getBlockState(b.getKey()).equals(b.getValue()) && mayReplace(level, b.getKey(), b.getValue()));
	}

	BlockPos at(int step) { return steps.get(step).blocks().keySet().iterator().next(); }

	/** What is put down in this step. Air if something is taken away. */
	BlockState result(int step) { return steps.get(step).blocks().values().iterator().next(); }

	/** Whoever stands where a block is to go. */
	List<LivingEntity> inTheWay(ServerLevel level, int step) {
		if (result(step).isAir()) return List.of();
		List<LivingEntity> there = new ArrayList<>();
		steps.get(step).blocks().keySet().forEach(pos -> there.addAll(level.getEntitiesOfClass(LivingEntity.class, new AABB(pos))));
		return there;
	}

	void perform(ServerLevel level, int step) {
		steps.get(step).blocks().forEach((pos, state) -> {
			BlockState now = level.getBlockState(pos);
			if (now.equals(state) || !mayReplace(level, pos, state)) return;
			if (now.is(BlockTags.LOGS)) fell(level, pos);
			level.setBlock(pos, state, state.isAir() ? Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS : QUIETLY);
		});
	}

	/** What somebody put there in the meantime stays. */
	private boolean mayReplace(ServerLevel level, BlockPos pos, BlockState next) {
		BlockState now = level.getBlockState(pos);
		if (now.isAir()) return true;
		// Fallen trees have no leaves that would tell them from a cabin, but nobody put them there.
		if (ordered && (WILD.contains(now.getBlock()) || now.is(BlockTags.LEAVES) || now.is(BlockTags.OVERWORLD_NATURAL_LOGS)) && !EverydaySkills.isWorked(level, pos)) return true;
		if (now.hasBlockEntity() || next.isAir() && !now.getFluidState().isEmpty()) return false;
		return now.canBeReplaced() || Groundwork.isNatural(level, pos, now) && !EverydaySkills.isWorked(level, pos);
	}

	/** Takes down the whole tree. Its leaves wither by themselves. */
	private static void fell(ServerLevel level, BlockPos trunk) {
		Set<BlockPos> tree = new HashSet<>(Set.of(trunk));
		Deque<BlockPos> open = new ArrayDeque<>(tree);
		while (!open.isEmpty() && tree.size() < LARGEST_TREE) {
			BlockPos log = open.pop();
			for (BlockPos near : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
				if (Math.max(Math.abs(near.getX() - trunk.getX()), Math.abs(near.getZ() - trunk.getZ())) > WIDEST_TREE) continue;
				if (level.getBlockState(near).is(BlockTags.LOGS) && !EverydaySkills.isWorked(level, near) && tree.add(near.immutable())) open.push(near.immutable());
			}
		}
		tree.forEach(log -> level.setBlock(log, AIR, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS));
	}
}
