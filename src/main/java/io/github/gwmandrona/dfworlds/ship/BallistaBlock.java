package io.github.gwmandrona.dfworlds.ship;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Shoots a bolt where its gunner looks, on a ship as well as on a wall. Winding it up again takes a while. */
public final class BallistaBlock extends HorizontalDirectionalBlock {
	static final BooleanProperty WOUND = BooleanProperty.create("wound");
	static final int WIND_TICKS = 60;
	/** How far it turns to either side. */
	private static final double ARC = 65;
	private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

	BallistaBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(WOUND, true));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, WOUND); }

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); }

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server && player instanceof ServerPlayer gunner
			&& fire(server, gunner, state, Vec3.atCenterOf(pos), Vec3.atLowerCornerOf(state.getValue(FACING).getUnitVec3i()))) {
			level.setBlockAndUpdate(pos, state.setValue(WOUND, false));
			level.scheduleTick(pos, this, WIND_TICKS);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		level.setBlockAndUpdate(pos, state.setValue(WOUND, true));
		level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 1, 0.6F);
	}

	/** Shoots with a bolt from the player's bag. @param ahead where it points, in the world */
	static boolean fire(ServerLevel level, ServerPlayer gunner, BlockState state, Vec3 at, Vec3 ahead) {
		if (!state.getValue(WOUND)) {
			gunner.sendOverlayMessage(Component.literal("It is not wound up yet."));
			return false;
		}
		Vec3 look = gunner.getLookAngle();
		if (!covers(ahead, look)) {
			gunner.sendOverlayMessage(Component.literal("It does not turn that far."));
			return false;
		}
		if (!gunner.hasInfiniteMaterials() && gunner.getInventory().clearOrCountMatchingItems(stack -> stack.is(ShipBlocks.BOLT), false, 1, gunner.inventoryMenu.getCraftSlots()) == 0) {
			gunner.sendOverlayMessage(Component.literal("You have no ballista bolts."));
			return false;
		}
		// Where the gunner looks and not beside it, though they stand behind it.
		Vec3 eye = gunner.getEyePosition(), aim = eye.add(look.scale(48)), from = at.add(0, 0.5, 0);
		Bolt.shoot(level, gunner, from, aim.subtract(from).normalize(), 0.3F);
		return true;
	}

	static boolean covers(Vec3 ahead, Vec3 way) {
		double turned = Math.toDegrees(Math.atan2(way.z, way.x) - Math.atan2(ahead.z, ahead.x));
		return Math.abs(net.minecraft.util.Mth.wrapDegrees(turned)) <= ARC;
	}
}
