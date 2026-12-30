package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.netty.buffer.ByteBuf;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.Equippable;

/**
 * How well a weapon, tool or piece of armor was made. What it adds is worked out when the item is used, so that it stays
 * right when the item is improved at a smithing table.
 *
 * @param maker who made it, or an empty string
 */
public record Workmanship(Quality quality, String maker) implements TooltipProvider {
	private static final Codec<Workmanship> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Quality::valueOf, Quality::name).fieldOf("quality").forGetter(Workmanship::quality),
		Codec.STRING.optionalFieldOf("maker", "").forGetter(Workmanship::maker)
	).apply(i, Workmanship::new));
	private static final StreamCodec<ByteBuf, Workmanship> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT.map(step -> Quality.values()[step], Quality::ordinal), Workmanship::quality,
		ByteBufCodecs.STRING_UTF8, Workmanship::maker, Workmanship::new);
	public static final DataComponentType<Workmanship> TYPE = DataComponentType.<Workmanship>builder().persistent(CODEC).networkSynchronized(STREAM_CODEC).build();

	/** Null for things nobody took note of. */
	public static Workmanship of(ItemStack stack) {
		return stack.get(TYPE);
	}

	public static Quality qualityOf(ItemStack stack) {
		Workmanship work = of(stack);
		return work == null ? Quality.ORDINARY : work.quality();
	}

	/** Marks a new or repaired thing. It keeps what was left of it before it breaks, if it was used already. */
	public static ItemStack mark(ItemStack stack, Quality quality, String maker) {
		if (quality == Quality.ORDINARY) {
			stack.remove(TYPE);
		} else {
			stack.set(TYPE, new Workmanship(quality, maker));
		}
		return wear(stack);
	}

	/** Works out how long it lasts, from its quality and its alloy. What was used of it stays used. */
	static ItemStack wear(ItemStack stack) {
		Integer ordinary = stack.getItem().components().get(DataComponents.MAX_DAMAGE);
		if (ordinary != null) {
			int left = stack.getMaxDamage() - stack.getDamageValue();
			boolean used = stack.isDamaged();
			stack.set(DataComponents.MAX_DAMAGE, most(stack, ordinary));
			stack.setDamageValue(used ? Math.max(0, stack.getMaxDamage() - left) : 0);
		}
		return stack;
	}

	private static int most(ItemStack stack, int ordinary) {
		Cast alloy = Cast.of(stack);
		return Math.max(1, (int) Math.round(qualityOf(stack).durability(ordinary) * (alloy == null ? 1 : alloy.wear())));
	}

	/** Netherite lasts longer than diamond, also in a thing that was made well. */
	public static void upgraded(ItemStack stack) {
		Integer ordinary = stack.getItem().components().get(DataComponents.MAX_DAMAGE);
		if (of(stack) != null && ordinary != null) {
			stack.set(DataComponents.MAX_DAMAGE, most(stack, ordinary));
		}
	}

	/** Gives everything it adds while the item is in this slot. */
	public static void forEachModifier(ItemStack stack, EquipmentSlot slot, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
		Traits.forEachModifier(stack, slot, consumer);
		Workmanship work = of(stack);
		if (work == null || work.quality() == Quality.ORDINARY || slot != slotOf(stack)) {
			return;
		}
		Quality quality = work.quality();
		if (slot != EquipmentSlot.MAINHAND) {
			consumer.accept(Attributes.ARMOR_TOUGHNESS, modifier(slot, quality.toughness()));
			return;
		}
		if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SPEARS) || stack.has(DataComponents.WEAPON) && !isTool(stack)) {
			consumer.accept(Attributes.ATTACK_DAMAGE, modifier(slot, quality.damage()));
		}
		if (isTool(stack)) {
			consumer.accept(Attributes.MINING_EFFICIENCY, modifier(slot, quality.digging()));
		}
	}

	private static boolean isTool(ItemStack stack) {
		return stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS) || stack.is(ItemTags.HOES);
	}

	/** The slot where it does any good. */
	public static EquipmentSlot slotOf(ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		return worn != null && worn.slot().isArmor() ? worn.slot() : EquipmentSlot.MAINHAND;
	}

	/** Every slot needs an id of its own, because one replaces the other otherwise. */
	private static AttributeModifier modifier(EquipmentSlot slot, double amount) {
		return new AttributeModifier(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "quality_" + slot.getName()), amount, AttributeModifier.Operation.ADD_VALUE);
	}

	/** The name between Dwarf Fortress's marks, such as "☼Steel Sword☼". */
	public static Component decorate(ItemStack stack, Component name) {
		String mark = qualityOf(stack).mark();
		return mark.isEmpty() ? name : Component.literal(mark).append(name).append(mark);
	}

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		if (quality != Quality.ORDINARY) {
			lines.accept(Component.literal(quality.title() + (maker.isEmpty() ? "" : ", made by " + maker)).withStyle(quality == Quality.MASTERWORK ? ChatFormatting.GOLD : ChatFormatting.GRAY));
		}
	}
}
