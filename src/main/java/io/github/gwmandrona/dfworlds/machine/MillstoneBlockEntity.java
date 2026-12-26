package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** One stack to grind, and one of what came of it. */
final class MillstoneBlockEntity extends BlockEntity implements WorldlyContainer {
	private static final int IN = 0, OUT = 1;
	private static final int GRIND_TICKS = 50;
	private static final int[] TOP = {IN}, BOTTOM = {OUT}, SIDE = {IN, OUT};

	private final NonNullList<ItemStack> items = NonNullList.withSize(2, ItemStack.EMPTY);
	private int progress;

	MillstoneBlockEntity(BlockPos pos, BlockState state) {
		super(Machines.MILLSTONE_ENTITY, pos, state);
	}

	private static Grinding.Flour flourOf(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return stack.isEmpty() || !id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? null : Grinding.of(id.getPath());
	}

	static boolean canGrind(ItemStack stack) {
		return flourOf(stack) != null;
	}

	void tick(ServerLevel level, BlockState state) {
		if (!state.getValue(PowerPart.TURNING)) return;
		ItemStack in = items.get(IN);
		Grinding.Flour flour = flourOf(in);
		if (flour == null) {
			progress = 0;
			return;
		}
		ItemStack made = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(flour.item())), flour.count());
		ItemStack out = items.get(OUT);
		boolean fits = out.isEmpty() || ItemStack.isSameItemSameComponents(out, made) && out.getCount() + made.getCount() <= out.getMaxStackSize();
		if (!fits) return;
		if (progress % 10 == 0) {
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, in.getItem()), worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 3, 0.25, 0.05, 0.25, 0.02);
		}
		if (progress == 0) level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.25F, 0.6F);
		if (++progress < GRIND_TICKS) return;
		progress = 0;
		in.shrink(1);
		if (out.isEmpty()) items.set(OUT, made);
		else out.grow(made.getCount());
		setChanged();
	}

	/** Takes over all it can. False if there is something else in it. */
	boolean put(ItemStack stack) {
		ItemStack in = items.get(IN);
		if (in.isEmpty()) {
			items.set(IN, stack.split(stack.getMaxStackSize()));
		} else if (ItemStack.isSameItemSameComponents(in, stack)) {
			int more = Math.min(stack.getCount(), in.getMaxStackSize() - in.getCount());
			in.grow(more);
			stack.shrink(more);
		} else {
			return false;
		}
		setChanged();
		return true;
	}

	/** What is ready. If nothing is and the stone stands still, what was put in. */
	ItemStack takeAll() {
		int slot = !items.get(OUT).isEmpty() ? OUT : getBlockState().getValue(PowerPart.TURNING) ? -1 : IN;
		return slot < 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		return side == Direction.UP ? TOP : side == Direction.DOWN ? BOTTOM : SIDE;
	}

	@Override
	public boolean canPlaceItem(int slot, ItemStack stack) {
		return slot == IN && canGrind(stack);
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
		return canPlaceItem(slot, stack);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return slot == OUT;
	}

	@Override
	public int getContainerSize() {
		return items.size();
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
		setChanged();
		return taken;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		ItemStack taken = ContainerHelper.takeItem(items, slot);
		setChanged();
		return taken;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		items.set(slot, stack);
		setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return Container.stillValidBlockEntity(this, player);
	}

	@Override
	public void clearContent() {
		items.clear();
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		items.clear();
		ContainerHelper.loadAllItems(input, items);
		progress = input.read("progress", Codec.INT).orElse(0);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		ContainerHelper.saveAllItems(output, items);
		output.store("progress", Codec.INT, progress);
	}
}
