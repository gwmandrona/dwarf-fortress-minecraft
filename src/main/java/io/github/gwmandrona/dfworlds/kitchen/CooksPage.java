package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A page out of somebody's cookbook. Whoever reads it knows the recipe. */
public final class CooksPage extends Item {
	public static final DataComponentType<Recipe> TYPE = DataComponentType.<Recipe>builder().persistent(Codecs.RECIPE).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Codecs.RECIPE)).build();

	private static final int TRIES = 40;

	CooksPage(Item.Properties properties) { super(properties); }

	public static ItemStack of(Recipe recipe) {
		ItemStack page = new ItemStack(Cookery.PAGE);
		page.set(TYPE, recipe);
		return page;
	}

	/** Half of them come from some town of this world, and half are known to a whole people. */
	public static ItemStack create(ServerLevel level, RandomGenerator random) { return of(any(level, random)); }

	/** One that this player does not know yet, as long as there is any. */
	public static ItemStack create(ServerPlayer reader, RandomGenerator random) {
		Recipe recipe = any(reader.level(), random);
		for (int i = 0; i < TRIES && Cookbook.knows(reader, recipe); i++) recipe = any(reader.level(), random);
		return of(recipe);
	}

	static Recipe any(ServerLevel level, RandomGenerator random) {
		StoryLevel story = Cookery.storyOf(level);
		if (story == null || story.places().isEmpty() || random.nextBoolean()) return Recipe.KNOWN.get(random.nextInt(Recipe.KNOWN.size()));
		StoryLevel.PlacedSite place = story.places().get(random.nextInt(story.places().size()));
		return Cookery.dishOf(level, place, Goods.peopleOf(story.history(), place.site()));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Recipe recipe = stack.get(TYPE);
		if (recipe == null) return;
		List<Component> all = new ArrayList<>();
		MealItem.wrap(recipe.title(), ChatFormatting.GOLD, all);
		MealItem.wrap(Cookbook.needs(recipe), ChatFormatting.GRAY, all);
		MealItem.wrap(recipe.note(), ChatFormatting.DARK_GRAY, all);
		all.forEach(lines);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		Recipe recipe = player.getItemInHand(hand).get(TYPE);
		if (recipe == null) return InteractionResult.PASS;
		if (player instanceof ServerPlayer reader) {
			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
			if (!Cookbook.learn(reader, recipe, "Written in your cookbook")) reader.sendOverlayMessage(Component.literal("You know this one already."));
		}
		return InteractionResult.SUCCESS;
	}
}
