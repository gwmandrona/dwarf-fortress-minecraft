package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.Equippable;

/** Keeps the {@link Past} of a weapon or a piece of armor on the item. */
public record Chronicle(Past past) implements TooltipProvider {
	private static final Codec<Map<Foe, Integer>> KILLS = Codec.unboundedMap(Codec.STRING.xmap(Foe::valueOf, Foe::name), Codec.INT);
	private static final Codec<Past> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.optionalFieldOf("name", "").forGetter(Past::name),
		Codec.DOUBLE.optionalFieldOf("renown", 0.0).forGetter(Past::renown),
		KILLS.optionalFieldOf("kills", Map.of()).forGetter(Past::kills),
		Codec.STRING.listOf().optionalFieldOf("lines", List.of()).forGetter(Past::lines),
		Codec.STRING.optionalFieldOf("bearer", "").forGetter(Past::bearer)
	).apply(i, Past::new));
	private static final StreamCodec<ByteBuf, Past> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC, NbtAccounter::defaultQuota);
	/** Changes with every kill, and that must not look like taking another weapon in hand. */
	public static final DataComponentType<Chronicle> TYPE = DataComponentType.<Chronicle>builder().persistent(CODEC.xmap(Chronicle::new, Chronicle::past))
		.networkSynchronized(STREAM_CODEC.map(Chronicle::new, Chronicle::past)).ignoreSwapAnimation().build();

	public static Past of(ItemStack stack) {
		Chronicle kept = stack.get(TYPE);
		return kept == null ? Past.NONE : kept.past;
	}

	/** Changes the past of a thing, and gives it whatever it earned by that. */
	static void write(ServerLevel level, LivingEntity bearer, ItemStack stack, UnaryOperator<Past> change) {
		Past before = of(stack), now = change.apply(before);
		if (now.earnsName()) {
			String known = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "";
			String plain = stack.getHoverName().getString();
			now = now.called(known.isEmpty() ? now.deserved(armsOf(stack), new Random(level.getRandom().nextLong())) : known);
			if (known.isEmpty()) {
				stack.set(DataComponents.CUSTOM_NAME, Component.literal(now.name()).withStyle(style -> style.withColor(ChatFormatting.AQUA).withItalic(false)));
			}
			tell(level, bearer, known.isEmpty() ? "People have a name for your " + plain + " now: " + now.name() + "." : "People begin to tell of " + known + ".");
		}
		Grant earned = now.earned();
		if (earned != null && !earned.equals(before.earned())) {
			Traits.grant(stack, Grant.DEEDS, List.of(earned));
			tell(level, bearer, now.name() + " remembers its deeds. It is " + Trait.of(earned.trait()).title(earned.level()) + " now.");
		}
		stack.set(TYPE, new Chronicle(now));
	}

	private static void tell(ServerLevel level, LivingEntity bearer, String words) {
		if (bearer instanceof ServerPlayer player) {
			player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GOLD));
			level.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1, 0.8F);
		}
	}

	/** Gives a thing that somebody finds a past that nobody saw. */
	public static void invent(ItemStack stack, String name, Random random) {
		Past past = Past.madeUp(name, random);
		stack.set(TYPE, new Chronicle(past));
		if (past.earned() != null) {
			Traits.grant(stack, Grant.DEEDS, List.of(past.earned()));
		}
	}

	/** What kind of thing it is, as far as names go. */
	static Arms armsOf(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		for (Arms arms : Arms.values()) {
			if (id.endsWith("_" + arms.item())) {
				return arms;
			}
		}
		return Workmanship.slotOf(stack).isArmor() ? Arms.BREASTPLATE : Arms.SWORD;
	}

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		Equippable worn = components.get(DataComponents.EQUIPPABLE);
		String tally = past.tally(worn != null && worn.slot().isArmor());
		if (!tally.isEmpty()) {
			lines.accept(Component.literal(tally).withStyle(ChatFormatting.DARK_AQUA));
		}
		past.lines().forEach(line -> lines.accept(Component.literal(line).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC)));
	}
}
