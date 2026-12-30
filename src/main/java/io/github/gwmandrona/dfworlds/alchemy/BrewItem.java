package io.github.gwmandrona.dfworlds.alchemy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** Something out of an alembic. What it does is in its {@link Vial}. */
public final class BrewItem extends Item {
	private static final float THROW = 0.75F;
	private static final int LINE = 42;

	private final Form form;

	BrewItem(Form form, Item.Properties properties) {
		super(properties);
		this.form = form;
	}

	public static ItemStack stack(Vial vial, int count) {
		ItemStack stack = new ItemStack(Alchemy.item(vial.brew().form()), count);
		stack.set(Vial.TYPE, vial);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(vial.brew().color())));
		return stack;
	}

	@Override
	public Component getName(ItemStack stack) { return Vial.in(stack).<Component>map(v -> Component.literal(v.brew().title())).orElseGet(() -> super.getName(stack)); }

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Vial.in(stack).ifPresent(vial -> describe(vial).forEach(lines));
	}

	/** Everything that there is to say about it. */
	public static List<Component> describe(Vial vial) {
		Brew brew = vial.brew();
		boolean kind = brew.isKind();
		List<Component> all = new ArrayList<>();
		String time = vial.seconds() < 60 ? vial.seconds() + " s" : vial.seconds() / 60 + ":" + String.format("%02d", vial.seconds() % 60);
		all.add(Component.literal(brew.grade().title() + ", " + time + (vial.hits() > 0 ? ", " + vial.hits() + " hits" : "")).withStyle(ChatFormatting.DARK_AQUA));
		wrap(brew.virtue().effect(kind), kind ? ChatFormatting.BLUE : ChatFormatting.RED, all);
		brew.twin().ifPresent(twin -> wrap("Also " + twin.name(kind) + ": " + twin.effect(kind), kind ? ChatFormatting.BLUE : ChatFormatting.RED, all));
		brew.temper().filter(t -> t != Temper.TWOFOLD).ifPresent(t -> wrap(t.title() + ": " + t.effect(kind), ChatFormatting.GOLD, all));
		wrap(brew.form().use(), ChatFormatting.GRAY, all);
		return all;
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
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		Vial vial = Vial.in(stack).orElse(null);
		if (vial == null) return InteractionResult.PASS;
		if (form == Form.FLASK) {
			level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 0.5F, 0.6F);
			if (level instanceof ServerLevel land) Projectile.spawnProjectileFromRotation(ThrownFlask::new, land, stack, player, -20, THROW, 1);
			player.awardStat(Stats.ITEM_USED.get(this));
			player.getCooldowns().addCooldown(stack, 20);
			stack.consume(1, player);
			return InteractionResult.SUCCESS;
		}
		if (form == Form.OIL) {
			ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
			if (!canCarry(weapon)) {
				if (!level.isClientSide()) player.sendOverlayMessage(Component.literal("Hold a weapon in your other hand."));
				return InteractionResult.FAIL;
			}
			coat(stack, weapon, player);
			return InteractionResult.SUCCESS;
		}
		return super.use(level, player, hand);
	}

	/** Also with a right click in the inventory, like a dye on a bundle. */
	@Override
	public boolean overrideStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player) {
		if (form != Form.OIL || action != ClickAction.SECONDARY || !canCarry(slot.getItem()) || !slot.allowModification(player)) return false;
		coat(stack, slot.getItem(), player);
		slot.setChanged();
		return true;
	}

	/** True for what somebody hits or shoots with. */
	static boolean canCarry(ItemStack weapon) {
		return !weapon.isEmpty() && weapon.getMaxStackSize() == 1 && (weapon.has(DataComponents.WEAPON) || weapon.is(Items.BOW) || weapon.is(Items.CROSSBOW) || weapon.is(Items.TRIDENT));
	}

	private static void coat(ItemStack oil, ItemStack weapon, Player player) {
		Vial.in(oil).ifPresent(vial -> {
			weapon.set(Vial.COATING, vial);
			oil.consume(1, player);
			player.playSound(SoundEvents.HONEYCOMB_WAX_ON, 0.8F, 1.1F);
		});
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity who) {
		Vial.in(stack).filter(v -> level instanceof ServerLevel).ifPresent(vial -> Brewing.help(who, vial));
		return super.finishUsingItem(stack, level, who);
	}

	/** Rubs a salve on somebody else. @return false if this does not help them */
	static boolean rub(ServerPlayer player, InteractionHand hand, LivingEntity patient) {
		ItemStack stack = player.getItemInHand(hand);
		Vial vial = Vial.in(stack).filter(v -> v.brew().form() == Form.SALVE).orElse(null);
		if (vial == null || !Brewing.isHarmless(player, patient) || player.getCooldowns().isOnCooldown(stack)) return false;
		Brewing.help(patient, vial);
		player.level().playSound(null, patient.blockPosition(), SoundEvents.HONEYCOMB_WAX_ON, SoundSource.PLAYERS, 1, 0.9F);
		player.getCooldowns().addCooldown(stack, 20);
		stack.consume(1, player);
		return true;
	}
}
