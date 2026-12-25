package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.market.Ware;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a player sees of a shortage without asking anyone: a sign and a soup kitchen or an empty market stall in the square,
 * and gaps on the shelves. Like {@link Spoils}, it only goes where there is nothing, and only what the mod put there is taken away.
 */
final class Stalls {
	private static final String MORE = "+";
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	/** Blocks west of the middle of the square, clear of poles, fires and statues. */
	private static final int WEST = -5;
	/** A sign there that faces the square. */
	private static final int EAST = 12;

	private Stalls() {}

	static String lookOf(Ware ware, boolean plenty) { return ware.name() + (plenty ? MORE : ""); }

	/** Makes the town look like this, and gives what there is to remember about it. */
	static ScarcityData.Street change(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, ScarcityData.Street now, String look) {
		if (!now.look().isEmpty()) {
			for (Map.Entry<BlockPos, BlockState> block : new ArrayList<>(blocks(story, place, now.look()).entrySet()).reversed()) {
				if (level.getBlockState(block.getKey()).is(block.getValue().getBlock()) && !(level.getBlockEntity(block.getKey()) instanceof Container c && !c.isEmpty())) {
					level.setBlock(block.getKey(), Blocks.AIR.defaultBlockState(), QUIETLY);
				}
			}
		}
		restock(level, story, place, now.emptied());
		if (look.isEmpty()) return ScarcityData.Street.USUAL;
		blocks(story, place, look).forEach((pos, state) -> {
			BlockState there = level.getBlockState(pos);
			boolean stands = level.getBlockState(pos.below()).isSolid() || level.getBlockState(pos.below()).is(Blocks.CAMPFIRE);
			if (!there.canBeReplaced() || !there.getFluidState().isEmpty() || !stands) return;
			level.setBlock(pos, state, QUIETLY);
			if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) write(sign, look);
		});
		return new ScarcityData.Street(look, look.endsWith(MORE) ? Map.of() : empty(level, story, place, Ware.valueOf(look)));
	}

	/** In the order they have to be placed in. */
	private static Map<BlockPos, BlockState> blocks(StoryLevel story, StoryLevel.PlacedSite place, String look) {
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		BlockPos front = Spoils.ground(story, place, WEST, 0), left = Spoils.ground(story, place, WEST - 1, -1), right = Spoils.ground(story, place, WEST - 1, 1);
		blocks.put(front, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, EAST));
		BlockState bare = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.OPEN, true).setValue(BarrelBlock.FACING, Direction.UP);
		switch (look) {
			case "FOOD" -> {
				// Soup for everyone, as long as there is any.
				blocks.put(left, Blocks.CAMPFIRE.defaultBlockState());
				blocks.put(left.above(), Blocks.WATER_CAULDRON.defaultBlockState());
				blocks.put(right, bare);
			}
			case "METAL" -> {
				blocks.put(left, Blocks.DAMAGED_ANVIL.defaultBlockState());
				blocks.put(right, bare);
			}
			case "FOOD" + MORE -> {
				blocks.put(left, Blocks.HAY_BLOCK.defaultBlockState());
				blocks.put(left.above(), Blocks.HAY_BLOCK.defaultBlockState());
				blocks.put(right, Blocks.PUMPKIN.defaultBlockState());
				blocks.put(right.above(), Blocks.MELON.defaultBlockState());
			}
			default -> {
				blocks.put(left, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
				blocks.put(left.above(), Blocks.LANTERN.defaultBlockState());
				blocks.put(right, Blocks.TUFF.defaultBlockState());
			}
		}
		return blocks;
	}

	private static void write(SignBlockEntity sign, String look) {
		List<Component> lines = (switch (look) {
			case "FOOD" -> List.of("", "Food wanted!", "We pay well", "");
			case "METAL" -> List.of("", "Metal wanted!", "We pay well", "");
			case "FOOD" + MORE -> List.of("", "Good harvest!", "Food is cheap", "");
			default -> List.of("", "Rich vein!", "Metal is cheap", "");
		}).stream().<Component>map(Component::literal).toList();
		sign.setText(new SignText(lines, lines, DyeColor.BLACK, false), SignTextSlot.FRONT);
		sign.setWaxed(true);
	}

	/** Takes what is short out of the shops, except what players put there. */
	private static Map<BlockPos, Integer> empty(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Ware ware) {
		Map<BlockPos, Integer> emptied = new HashMap<>();
		forEachBarrel(level, story, place, (pos, barrel, goods) -> {
			int slots = 0;
			for (int i = 0; i < goods.size(); i++) {
				// Drinks have a name. There is always something to drink.
				if (!goods.get(i).name().isEmpty()) continue;
				ItemStack stack = Stores.item(goods.get(i));
				if (wareOf(stack) != ware || !ItemStack.matches(stack, barrel.getItem(i))) continue;
				barrel.setItem(i, ItemStack.EMPTY);
				slots |= 1 << i;
			}
			if (slots != 0) emptied.put(pos, slots);
		});
		return emptied;
	}

	private static void restock(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Map<BlockPos, Integer> emptied) {
		if (emptied.isEmpty()) return;
		forEachBarrel(level, story, place, (pos, barrel, goods) -> {
			int slots = emptied.getOrDefault(pos, 0);
			for (int i = 0; i < goods.size(); i++) {
				if ((slots & 1 << i) != 0 && barrel.getItem(i).isEmpty()) barrel.setItem(i, Stores.item(goods.get(i)));
			}
		});
	}

	@FunctionalInterface
	private interface Visitor {
		/** @param goods what {@link Stores} once put into the first slots */
		void visit(BlockPos pos, Container barrel, List<Goods.Stack> goods);
	}

	private static void forEachBarrel(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Visitor visitor) {
		String race = Goods.peopleOf(story.history(), place.site());
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			for (int[] at : Builder.barrels(placed.plot())) {
				BlockPos pos = placed.at(at[0], at[1], at[2]);
				if (level.getBlockEntity(pos) instanceof Container barrel) visitor.visit(pos, barrel, Goods.barrel(placed.plot().use(), race, pos.asLong()));
			}
		}
	}

	/** Null if a town can do without it. */
	static Ware wareOf(ItemStack stack) {
		return stack.isEmpty() ? null : Ware.of(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.has(DataComponents.FOOD)).orElse(null);
	}
}
