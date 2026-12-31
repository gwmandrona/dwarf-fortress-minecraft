package io.github.gwmandrona.dfworlds.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;

/** Something small and precious from behind a lock. Honest people ask where it is from, so only fences buy it. */
public final class ValuableItem extends Item {
	/**
	 * @param worth in silver
	 * @param site  the town where it was stolen, or -1
	 * @param town  its name
	 */
	public record Loot(String title, int worth, int site, String town) {
		static final Codec<Loot> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("title").forGetter(Loot::title), Codec.INT.fieldOf("worth").forGetter(Loot::worth),
			Codec.INT.optionalFieldOf("site", -1).forGetter(Loot::site), Codec.STRING.optionalFieldOf("town", "").forGetter(Loot::town)).apply(i, Loot::new));
	}

	public static final DataComponentType<Loot> TYPE = DataComponentType.<Loot>builder().persistent(Loot.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Loot.CODEC)).build();

	ValuableItem(Properties properties) { super(properties); }

	static ItemStack stack(Valuable valuable, int site, String town) {
		ItemStack stack = new ItemStack(GuildModule.VALUABLE);
		stack.set(TYPE, new Loot(valuable.title(), valuable.worth(), site, town));
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(valuable.shape().name().toLowerCase(Locale.ROOT)), List.of()));
		return stack;
	}

	@Override
	public Component getName(ItemStack stack) {
		Loot loot = stack.get(TYPE);
		return loot == null ? super.getName(stack) : Component.literal(Character.toUpperCase(loot.title.charAt(0)) + loot.title.substring(1));
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Loot loot = stack.get(TYPE);
		if (loot == null) return;
		lines.accept(Component.literal(loot.town.isEmpty() ? "Stolen" : "Stolen in " + loot.town).withStyle(ChatFormatting.RED));
		lines.accept(Component.literal("Worth " + loot.worth + " silver to a fence").withStyle(ChatFormatting.GRAY));
	}
}
