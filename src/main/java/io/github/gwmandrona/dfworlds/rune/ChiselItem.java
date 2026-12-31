package io.github.gwmandrona.dfworlds.rune;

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

/** Carves runes into what its owner holds in the other hand. With nothing there, it opens their notes. */
final class ChiselItem extends Item {
	ChiselItem(Properties properties) { super(properties); }

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer carver) Workbench.open(carver, null);
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.literal("Hold a weapon or armor in the other").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.literal("hand, or use it on a runestone.").withStyle(ChatFormatting.GRAY));
	}
}
