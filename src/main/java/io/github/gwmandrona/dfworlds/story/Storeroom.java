package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Drinking;
import io.github.gwmandrona.dfworlds.fortress.Cell;
import io.github.gwmandrona.dfworlds.fortress.Room;
import io.github.gwmandrona.dfworlds.fortress.RoomUse;
import io.github.gwmandrona.dfworlds.fortress.Stock;
import io.github.gwmandrona.dfworlds.fortress.Work;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The chests and barrels that everyone in a fortress shares: those in its storerooms, and those beside its bell. */
final class Storeroom implements Stock {
	/** From the bell, where the provisions of a new place stand in the open. */
	private static final int NEAR = 3;

	/** Blocks that do something, or are worth more than a wall. */
	private static final Set<Block> NOT_FOR_WALLS = Set.of(Blocks.TNT, Blocks.CRAFTING_TABLE, Blocks.SMITHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.FLETCHING_TABLE, Blocks.LOOM,
		Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.EMERALD_BLOCK, Blocks.NETHERITE_BLOCK, Blocks.ANCIENT_DEBRIS, Blocks.REDSTONE_BLOCK, Blocks.PUMPKIN, Blocks.MELON,
		Blocks.NOTE_BLOCK, Blocks.OBSERVER, Blocks.TARGET, Blocks.SLIME_BLOCK, Blocks.MAGMA_BLOCK);

	private final List<Container> containers = new ArrayList<>();
	/** What the people there drink. Theirs is the only thing with a name of its own that anyone may touch. */
	private final ItemStack ale;

	private Storeroom(String race) {
		ale = Drinking.houseDrink(race);
	}

	static Storeroom of(ServerLevel level, Surveyor.Layout layout, BlockPos bell, String race) {
		Storeroom stores = new Storeroom(race);
		Set<BlockPos> places = new LinkedHashSet<>();
		for (Room room : layout.all(RoomUse.STORE)) room.all(Cell.CHEST).forEach(c -> places.add(new BlockPos(c.at().x(), c.at().y(), c.at().z())));
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-NEAR, -NEAR, -NEAR), bell.offset(NEAR, NEAR, NEAR))) places.add(pos.immutable());
		for (BlockPos pos : places) {
			if (level.isLoaded(pos) && (level.getBlockEntity(pos) instanceof ChestBlockEntity || level.getBlockEntity(pos) instanceof BarrelBlockEntity)) {
				stores.containers.add((Container) level.getBlockEntity(pos));
			}
		}
		return stores;
	}

	boolean isEmpty() {
		return containers.isEmpty();
	}

	private Predicate<ItemStack> kind(String item) {
		if (item.equals(Work.ALE)) return stack -> ItemStack.isSameItemSameComponents(stack, ale);
		var wanted = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(item));
		// Whatever has a name, a player has plans for. Enchanted things are for whoever fights.
		return stack -> stack.is(wanted) && !stack.has(DataComponents.CUSTOM_NAME) && !stack.isEnchanted();
	}

	@Override
	public int count(String item) {
		Predicate<ItemStack> kind = kind(item);
		int count = 0;
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty() && kind.test(stack)) count += stack.getCount();
			}
		}
		return count;
	}

	@Override
	public void take(String item, int count) {
		Predicate<ItemStack> kind = kind(item);
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize() && count > 0; slot++) {
				ItemStack stack = container.getItem(slot);
				if (stack.isEmpty() || !kind.test(stack)) continue;
				count -= container.removeItem(slot, count).getCount();
			}
			container.setChanged();
		}
	}

	@Override
	public int put(String item, int count) {
		ItemStack stack = item.equals(Work.ALE) ? ale.copy() : new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(item)));
		stack.setCount(count);
		return count - put(stack).getCount();
	}

	/** Gives what did not fit. */
	ItemStack put(ItemStack offered) {
		ItemStack left = offered.copy();
		// First where there is some already, then in empty slots.
		for (boolean empty : new boolean[] {false, true}) {
			for (Container container : containers) {
				for (int slot = 0; slot < container.getContainerSize() && !left.isEmpty(); slot++) {
					ItemStack there = container.getItem(slot);
					int most = Math.min(left.getMaxStackSize(), container.getMaxStackSize());
					if (empty && there.isEmpty()) {
						container.setItem(slot, left.split(most));
					} else if (!empty && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, left) && there.getCount() < most) {
						int more = Math.min(most - there.getCount(), left.getCount());
						there.grow(more);
						left.shrink(more);
						container.setChanged();
					}
				}
			}
		}
		return left;
	}

	/** Takes out the one thing of this kind that lasts longest. Empty if there is none. */
	ItemStack takeBest(Predicate<ItemStack> kind) {
		record Find(Container container, int slot, ItemStack stack) {
		}
		List<Find> finds = new ArrayList<>();
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty() && kind.test(stack)) finds.add(new Find(container, slot, stack));
			}
		}
		return finds.stream().max(Comparator.comparingInt(f -> f.stack().getMaxDamage())).map(f -> f.container().removeItem(f.slot(), 1)).orElse(ItemStack.EMPTY);
	}

	/** Raiders carry off a third of everything, and at least something. Gives how many things are gone. */
	int plunder() {
		int gone = 0;
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				int count = container.getItem(slot).getCount();
				if (count > 0) gone += container.removeItem(slot, (count + 2) / 3).getCount();
			}
			container.setChanged();
		}
		return gone;
	}

	/** Plain blocks that walls can be made of, and how many, the most first. */
	Map<String, Integer> blocks() {
		Map<String, Integer> counts = new HashMap<>();
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!(stack.getItem() instanceof BlockItem item)) continue;
				Identifier id = BuiltInRegistries.ITEM.getKey(item);
				if (isForWalls(item.getBlock()) && id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) && kind(id.getPath()).test(stack)) counts.merge(id.getPath(), stack.getCount(), Integer::sum);
			}
		}
		Map<String, Integer> sorted = new LinkedHashMap<>();
		counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())).forEach(e -> sorted.put(e.getKey(), e.getValue()));
		return sorted;
	}

	private static boolean isForWalls(Block block) {
		BlockState state = block.defaultBlockState();
		return state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.hasBlockEntity() && !(block instanceof FallingBlock)
			&& !state.is(BlockTags.LEAVES) && !state.is(BlockTags.ICE) && !state.is(BlockTags.ORES) && !NOT_FOR_WALLS.contains(block);
	}

	/** What lies here, the most first, such as "34 Bread". */
	List<String> describe(int most) {
		Map<String, Integer> counts = new HashMap<>();
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);
				if (!stack.isEmpty()) counts.merge(stack.getHoverName().getString(), stack.getCount(), Integer::sum);
			}
		}
		return counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
			.limit(most).map(e -> e.getValue() + " " + e.getKey()).toList();
	}
}
