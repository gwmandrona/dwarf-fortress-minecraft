package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The stones or the weapons in a trap, and who built it. */
final class TrapBlockEntity extends BlockEntity implements Container {
	/** Stones that fall, or weapons that strike together. */
	static final int ROOM = 5;

	private final NonNullList<ItemStack> items = NonNullList.withSize(ROOM, ItemStack.EMPTY);
	private UUID owner;
	private boolean jammed;
	private long restsUntil;

	TrapBlockEntity(BlockPos pos, BlockState state) {
		super(Machines.TRAP, pos, state);
	}

	/** Null if nobody knows. */
	UUID owner() {
		return owner;
	}

	void setOwner(UUID owner) {
		this.owner = owner;
		setChanged();
	}

	boolean isJammed() {
		return jammed;
	}

	void setJammed(boolean jammed) {
		this.jammed = jammed;
		setChanged();
	}

	boolean isReady(ServerLevel level) {
		return !jammed && !isEmpty() && level.getGameTime() >= restsUntil;
	}

	void rest(ServerLevel level, int ticks) {
		restsUntil = level.getGameTime() + ticks;
		setChanged();
	}

	List<ItemStack> loaded() {
		return items.stream().filter(stack -> !stack.isEmpty()).toList();
	}

	/** False if it is full. */
	boolean load(ItemStack one) {
		for (int slot = 0; slot < ROOM; slot++) {
			if (!items.get(slot).isEmpty()) continue;
			setItem(slot, one);
			return true;
		}
		return false;
	}

	/** The last one that was put in, or nothing. */
	ItemStack unload() {
		for (int slot = ROOM - 1; slot >= 0; slot--) {
			if (!items.get(slot).isEmpty()) return removeItemNoUpdate(slot);
		}
		return ItemStack.EMPTY;
	}

	/** Shows whether there is something in it. */
	private void show() {
		setChanged();
		if (level == null || level.isClientSide() || !(getBlockState().getBlock() instanceof TrapBlock)) return;
		BlockState now = getBlockState().setValue(TrapBlock.LOADED, !isEmpty());
		if (now != getBlockState()) level.setBlockAndUpdate(worldPosition, now);
	}

	@Override
	public int getContainerSize() {
		return ROOM;
	}

	@Override
	public boolean isEmpty() {
		return items.stream().allMatch(ItemStack::isEmpty);
	}

	@Override
	public ItemStack getItem(int slot) {
		return items.get(slot);
	}

	@Override
	public ItemStack removeItem(int slot, int count) {
		ItemStack taken = ContainerHelper.removeItem(items, slot, count);
		show();
		return taken;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack taken = ContainerHelper.takeItem(items, slot);
		show();
		return taken;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		items.set(slot, stack);
		show();
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	/** Hoppers may fill it, but not empty it. */
	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return items.get(slot).isEmpty() && getBlockState().getBlock() instanceof TrapBlock trap && trap.accepts(stack);
	}

	@Override
	public boolean canTakeItem(Container into, int slot, ItemStack stack) {
		return false;
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void clearContent() {
		items.clear();
		show();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items.clear();
		ContainerHelper.loadAllItems(input, items);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
		jammed = input.read("jammed", Codec.BOOL).orElse(false);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, items);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
		output.store("jammed", Codec.BOOL, jammed);
	}
}
