package io.github.gwmandrona.dfworlds.kitchen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Something out of a cooking pot. */
public final class MealItem extends Item {
	private static final int LINE = 42;
	/** The time in the player's game, or a negative number as long as nobody plays. Set by the client. */
	public static LongSupplier time = () -> -1;

	MealItem(Item.Properties properties) { super(properties); }

	@Override
	public Component getName(ItemStack stack) { return Serving.in(stack).<Component>map(s -> Component.literal(s.dish().title())).orElseGet(() -> super.getName(stack)); }

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Serving.in(stack).ifPresent(serving -> describe(serving, time.getAsLong()).forEach(lines));
	}

	/** @param clock negative if nobody can tell how fresh it is */
	static List<Component> describe(Serving serving, long clock) {
		List<Component> all = new ArrayList<>();
		Dish dish = serving.dish();
		long now = clock < 0 ? (serving.cooked() + 2) * Freshness.QUARTER : clock;
		Freshness freshness = serving.freshness(now);
		all.add(Component.literal((clock < 0 ? "" : freshness.title() + ", ") + minutes(serving.seconds(now))).withStyle(freshness == Freshness.OLD ? ChatFormatting.GRAY : ChatFormatting.GOLD));
		boons(dish.boons(), all);
		all.add(Component.literal("Stays fresh for " + dish.style().days() + " days").withStyle(ChatFormatting.DARK_GRAY));
		if (!serving.cook().isEmpty()) all.add(Component.literal("Cooked by " + serving.cook()).withStyle(ChatFormatting.DARK_GRAY));
		return all;
	}

	static String minutes(int seconds) { return Math.max(1, Math.round(seconds / 60F)) + " minutes"; }

	static void boons(Map<Boon, Integer> boons, List<Component> to) {
		boons.forEach((boon, level) -> {
			to.add(Component.literal(boon.title(level)).withStyle(ChatFormatting.DARK_AQUA));
			wrap(boon.effect(level), ChatFormatting.BLUE, to);
		});
	}

	static void wrap(String text, ChatFormatting color, List<Component> to) {
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (line.length() + word.length() > LINE) {
				to.add(Component.literal(line.toString().strip()).withStyle(color));
				line.setLength(0);
			}
			line.append(word).append(' ');
		}
		to.add(Component.literal(line.toString().strip()).withStyle(color));
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
		Serving serving = Serving.in(stack).orElse(null);
		ItemStack left = super.finishUsingItem(stack, level, who);
		if (serving != null && level instanceof ServerLevel land) Boons.eat(land, who, serving);
		return left;
	}
}
