package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What a pump is doing. Water never runs out, as everywhere in Minecraft. Lava does. */
final class PumpBlockEntity extends BlockEntity {
	/** As deep as the screw reaches. */
	static final int REACH = 16;
	private static final int STROKE = 10;
	/** Blocks of water in one stroke. Lava is thicker. */
	private static final int WATER_STROKE = 6;
	/** Ticks for which a pump that found nothing to do rests, because looking around takes time. */
	private static final int REST = 100;

	private PumpMode mode = PumpMode.STREAM;
	/** The lava that the pump lifted out, or empty. */
	private boolean holdsLava;
	/** What it pours in front of it at the moment. Null for nothing. */
	private FlowingFluid pours;
	private String news = "";

	/** Places to fill, the lowest first, or to empty. Worked out again once it is empty. */
	private final Deque<Spot> plan = new ArrayDeque<>();
	private long restsUntil;

	PumpBlockEntity(BlockPos pos, BlockState state) {
		super(Machines.PUMP_ENTITY, pos, state);
	}

	PumpMode mode() {
		return mode;
	}

	/** How it goes, in a sentence. */
	String news() {
		return news;
	}

	void change(ServerLevel level, PumpMode mode) {
		stop(level);
		this.mode = mode;
		plan.clear();
		restsUntil = 0;
		news = "";
		setChanged();
	}

	void tick(ServerLevel level, BlockState state) {
		boolean turning = state.getValue(PowerPart.TURNING);
		if (!turning && pours == null) {
			if (level.getGameTime() % 20 == 0) screw(level, false);
			return;
		}
		if (!turning) {
			stop(level);
			return;
		}
		// Not all pumps in the same tick.
		if ((level.getGameTime() + worldPosition.asLong()) % STROKE != 0) return;
		BlockPos end = screw(level, true);
		if (level.getGameTime() < restsUntil) return;
		FluidState below = level.getFluidState(end);
		BlockPos front = worldPosition.relative(state.getValue(PumpBlock.FACING));
		switch (mode) {
			case STREAM -> stream(level, end, below, front);
			case FILL -> fill(level, end, below, front);
			case DRAIN -> drain(level, end, below);
		}
	}

