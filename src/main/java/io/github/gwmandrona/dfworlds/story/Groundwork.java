package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.fortress.Piece;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.fortress.Stock;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;

/** Turns the pieces of a {@link Plan} into blocks. It takes away only what is there by nature, and never what somebody built. */
final class Groundwork {
	/** Where a piece stands. */
	enum State {
		DONE, TODO,
		/** Something is in the way that settlers do not touch. */
		KEPT,
		/** The stores do not have what it takes. */
		LACKING
	}

	/** What the stores have for a plan. Counting it once is enough for one look at all of it. */
	record Supplies(boolean block, boolean step, boolean door, boolean torch, boolean log, boolean glass) {
		static Supplies of(Plan plan, Stock stores) {
			String material = plan.material();
			return new Supplies(!material.isEmpty() && stores.count(material) > 0,
				stores.count("cobblestone_stairs") > 0 || stores.count("cobblestone") > 0,
				doorFrom(stores).isPresent(), stores.count("torch") > 0, logFrom(plan, stores).isPresent(), glassFrom(stores).isPresent());
		}
	}

	private static final List<TagKey<Block>> GROUND = List.of(BlockTags.BASE_STONE_OVERWORLD, BlockTags.SUBSTRATE_OVERWORLD, BlockTags.SAND, BlockTags.ORES,
		BlockTags.BADLANDS_TERRACOTTA, BlockTags.SNOW, BlockTags.ICE);
	private static final Set<Block> MORE_GROUND = Set.of(Blocks.GRAVEL, Blocks.CLAY, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CALCITE, Blocks.BASALT, Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE, Blocks.MAGMA_BLOCK,
		Blocks.DRIPSTONE_BLOCK, Blocks.POINTED_DRIPSTONE, Blocks.MUSHROOM_STEM, Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM,
		Blocks.VINE, Blocks.GLOW_LICHEN, Blocks.SUGAR_CANE, Blocks.CACTUS, Blocks.MOSS_CARPET, Blocks.HANGING_ROOTS, Blocks.BAMBOO, Metals.TIN_ORE, Metals.DEEPSLATE_TIN_ORE);
	private static final List<String> WOODS = List.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "cherry", "mangrove");
	private static final int PLANKS_FOR_A_DOOR = 2;
	/** Of what comes out of the ground everywhere, settlers keep no more than this. The rest they clear away. */
	private static final int RUBBLE = 128;
	/** Pieces of wood that are looked at to find out whether something is a tree. */
	private static final int LARGEST_TREE = 256;

	private Groundwork() {
	}

	static BlockPos posOf(Spot spot) { return new BlockPos(spot.x(), spot.y(), spot.z()); }

	static Spot spotOf(BlockPos pos) { return new Spot(pos.getX(), pos.getY(), pos.getZ()); }

	static Direction directionOf(Side side) { return Direction.values()[side.ordinal()]; }

	static Side sideOf(Direction direction) { return Side.values()[direction.ordinal()]; }

	private static Block block(String id) { return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id)); }

	/** The kind of wood that a door can be of, and "" if there is a door already. */
	private static Optional<String> doorFrom(Stock stores) {
		for (String wood : WOODS) {
			if (stores.count(wood + "_door") > 0) return Optional.of(wood + "_door");
		}
		return WOODS.stream().map(wood -> wood + "_planks").filter(planks -> stores.count(planks) >= PLANKS_FOR_A_DOOR).findFirst();
	}

	/** The trunks for posts and beams: of the same wood as the walls, or else of any. */
	private static Optional<String> logFrom(Plan plan, Stock stores) {
		return Stream.concat(WOODS.stream().filter(wood -> plan.material().startsWith(wood + "_")), WOODS.stream()).map(wood -> wood + "_log")
			.filter(log -> stores.count(log) > 0).findFirst();
	}

	private static Optional<String> glassFrom(Stock stores) {
		return Stream.of("glass_pane", "glass").filter(glass -> stores.count(glass) > 0).findFirst();
	}

	/** The item that this piece is made of. */
	static String itemFor(Plan plan, Piece piece, Stock stores) {
		return switch (piece.part()) {
			case POST, BEAM -> logFrom(plan, stores).orElse(plan.material());
			case WINDOW -> glassFrom(stores).orElse(plan.material());
			default -> plan.material();
		};
	}

	/** What becomes of that item there. */
	static BlockState shape(Plan plan, Piece piece, String item) {
		BlockState whole = block(item).defaultBlockState();
		return switch (piece.part()) {
			case SLOPE -> cut(item, "_stairs").filter(b -> b instanceof StairBlock)
				.map(b -> b.defaultBlockState().setValue(StairBlock.FACING, directionOf(plan.upwards(piece.at())))).orElse(whole);
			case RIDGE -> cut(item, "_slab").map(Block::defaultBlockState).orElse(whole);
			case BEAM -> whole.trySetValue(BlockStateProperties.AXIS, directionOf(plan.upwards(piece.at())).getAxis());
			default -> whole;
		};
	}

	/** The stairs or slabs that masons and carpenters cut from this. */
	private static Optional<Block> cut(String item, String into) {
		return Stream.of(item, item.replaceFirst("_(planks|log|wood|stem|hyphae|block)$", ""), item.replaceFirst("s$", "")).map(name -> Identifier.withDefaultNamespace(name + into))
			.filter(BuiltInRegistries.BLOCK::containsKey).map(BuiltInRegistries.BLOCK::getValue).findFirst();
	}

	// --- What may be done --------------------------------------------------------------------------------------------

	static State judge(ServerLevel level, Plan plan, Piece piece, Supplies supplies) {
		BlockPos pos = posOf(piece.at());
		BlockState state = level.getBlockState(pos);
		return switch (piece.part()) {
			case EMPTY -> isOpen(state) ? State.DONE : canDig(level, pos, state) ? State.TODO : State.KEPT;
			case TREE -> isTrunk(level, pos, state) ? State.TODO : State.DONE;
			case BLOCK, SLOPE, RIDGE -> !isFree(state) ? State.DONE : supplies.block() ? State.TODO : State.LACKING;
			case POST, BEAM -> !isFree(state) ? State.DONE : supplies.log() || supplies.block() ? State.TODO : State.LACKING;
			case WINDOW -> !isFree(state) ? State.DONE : supplies.glass() || supplies.block() ? State.TODO : State.LACKING;
			// What was there makes way for something just as solid, so nothing falls or floods.
			case GROUND -> state.is(block(plan.material())) || !isFree(state) && !isNatural(level, pos, state) ? State.DONE : supplies.block() ? State.TODO : State.LACKING;
			case STEP -> state.getBlock() instanceof StairBlock ? State.DONE : !isFree(state) && !isNatural(level, pos, state) ? State.KEPT : supplies.step() ? State.TODO : State.LACKING;
			case DOOR -> {
				BlockPos above = pos.above();
				if (state.getBlock() instanceof DoorBlock) yield State.DONE;
				BlockState upper = level.getBlockState(above);
				boolean room = (isFree(state) || canDig(level, pos, state)) && (isFree(upper) || canDig(level, above, upper));
				yield !room || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) ? State.KEPT : supplies.door() ? State.TODO : State.LACKING;
			}
			case TORCH -> !isOpen(state) && canDig(level, pos, state) ? State.TODO
				// A house without a torch is a house all the same.
				: supplies.torch() && state.isAir() && torch(plan, piece).canSurvive(level, pos) ? State.TODO : State.DONE;
		};
	}

	private static boolean isOpen(BlockState state) { return state.isAir() || !state.getFluidState().isEmpty() && state.canBeReplaced(); }

	/** True if something can be put there as it is: air, water, and what grows. */
	private static boolean isFree(BlockState state) { return state.canBeReplaced() || isPlant(state); }

	private static boolean isPlant(BlockState state) {
		return state.is(BlockTags.FLOWERS) && !state.is(BlockTags.LEAVES) || state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM);
	}

	/** True for what lies or grows somewhere before anybody comes. */
	static boolean isNatural(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.is(BlockTags.LOGS)) return isTrunk(level, pos, state);
		if (state.is(BlockTags.LEAVES)) return !state.getValueOrElse(LeavesBlock.PERSISTENT, false);
		return state.canBeReplaced() || isPlant(state) || GROUND.stream().anyMatch(state::is) || Metals.isLateOre(state.getBlock()) || MORE_GROUND.contains(state.getBlock());
	}

	/** Part of a living tree, and not of a cabin: the wood it hangs together with has leaves that nobody put there. */
	static boolean isTrunk(ServerLevel level, BlockPos pos, BlockState state) {
		if (!state.is(BlockTags.OVERWORLD_NATURAL_LOGS)) return false;
		Set<BlockPos> seen = new HashSet<>(Set.of(pos));
		Deque<BlockPos> open = new ArrayDeque<>(seen);
		while (!open.isEmpty() && seen.size() < LARGEST_TREE) {
			BlockPos log = open.pop();
			for (BlockPos near : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
				BlockState there = level.getBlockState(near);
				if (there.is(BlockTags.LEAVES) && near.distManhattan(log) == 1 && !there.getValueOrElse(LeavesBlock.PERSISTENT, true)) return true;
				if (there.is(BlockTags.LOGS) && seen.add(near.immutable())) open.push(near.immutable());
			}
		}
		return false;
	}

	/** True if nothing that somebody built depends on this, and nothing would flow in. */
	private static boolean canDig(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !isNatural(level, pos, state)) return false;
		for (Direction side : Direction.values()) {
			BlockPos beside = pos.relative(side);
			BlockState there = level.getBlockState(beside);
			FluidState fluid = there.getFluidState();
			if (!fluid.isEmpty() && (side != Direction.DOWN || fluid.is(FluidTags.LAVA))) return false;
			if (there.isAir() || side == Direction.DOWN || isNatural(level, beside, there)) continue;
			// It would pop off, or fall down.
			if (there.getPistonPushReaction() == PushReaction.POPPED || there.is(BlockTags.ALL_SIGNS) || there.is(BlockTags.BEDS)
				|| side == Direction.UP && (there.getBlock() instanceof FallingBlock || !there.isCollisionShapeFullBlock(level, beside) && !(there.getBlock() instanceof StairBlock))) return false;
		}
		return true;
	}

	/** True while someone stands where a block is to go. */
	static boolean isObstructed(ServerLevel level, Piece piece) {
		if (!piece.part().places() || piece.part() == Piece.Part.TORCH) return false;
		AABB space = new AABB(posOf(piece.at()));
		return !level.getEntitiesOfClass(LivingEntity.class, piece.part() == Piece.Part.DOOR ? space.expandTowards(0, 1, 0) : space).isEmpty();
	}

	// --- Doing it ----------------------------------------------------------------------------------------------------

	/** True if someone digs there, and does not only put something down. */
	static boolean isDigging(ServerLevel level, Piece piece) {
		return !piece.part().isLaid() && !isFree(level.getBlockState(posOf(piece.at())));
	}

	/** Call it only for what is {@link State#TODO} at this moment. */
	static void perform(ServerLevel level, Plan plan, Piece piece, Storeroom stores, LivingEntity worker) {
		BlockPos pos = posOf(piece.at());
		switch (piece.part()) {
			case EMPTY, TREE -> dig(level, pos, stores, worker);
			case BLOCK, GROUND -> {
				if (piece.part() == Piece.Part.GROUND) keepDrops(level, pos, stores, worker);
				stores.take(plan.material(), 1);
				place(level, pos, block(plan.material()).defaultBlockState());
			}
			case POST, BEAM, WINDOW, SLOPE, RIDGE -> {
				String item = itemFor(plan, piece, stores);
				stores.take(item, 1);
				// Panes and the corners of roofs go by what is beside them.
				place(level, pos, Block.updateFromNeighbourShapes(shape(plan, piece, item), level, pos));
			}
			case STEP -> {
				keepDrops(level, pos, stores, worker);
				stores.take(stores.count("cobblestone_stairs") > 0 ? "cobblestone_stairs" : "cobblestone", 1);
				// Stairs face the way up.
				place(level, pos, Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, directionOf(plan.way().opposite())));
			}
			case DOOR -> {
				String from = doorFrom(stores).orElseThrow();
				boolean ready = from.endsWith("_door");
				stores.take(from, ready ? 1 : PLANKS_FOR_A_DOOR);
				for (BlockPos half : List.of(pos.above(), pos)) {
					if (!isFree(level.getBlockState(half))) dig(level, half, stores, worker);
				}
				BlockState door = block(ready ? from : from.replace("_planks", "_door")).defaultBlockState().setValue(DoorBlock.FACING, directionOf(plan.way().opposite()));
				// The upper half first and without a word to its neighbours, or it would fall off.
				level.setBlock(pos.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				place(level, pos, door);
			}
			case TORCH -> {
				if (!level.getBlockState(pos).isAir()) {
					dig(level, pos, stores, worker);
				} else {
					stores.take("torch", 1);
					place(level, pos, torch(plan, piece));
				}
			}
		}
	}

	private static BlockState torch(Plan plan, Piece piece) {
		return Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, directionOf(plan.wallBehind(piece.at()).opposite()));
	}

	private static void place(ServerLevel level, BlockPos pos, BlockState state) {
		level.setBlockAndUpdate(pos, state);
		state.getSounds(level).placeSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 0.8F, 0.9F));
	}

	private static void dig(ServerLevel level, BlockPos pos, Storeroom stores, LivingEntity worker) {
		keepDrops(level, pos, stores, worker);
		level.destroyBlock(pos, false, worker);
	}

	/** Puts what a block is worth into the stores. What does not fit stays where it was. */
	private static void keepDrops(ServerLevel level, BlockPos pos, Storeroom stores, LivingEntity worker) {
		BlockState state = level.getBlockState(pos);
		for (ItemStack drop : Block.getDrops(state, level, pos, null, worker, new ItemStack(Items.IRON_PICKAXE))) {
			if (drop.isEmpty() || isRubble(drop) && stores.count(BuiltInRegistries.ITEM.getKey(drop.getItem()).getPath()) >= RUBBLE) continue;
			ItemStack left = stores.put(drop);
			if (!left.isEmpty()) Block.popResource(level, pos, left);
		}
	}

	private static boolean isRubble(ItemStack drop) {
		if (!(drop.getItem() instanceof BlockItem item)) return false;
		BlockState state = item.getBlock().defaultBlockState();
		return state.is(Blocks.COBBLESTONE) || state.is(Blocks.COBBLED_DEEPSLATE) || GROUND.stream().anyMatch(state::is) || Metals.isLateOre(state.getBlock()) || MORE_GROUND.contains(state.getBlock());
	}
}
