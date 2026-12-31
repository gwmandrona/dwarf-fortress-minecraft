package io.github.gwmandrona.dfworlds.hunt;

import com.mojang.serialization.Codec;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/** A part of a beast on a piece of gear. */
public record Fitting(Part part) implements TooltipProvider {
	static final Codec<Fitting> CODEC = Codec.STRING.xmap(name -> new Fitting(Part.valueOf(name)), fitting -> fitting.part.name());
	public static final DataComponentType<Fitting> TYPE = DataComponentType.<Fitting>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		lines.accept(Component.literal(part.title()).withStyle(ChatFormatting.GOLD));
		lines.accept(Component.literal(" " + part.effect()).withStyle(ChatFormatting.GRAY));
	}
}