	/** Lets the screw down until it touches something, and gives the place below its end. */
	private BlockPos screw(ServerLevel level, boolean turning) {
		BlockPos.MutableBlockPos at = worldPosition.mutable();
		boolean added = false;
		for (int i = 0; i < REACH; i++) {
			at.move(0, -1, 0);
			if (level.isOutsideBuildHeight(at)) return at.immutable();
			BlockState there = level.getBlockState(at);
			if (there.is(Machines.SCREW)) {
				if (there.getValue(PowerPart.TURNING) != turning) level.setBlock(at, there.setValue(PowerPart.TURNING, turning), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				continue;
			}
			// One at a time, so that one can watch it go down.
			if (added || !there.getFluidState().isEmpty() || !there.canBeReplaced()) return at.immutable();
			level.setBlockAndUpdate(at, Machines.SCREW.defaultBlockState().setValue(PowerPart.TURNING, turning));
			added = true;
		}
		return at.below().immutable();
	}

	private void rest(ServerLevel level, String news) {
		this.news = news;
		restsUntil = level.getGameTime() + REST;
		plan.clear();
	}

	private static BlockPos at(Spot spot) {
		return new BlockPos(spot.x(), spot.y(), spot.z());
	}

	private static Spot spot(BlockPos pos) {
		return new Spot(pos.getX(), pos.getY(), pos.getZ());
	}

	/** Water or lava at rest, or null. */
	private static FlowingFluid kind(FluidState state) {
		return state.isSourceOfType(Fluids.WATER) ? Fluids.WATER : state.isSourceOfType(Fluids.LAVA) ? Fluids.LAVA : null;
	}

	private static Basin.Cell look(ServerLevel level, Spot spot, Fluid kind) {
		BlockPos pos = at(spot);
		// The end of the land that is there counts as open, so nothing is poured out over it.
		if (level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null || level.isOutsideBuildHeight(pos)) return Basin.Cell.OPEN;
		BlockState state = level.getBlockState(pos);
		FluidState fluid = state.getFluidState();
		if (fluid.isSourceOfType(kind)) return Basin.Cell.FULL;
		if (!fluid.isEmpty()) return fluid.is(kind) ? Basin.Cell.OPEN : Basin.Cell.WALL;
		return state.canBeReplaced() ? Basin.Cell.OPEN : Basin.Cell.WALL;
	}

	private static boolean isOpen(ServerLevel level, BlockPos pos, Fluid kind) {
		return level.isLoaded(pos) && !level.isOutsideBuildHeight(pos) && look(level, spot(pos), kind) == Basin.Cell.OPEN;
	}

	/** Takes one block of lava out of the pool, from as high up as it can. False if there is none. */
	private static boolean takeLava(ServerLevel level, BlockPos end) {
		Basin.Extent pool = Basin.toDrain(spot(end), spot -> look(level, spot, Fluids.LAVA));
		// The lava seas of the deep have no end, so there it takes what is nearest.
		BlockPos from = pool.tooBig() ? end : pool.cells().isEmpty() ? null : at(pool.cells().get(Basin.layer(pool.cells()) - 1));
		if (from == null) return false;
		empty(level, from);
		return true;
	}

	private static void empty(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof LiquidBlock) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		else if (state.hasProperty(BlockStateProperties.WATERLOGGED)) level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.WATERLOGGED, false));
		// Plants that live only in water.
		else if (!state.getFluidState().isEmpty()) {
			level.destroyBlock(pos, true);
			if (level.getBlockState(pos).getBlock() instanceof LiquidBlock) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
	}

	private void pour(ServerLevel level, BlockPos pos, FlowingFluid kind) {
		BlockState there = level.getBlockState(pos);
		if (!there.isAir() && there.getFluidState().isEmpty()) level.destroyBlock(pos, true);
		level.setBlockAndUpdate(pos, kind.getSource().createLegacyBlock());
	}

	private void gurgle(ServerLevel level, FlowingFluid kind) {
		if (level.getGameTime() % 40 < STROKE) level.playSound(null, worldPosition, kind == Fluids.LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.4F, 0.6F);
	}

	private void stream(ServerLevel level, BlockPos end, FluidState below, BlockPos front) {
		FlowingFluid kind = kind(below);
		if (pours != null) {
			if (level.getFluidState(front).isSourceOfType(pours)) {
				gurgle(level, pours);
				return;
			}
			// Someone took it away, or built something there.
			if (pours == Fluids.LAVA) holdsLava = false;
			pours = null;
			setChanged();
		}
		if (kind == null && !holdsLava) {
			rest(level, "There is no water or lava within " + REACH + " blocks below it.");
			return;
		}
		if (kind == null) kind = Fluids.LAVA;
		if (kind == Fluids.WATER && holdsLava) {
			// It was put somewhere else in the meantime.
			holdsLava = false;
		}
		if (!isOpen(level, front, kind)) {
			rest(level, "Something is in the way in front of it.");
			return;
		}
		if (kind == Fluids.LAVA && !holdsLava && !takeLava(level, end)) return;
		holdsLava = kind == Fluids.LAVA;
		pours = kind;
		pour(level, front, kind);
		news = kind == Fluids.LAVA ? "Lava pours out." : "Water pours out.";
		setChanged();
	}

	/** Takes back what it poured, so that it flows off. */
	private void stop(ServerLevel level) {
		if (pours == null) return;
		BlockPos front = worldPosition.relative(getBlockState().getValue(PumpBlock.FACING));
		if (level.getFluidState(front).isSourceOfType(pours)) empty(level, front);
		else if (pours == Fluids.LAVA) holdsLava = false;
		pours = null;
		setChanged();
	}

	private void fill(ServerLevel level, BlockPos end, FluidState below, BlockPos front) {
		FlowingFluid kind = kind(below);
		if (kind == null && holdsLava) kind = Fluids.LAVA;
		if (kind == null) {
			rest(level, "There is no water or lava within " + REACH + " blocks below it.");
			return;
		}
		Fluid what = kind;
		if (plan.isEmpty()) {
			Basin.Extent basin = Basin.toFill(spot(front), spot -> look(level, spot, what));
			if (basin.tooBig()) {
				rest(level, "What is in front has no walls around it, or is too big to fill.");
				return;
			}
			if (basin.cells().isEmpty()) {
				rest(level, "The basin is full.");
				return;
			}
			plan.addAll(basin.cells());
		}
		news = "Filling. " + plan.size() + " blocks are left.";
		int poured = 0;
		while (!plan.isEmpty() && poured < (kind == Fluids.LAVA ? 1 : WATER_STROKE)) {
			BlockPos pos = at(plan.peek());
			if (isOpen(level, pos, kind)) {
				if (kind == Fluids.LAVA && !holdsLava && !takeLava(level, end)) {
					rest(level, "The lava below is used up.");
					return;
				}
				holdsLava = false;
				pour(level, pos, kind);
				poured++;
			}
			plan.remove();
		}
		setChanged();
		if (poured > 0) gurgle(level, kind);
	}

	/** A whole layer at once, or the water would fill the gaps again. */
	private void drain(ServerLevel level, BlockPos end, FluidState below) {
		FlowingFluid kind = kind(below);
		if (kind == null) {
			rest(level, below.isEmpty() ? "There is nothing left to drain." : "What is left flows off.");
			return;
		}
		Basin.Extent pool = Basin.toDrain(spot(end), spot -> look(level, spot, kind));
		if (pool.tooBig()) {
			rest(level, "There is more below than anyone could drain.");
			return;
		}
		List<Spot> layer = pool.cells().subList(0, Basin.layer(pool.cells()));
		for (Spot spot : layer) {
			BlockPos pos = at(spot);
			if (level.getBlockState(pos).getBlock() instanceof LiquidBlock) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			else empty(level, pos);
		}
		for (Spot spot : layer) level.updateNeighborsAt(at(spot), Blocks.WATER);
		news = "Draining. " + (pool.cells().size() - layer.size()) + " blocks are left.";
		gurgle(level, kind);
		// The next layer takes longer, the wider it is.
		restsUntil = level.getGameTime() + Math.max(STROKE, layer.size() / 2);
	}

	/** Whoever breaks a pump does not keep its water. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level instanceof ServerLevel land) stop(land);
		super.preRemoveSideEffects(pos, state);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		mode = input.read("mode", Codec.STRING).map(PumpMode::valueOf).orElse(PumpMode.STREAM);
		holdsLava = input.read("holds_lava", Codec.BOOL).orElse(false);
		pours = switch (input.read("pours", Codec.STRING).orElse("")) {
			case "water" -> Fluids.WATER;
			case "lava" -> Fluids.LAVA;
			default -> null;
		};
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("mode", Codec.STRING, mode.name());
		output.store("holds_lava", Codec.BOOL, holdsLava);
		output.store("pours", Codec.STRING, pours == null ? "" : pours == Fluids.LAVA ? "lava" : "water");
	}
}
