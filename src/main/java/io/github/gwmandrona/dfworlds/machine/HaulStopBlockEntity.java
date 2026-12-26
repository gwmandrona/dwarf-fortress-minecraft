package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Holds a cart, moves things between it and the chests, and sends it on. */
final class HaulStopBlockEntity extends BlockEntity {
	/** A handful at a time, about ten times as fast as a hopper. */
	private static final int PACE = 8, HANDFUL = 16;
	/** A cart that nothing was put into for so long leaves with what it has. */
	private static final int PATIENCE = 60;

	/** The only thing that is moved here, or empty for everything. */
	private ItemStack kind = ItemStack.EMPTY;
	/** The cart that stands here, or null. */
	private UUID cart;
	/** The cart that has just left, until it is out of the way. */
	private UUID sent;
	private Direction came = Direction.NORTH;
	private int idle;

	HaulStopBlockEntity(BlockPos pos, BlockState state) {
		super(Machines.HAUL_STOP_ENTITY, pos, state);
	}

	void setKind(ItemStack kind) {
		this.kind = kind;
		idle = 0;
		setChanged();
	}

	private boolean loads() {
		return getBlockState().getValue(HaulStopBlock.LOADS);
	}

	String describe() {
		String what = kind.isEmpty() ? "everything" : "only " + kind.getHoverName().getString();
		return loads() ? "Loads " + what + " from the chests beside it." : "Unloads " + what + " into the chests beside it.";
	}

	void tick(ServerLevel level, BlockState state) {
		AABB here = new AABB(worldPosition).deflate(0.1, 0, 0.1);
		List<AbstractMinecartContainer> carts = level.getEntitiesOfClass(AbstractMinecartContainer.class, here, c -> c.isAlive() && here.contains(c.position().add(0, 0.05, 0)));
		if (sent != null && carts.stream().noneMatch(c -> c.getUUID().equals(sent))) sent = null;
		AbstractMinecartContainer now = carts.stream().filter(c -> !c.getUUID().equals(sent)).findFirst().orElse(null);
		if (now == null) {
			cart = null;
			return;
		}
		if (!now.getUUID().equals(cart)) {
			cart = now.getUUID();
			idle = 0;
			Vec3 motion = now.getDeltaMovement();
			came = motion.horizontalDistance() < 0.01 ? ways(state)[0] : Direction.getApproximateNearest(motion.x, 0, motion.z);
			Hauling.end(now);
			level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.4F, 1.3F);
		}
		now.setDeltaMovement(Vec3.ZERO);
		now.setPos(worldPosition.getX() + 0.5, now.getY(), worldPosition.getZ() + 0.5);
		if (level.getGameTime() % PACE != 0) return;
		boolean moved = false;
		for (Container chest : chests(level)) {
			moved = loads() ? move(chest, now) : move(now, chest);
			if (moved) break;
		}
		idle = moved ? 0 : idle + PACE;
		if (moved) return;
		// A signal keeps it here.
		if (level.hasNeighborSignal(worldPosition)) return;
		boolean done = loads() ? isFull(now) || !now.isEmpty() && idle >= PATIENCE : !holdsAny(now);
		if (done) send(level, state, now);
	}

	/** The two ways a cart can leave, whatever is there. */
	private static Direction[] ways(BlockState state) {
		RailShape shape = state.getValue(HaulStopBlock.SHAPE);
		return shape == RailShape.EAST_WEST || shape == RailShape.ASCENDING_EAST || shape == RailShape.ASCENDING_WEST
			? new Direction[] {Direction.EAST, Direction.WEST} : new Direction[] {Direction.SOUTH, Direction.NORTH};
	}

	private boolean goesOn(ServerLevel level, Direction way) {
		BlockPos next = worldPosition.relative(way);
		return BaseRailBlock.isRail(level, next) || BaseRailBlock.isRail(level, next.above()) || BaseRailBlock.isRail(level, next.below());
	}

	/** Onwards if the track goes on, and otherwise back. */
	private void send(ServerLevel level, BlockState state, AbstractMinecart now) {
		Direction way = came.getAxis() == ways(state)[0].getAxis() ? came : ways(state)[0];
		if (!goesOn(level, way)) way = way.getOpposite();
		if (!goesOn(level, way)) return;
		sent = now.getUUID();
		cart = null;
		Hauling.begin(now, way);
		level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.4F, 1.3F);
		setChanged();
	}

	private List<Container> chests(ServerLevel level) {
		List<Container> chests = new ArrayList<>();
		for (Direction side : Direction.values()) {
			BlockPos at = worldPosition.relative(side);
			// Under the rails there is a block, and the chest may be under that one.
			if (side == Direction.UP || !(level.getBlockEntity(at) instanceof Container)) continue;
			Container chest = HopperBlockEntity.getContainerAt(level, at);
			if (chest != null) chests.add(chest);
		}
		return chests;
	}

	private boolean isWanted(ItemStack stack) {
		return !stack.isEmpty() && (kind.isEmpty() || ItemStack.isSameItem(kind, stack));
	}

	private boolean holdsAny(Container from) {
		for (int slot = 0; slot < from.getContainerSize(); slot++) {
			if (isWanted(from.getItem(slot))) return true;
		}
		return false;
	}

	private static boolean isFull(Container container) {
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.getCount() < Math.max(1, stack.getMaxStackSize())) return false;
		}
		return true;
	}

	private boolean move(Container from, Container to) {
		for (int slot = 0; slot < from.getContainerSize(); slot++) {
			ItemStack stack = from.getItem(slot);
			if (!isWanted(stack) || !from.canTakeItem(to, slot, stack)) continue;
			ItemStack handful = stack.copyWithCount(Math.min(HANDFUL, stack.getCount()));
			int left = HopperBlockEntity.addItem(from, to, handful.copy(), null).getCount();
			int moved = handful.getCount() - left;
			if (moved == 0) continue;
			from.removeItem(slot, moved);
			from.setChanged();
			return true;
		}
		return false;
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		kind = input.read("kind", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		sent = input.read("sent", UUIDUtil.CODEC).orElse(null);
		cart = input.read("cart", UUIDUtil.CODEC).orElse(null);
		came = input.read("came", Codec.STRING).map(Direction::byName).orElse(Direction.NORTH);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		if (!kind.isEmpty()) output.store("kind", ItemStack.CODEC, kind);
		output.storeNullable("sent", UUIDUtil.CODEC, sent);
		output.storeNullable("cart", UUIDUtil.CODEC, cart);
		output.store("came", Codec.STRING, came.getSerializedName());
	}
}
