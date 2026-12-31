package io.github.gwmandrona.dfworlds.hunt;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** Food with a strong smell. Put on the ground, it draws beasts that eat such things. */
public final class BaitItem extends Item {
	private final Species.Diet diet;

	BaitItem(Species.Diet diet, Properties properties) {
		super(properties);
		this.diet = diet;
	}

	Species.Diet diet() { return diet; }

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (context.getLevel() instanceof ServerLevel level) {
			Vec3 at = context.getClickLocation();
			Baits.lay(level, at, context.getItemInHand().copyWithCount(1));
			level.playSound(null, context.getClickedPos(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.8F, 0.8F);
			context.getItemInHand().consume(1, context.getPlayer());
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.literal("Put it down, hide, and wait.").withStyle(ChatFormatting.GRAY));
	}
}
