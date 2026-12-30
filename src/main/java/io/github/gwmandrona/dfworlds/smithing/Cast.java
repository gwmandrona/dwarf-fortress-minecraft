package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;

/**
 * An alloy, on its bars and on what was made of them. The items are those of the hard metal in it, so whatever can be made
 * of steel can be made of every alloy of steel.
 *
 * @param traits what the bars give to things made of them
 * @param wear   how long those last, compared to the plain metal
 * @param additions the soft metals in it, such as "zinc"
 */
public record Cast(Metal base, String name, int color, List<Grant> traits, double wear, List<String> additions) implements TooltipProvider {
	private static final Codec<Cast> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Metal::valueOf, Metal::name).fieldOf("base").forGetter(Cast::base),
		Codec.STRING.fieldOf("name").forGetter(Cast::name),
		Codec.INT.fieldOf("color").forGetter(Cast::color),
		Traits.GRANTS.fieldOf("traits").forGetter(Cast::traits),
		Codec.DOUBLE.optionalFieldOf("wear", 1.0).forGetter(Cast::wear),
		Codec.STRING.listOf().optionalFieldOf("additions", List.of()).forGetter(Cast::additions)
	).apply(i, Cast::new));
	private static final StreamCodec<ByteBuf, Cast> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT.map(i -> Metal.values()[i], Metal::ordinal), Cast::base,
		ByteBufCodecs.STRING_UTF8, Cast::name, ByteBufCodecs.INT, Cast::color, Traits.GRANTS_STREAM, Cast::traits, ByteBufCodecs.DOUBLE, Cast::wear, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Cast::additions, Cast::new);
	public static final DataComponentType<Cast> TYPE = DataComponentType.<Cast>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build();

	/** Everything that has a picture for alloys. The names are the ends of the items' ids. */
	static final List<String> FORMS = List.of("sword", "spear", "shovel", "pickaxe", "axe", "hoe", "dagger", "greatsword", "war_hammer", "halberd", "flail", "helmet", "chestplate", "leggings", "boots");
	private static final List<String> METALS = List.of("copper", "iron", "golden", "netherite", "bronze", "silver", "steel", "platinum", "adamantine");
	private static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> WORN = ResourceKey.create(EquipmentAssets.ROOT_ID, Metals.id("alloy"));

	public Cast {
		traits = List.copyOf(traits);
		additions = List.copyOf(additions);
	}

	public static Cast of(Alloy alloy) {
		return new Cast(alloy.base(), alloy.name(), alloy.color(), alloy.traits(), alloy.wear(),
			Stream.of(alloy.first(), alloy.second()).filter(Objects::nonNull).distinct().map(Addition::title).toList());
	}

	/** Null for whatever is of a plain metal, or of none. */
	public static Cast of(ItemStack stack) {
		return stack.get(TYPE);
	}

	/** The hard metal whose bars these are, or null. */
	public static Metal metalOf(ItemStack bars) {
		for (Metal metal : Metal.values()) {
			if (bars.is(itemOf(metal.bar()))) {
				return metal;
			}
		}
		return null;
	}

	/** Every metal in a thing, such as "steel" and "silver". Empty if it is of no metal. */
	public static Set<String> metalsOf(ItemStack stack) {
		Set<String> all = new LinkedHashSet<>();
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (stack.isDamageableItem()) {
			for (String metal : METALS) {
				if (id.startsWith(metal + "_")) {
					all.add(metal.equals("golden") ? "gold" : metal);
				}
			}
		}
		Cast alloy = of(stack);
		if (alloy != null) {
			all.add(alloy.base.title());
			all.addAll(alloy.additions);
		}
		return all;
	}

	public static Item itemOf(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	/** Bars of it. What came to nothing is the plain metal. */
	public static ItemStack bars(Alloy alloy, int count) {
		ItemStack stack = new ItemStack(itemOf(alloy.base().bar()), count);
		if (!alloy.isSpoiled()) {
			of(alloy).paint(stack, "bar");
		}
		return stack;
	}

	/** One of {@link #FORMS} if it is made of this metal, or null. */
	static String formOf(ItemStack stack, Metal metal) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		for (String form : FORMS) {
			if (id.equals(Identifier.parse(metal.item(form)).toString())) {
				return form;
			}
		}
		return null;
	}

	private void paint(ItemStack stack, String form) {
		stack.set(TYPE, this);
		stack.set(DataComponents.ITEM_MODEL, Metals.id("alloy_" + form));
		stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
		stack.set(DataComponents.TOOLTIP_DISPLAY, stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).withHidden(DataComponents.DYED_COLOR, true));
		stack.set(DataComponents.ITEM_NAME, Component.literal(capitals(name + " " + (form.equals("bar") ? "ingot" : form.replace('_', ' ')))));
	}

	/** Turns something that is made of the plain metal into the same thing of this alloy. Leaves alone what is not made of it. */
	public ItemStack stamp(ItemStack stack) {
		String form = formOf(stack, base);
		if (form == null) {
			return stack;
		}
		paint(stack, form);
		Traits.grant(stack, Grant.ALLOY, traits);
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		if (worn != null && worn.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			stack.set(DataComponents.EQUIPPABLE, new Equippable(worn.slot(), worn.equipSound(), Optional.of(WORN), worn.cameraOverlay(), worn.allowedEntities(), worn.dispensable(), worn.swappable(),
				worn.damageOnHurt(), worn.equipOnInteract(), worn.canBeSheared(), worn.shearingSound()));
		}
		Workmanship.wear(stack);
		return stack;
	}

	/** Called for everything that is made on a crafting table. It is of an alloy if all the bars in it are of the same one. */
	public static ItemStack pass(Collection<ItemStack> parts, ItemStack made) {
		Cast alloy = null;
		for (ItemStack part : parts) {
			if (part.isEmpty() || metalOf(part) == null) {
				continue;
			}
			Cast mine = of(part);
			if (mine == null || alloy != null && !alloy.equals(mine)) {
				return made;
			}
			alloy = mine;
		}
		return alloy == null ? made : alloy.stamp(made);
	}

	private static String capitals(String words) {
		StringBuilder text = new StringBuilder();
		for (String word : words.split(" ")) {
			text.append(text.isEmpty() ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
		}
		return text.toString();
	}

	/** Things made of it list their traits themselves. */
	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		if (components.get(DataComponents.MAX_DAMAGE) != null) {
			return;
		}
		lines.accept(Component.literal("Weapons and tools of it:").withStyle(ChatFormatting.GOLD));
		Traits.describe(traits, false).forEach(lines);
		lines.accept(Component.literal("Armor of it:").withStyle(ChatFormatting.GOLD));
		Traits.describe(traits, true).forEach(lines);
		if (wear < 1) {
			lines.accept(Component.literal("Wears out sooner than plain " + base.title()).withStyle(ChatFormatting.RED));
		}
	}
}
