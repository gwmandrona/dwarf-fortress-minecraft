package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.Equippable;

/**
 * The traits of a weapon or a piece of armor. Whatever gives some, such as an alloy or a maker, has a name of its own as
 * their source, so that it can change its own traits without touching the others. {@link Blows} carries most of them out.
 */
public record Traits(List<Grant> grants) implements TooltipProvider {
	private static final Codec<Grant> GRANT = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("trait").forGetter(Grant::trait),
		Codec.INT.optionalFieldOf("level", 1).forGetter(Grant::level),
		Codec.STRING.optionalFieldOf("source", "").forGetter(Grant::source)
	).apply(i, Grant::new));
	static final Codec<List<Grant>> GRANTS = GRANT.listOf();
	static final StreamCodec<ByteBuf, List<Grant>> GRANTS_STREAM = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Grant::trait, ByteBufCodecs.VAR_INT, Grant::level,
		ByteBufCodecs.STRING_UTF8, Grant::source, Grant::new).apply(ByteBufCodecs.list());
	public static final DataComponentType<Traits> TYPE = DataComponentType.<Traits>builder().persistent(GRANTS.xmap(Traits::new, Traits::grants))
		.networkSynchronized(GRANTS_STREAM.map(Traits::new, Traits::grants)).ignoreSwapAnimation().build();
	private static final Traits NONE = new Traits(List.of());

	public Traits {
		grants = List.copyOf(grants);
	}

	/** What everything of a metal has, whoever made it. */
	static Traits inherent(Trait trait, int level) {
		return new Traits(List.of(new Grant(trait, level, Grant.METAL)));
	}

	public static Traits of(ItemStack stack) {
		return stack.getOrDefault(TYPE, NONE);
	}

	public static int level(ItemStack stack, Trait trait) {
		Traits all = stack.get(TYPE);
		return all == null ? 0 : Grant.level(all.grants, trait);
	}

	/** How many levels of anything it has. */
	public static int total(ItemStack stack) {
		int total = 0;
		for (Trait trait : Trait.values()) {
			total += level(stack, trait);
		}
		return total;
	}

	/** Replaces everything that this source gave before. */
	public static ItemStack grant(ItemStack stack, String source, List<Grant> given) {
		List<Grant> all = new ArrayList<>(of(stack).grants);
		all.removeIf(grant -> grant.source().equals(source));
		all.addAll(given);
		stack.set(TYPE, new Traits(all));
		return stack;
	}

	public static ItemStack grant(ItemStack stack, String source, Trait trait, int level) {
		return grant(stack, source, List.of(new Grant(trait, level, source)));
	}

	/** Added up over everything that is worn. The unit is that of the trait's description. */
	public static double worn(LivingEntity wearer, Trait trait) {
		double all = 0;
		for (EquipmentSlot slot : ARMOR) {
			ItemStack stack = wearer.getItemBySlot(slot);
			if (!stack.isEmpty() && Workmanship.slotOf(stack) == slot) {
				all += trait.onArmor(level(stack, trait));
			}
		}
		return all;
	}

	static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	/** Gives everything that works all the time while the item is in this slot. */
	static void forEachModifier(ItemStack stack, EquipmentSlot slot, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
		if (!stack.has(TYPE) || slot != Workmanship.slotOf(stack)) {
			return;
		}
		int nimble = level(stack, Trait.NIMBLE), heavy = level(stack, Trait.HEAVY);
		if (slot != EquipmentSlot.MAINHAND) {
			if (nimble > 0) {
				consumer.accept(Attributes.MOVEMENT_SPEED, modifier(slot, Trait.NIMBLE, Trait.NIMBLE.onArmor(nimble) / 100, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
			if (heavy > 0) {
				consumer.accept(Attributes.KNOCKBACK_RESISTANCE, modifier(slot, Trait.HEAVY, Trait.HEAVY.onArmor(heavy) / 100, AttributeModifier.Operation.ADD_VALUE));
			}
			return;
		}
		if (nimble > 0) {
			consumer.accept(Attributes.ATTACK_SPEED, modifier(slot, Trait.NIMBLE, Trait.NIMBLE.onWeapon(nimble) / 100, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
		if (heavy > 0) {
			consumer.accept(Attributes.ATTACK_DAMAGE, modifier(slot, Trait.HEAVY, Trait.HEAVY.onWeapon(heavy), AttributeModifier.Operation.ADD_VALUE));
			consumer.accept(Attributes.ATTACK_KNOCKBACK, modifier(slot, Trait.HEAVY, 0.3 * heavy, AttributeModifier.Operation.ADD_VALUE));
			consumer.accept(Attributes.ATTACK_SPEED, modifier(slot, Trait.HEAVY, -0.05 * heavy, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** Every slot needs an id of its own, because one replaces the other otherwise. */
	private static AttributeModifier modifier(EquipmentSlot slot, Trait trait, double amount, AttributeModifier.Operation operation) {
		return new AttributeModifier(Metals.id(trait.name().toLowerCase(Locale.ROOT) + "_" + slot.getName()), amount, operation);
	}

	/** The lines about these, such as "Keen II: Cuts through 40% of armor". */
	static List<Component> describe(List<Grant> grants, boolean isArmor) {
		List<Component> lines = new ArrayList<>();
		for (Trait trait : Trait.values()) {
			int level = Grant.level(grants, trait);
			if (level > 0) {
				lines.add(Component.literal(trait.title(level)).withStyle(ChatFormatting.AQUA).append(Component.literal(": " + trait.words(isArmor, level)).withStyle(ChatFormatting.GRAY)));
			}
		}
		return lines;
	}

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		Equippable worn = components.get(DataComponents.EQUIPPABLE);
		describe(grants, worn != null && worn.slot().isArmor()).forEach(lines);
	}
}
