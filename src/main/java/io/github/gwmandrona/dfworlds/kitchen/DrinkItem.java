package io.github.gwmandrona.dfworlds.kitchen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A bottle drawn from a cask. */
public final class DrinkItem extends Item {
	DrinkItem(Item.Properties properties) { super(properties); }

	@Override
	public Component getName(ItemStack stack) { return Pour.in(stack).<Component>map(p -> Component.literal(p.title())).orElseGet(() -> super.getName(stack)); }

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Pour pour = Pour.in(stack).orElse(null);
		if (pour == null) return;
		List<Component> all = new ArrayList<>();
		all.add(Component.literal(MealItem.minutes(pour.seconds()) + ", " + switch (pour.liquor().strength()) {
			case 1 -> "light";
			case 2 -> "strong";
			default -> "very strong";
		}).withStyle(ChatFormatting.GOLD));
		MealItem.boons(pour.boons(), all);
		if (!pour.label().isEmpty()) MealItem.wrap(pour.label(), ChatFormatting.DARK_GRAY, all);
		all.forEach(lines);
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
		Pour pour = Pour.in(stack).orElse(null);
		ItemStack left = super.finishUsingItem(stack, level, who);
		if (pour != null && level instanceof ServerLevel land) Boons.drink(land, who, pour);
		return left;
	}
}
