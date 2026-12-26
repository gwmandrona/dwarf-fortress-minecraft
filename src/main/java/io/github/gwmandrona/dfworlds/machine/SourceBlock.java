package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The hub of something that gives power. What is around it, the wheel or the sails, is only drawn, and needs room. */
abstract class SourceBlock extends BaseEntityBlock implements PowerPart {
	/** For a windmill, where its sails are. A wheel turns on the same axis. */
	static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final int LOOK_TICKS = 40;

	/** @param power 0 if {@code problem} says why there is none */
	record Yield(int power, String problem) {
	}

	SourceBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TURNING, false));
	}

	abstract Yield gain(ServerLevel level, BlockPos pos, BlockState state);

	@Override
	public final int power(ServerLevel level, BlockPos pos, BlockState state) {
		return gain(level, pos, state).power();
	}

	/** Whether something stands where the wheel or the sails should turn. */
	static boolean isFree(Level level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, TURNING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SourceBlockEntity(pos, state);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (oldState.is(this)) return;
		PowerTrain.disturb(level, pos);
		level.scheduleTick(pos, this, LOOK_TICKS);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		PowerTrain.update(level, pos);
		level.scheduleTick(pos, this, LOOK_TICKS);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		PowerTrain.disturb(level, pos);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel land) {
			String problem = gain(land, pos, state).problem();
			if (problem.isEmpty()) PowerTrain.explain(land, pos, player);
			else player.sendOverlayMessage(Component.literal(problem));
		}
		return InteractionResult.SUCCESS;
	}
}
