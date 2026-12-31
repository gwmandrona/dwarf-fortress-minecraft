package io.github.gwmandrona.dfworlds.hunt;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Something out of a beast. Most can be bound to a weapon or a piece of armor with sinew. */
public final class PartItem extends Item {
	private final Part part;

	PartItem(Part part, Properties properties) {
		super(properties);
		this.part = part;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		if (part.gear() == Part.Gear.NONE) return;
		lines.accept(Component.literal("On " + switch (part.gear()) {
			case WEAPON -> "a weapon";
			case BOW -> "a bow or crossbow";
			default -> "armor";
		} + ":").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.literal(" " + part.effect()).withStyle(ChatFormatting.GOLD));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (part.gear() == Part.Gear.NONE) return InteractionResult.PASS;
		ItemStack gear = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
		if (gear.isEmpty()) return InteractionResult.PASS;
		String problem = bind(player.getItemInHand(hand), gear, player);
		if (!problem.isEmpty() && !level.isClientSide()) player.sendOverlayMessage(Component.literal(problem));
		return problem.isEmpty() ? InteractionResult.SUCCESS : InteractionResult.FAIL;
	}

	/** Also with a right click in the inventory, like an oil. */
	@Override
	public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
		if (action != ClickAction.SECONDARY || !Fittings.fits(part, slot.getItem()) || !slot.allowModification(player)) return false;
		if (bind(stack, slot.getItem(), player).isEmpty()) slot.setChanged();
		return true;
	}

	/** @return why it does not work, or an empty text */
	private String bind(ItemStack stack, ItemStack gear, Player player) {
		if (!Fittings.fits(part, gear)) return "That does not go together.";
		if (gear.has(Fitting.TYPE) && gear.get(Fitting.TYPE).part() == part) return "It has one already.";
		if (part == Part.SINEW) {
			if (stack.getCount() < 2 && !player.hasInfiniteMaterials()) return "You need two sinews.";
			stack.consume(2, player);
		} else {
			ItemStack sinew = ItemStack.EMPTY;
			for (int i = 0; i < player.getInventory().getContainerSize() && sinew.isEmpty(); i++) if (player.getInventory().getItem(i).is(Hunt.item(Part.SINEW))) sinew = player.getInventory().getItem(i);
			if (sinew.isEmpty() && !player.hasInfiniteMaterials()) return "You need a sinew to bind it.";
			sinew.consume(1, player);
			stack.consume(1, player);
		}
		gear.set(Fitting.TYPE, new Fitting(part));
		player.playSound(SoundEvents.LEAD_TIED, 1, 0.9F);
		return "";
	}
}
