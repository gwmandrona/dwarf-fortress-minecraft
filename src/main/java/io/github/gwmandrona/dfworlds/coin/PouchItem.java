package io.github.gwmandrona.dfworlds.coin;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Using it empties it into the player's purse. */
final class PouchItem extends Item {
	PouchItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer owner) {
			ItemStack pouch = player.getItemInHand(hand);
			int copper = Mint.worth(pouch);
			player.setItemInHand(hand, ItemStack.EMPTY);
			Money.give(owner, copper);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.literal(Coins.words(Mint.worth(stack))).withStyle(ChatFormatting.GOLD));
		if (!stack.has(Mint.LOST)) {
			lines.accept(Component.literal("Use it to empty it into your purse").withStyle(ChatFormatting.GRAY));
		}
	}
}
