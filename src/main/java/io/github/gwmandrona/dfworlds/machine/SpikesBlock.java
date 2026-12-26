package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Spikes that a signal pushes up out of the floor. Each time they come up, they stab whoever stands there. */
final class SpikesBlock extends Block {
	static final BooleanProperty POWERED = BlockStateProperties.POWERED;
	private static final VoxelShape PLATE = Block.column(16, 0, 2);
	private static final float STAB = 9, SCRATCH = 2;
	private static final Vec3 STUCK = new Vec3(0.35, 0.8, 0.35);

	SpikesBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return PLATE;
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean movedByPiston) {
		if (!(level instanceof ServerLevel land)) return;
		boolean up = land.hasNeighborSignal(pos);
		if (up == state.getValue(POWERED)) return;
		land.setBlock(pos, state.setValue(POWERED, up), Block.UPDATE_CLIENTS);
		land.playSound(null, pos, up ? SoundEvents.TRIDENT_HIT_GROUND : SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.BLOCKS, 0.8F, 0.8F);
		if (!up) return;
		for (LivingEntity victim : land.getEntitiesOfClass(LivingEntity.class, new AABB(pos))) {
			if (Foes.isFoe(victim, null)) Foes.harm(land, victim, STAB, null);
		}
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (!(level instanceof ServerLevel land) || !state.getValue(POWERED) || !(entity instanceof LivingEntity walker) || !Foes.isFoe(walker, null)) return;
		walker.makeStuckInBlock(state, STUCK);
		if (land.getGameTime() % 20 == 0) Foes.harm(land, walker, SCRATCH, null);
	}
}
