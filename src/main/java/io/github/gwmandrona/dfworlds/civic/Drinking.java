package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What a drink does. Nobody ever has to have one. */
public final class Drinking {
	private static final int SECOND = 20;
	private static final AttachmentType<Tipsiness> TIPSINESS =
		AttachmentRegistry.create(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "tipsiness"));

	private Drinking() {
	}

	/** Loads the class, which registers its data. */
	static void init() {
	}

	static ItemStack pour(Drink drink) {
		ItemStack bottle = new ItemStack(Items.HONEY_BOTTLE);
		// The same as the bottles in tavern barrels, so they stack.
		bottle.set(DataComponents.CUSTOM_NAME, Component.literal(drink.title()));
		return bottle;
	}

	/** What people of this race drink at home, such as "DWARF". */
	public static ItemStack houseDrink(String race) {
		return pour(Drink.of(race).getFirst());
	}

	public static Tipsiness.Stage stage(ServerPlayer player) {
		return player.getAttachedOrElse(TIPSINESS, Tipsiness.SOBER).stage(player.level().getGameTime());
	}

	/** Called for everything anyone eats or drinks. */
	public static void consumed(LivingEntity who, ItemStack what) {
		if (!(who instanceof ServerPlayer player) || !what.is(Items.HONEY_BOTTLE) || !CreatureModule.isDfLevel(player.level())) {
			return;
		}
		Component name = what.get(DataComponents.CUSTOM_NAME);
		if (name != null) {
			Drink.named(name.getString()).ifPresent(drink -> drink(player, drink));
		}
	}

	private static void drink(ServerPlayer player, Drink drink) {
		player.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(drink.effect())).orElseThrow(),
			drink.seconds() * SECOND));
		goesToTheHead(player, drink.strength());
	}

	/** What anything of this strength does to whoever had too much of it. */
	public static void goesToTheHead(ServerPlayer player, int strength) {
		long now = player.level().getGameTime();
		Tipsiness.Stage before = stage(player);
		Tipsiness after = player.getAttachedOrElse(TIPSINESS, Tipsiness.SOBER).drink(strength, now);
		player.setAttached(TIPSINESS, after);
		Tipsiness.Stage stage = after.stage(now);
		if (stage.compareTo(Tipsiness.Stage.DRUNK) >= 0) {
			player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 15 * SECOND));
		}
		if (stage == Tipsiness.Stage.FLOORED) {
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 6 * SECOND));
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20 * SECOND, 1));
		}
		if (stage != before) {
			player.sendOverlayMessage(Component.literal(switch (stage) {
				case SOBER -> "";
				case MERRY -> "You feel merry.";
				case DRUNK -> "The room is turning. That may be enough.";
				case FLOORED -> "The floor comes up to meet you.";
			}));
		}
	}
}
