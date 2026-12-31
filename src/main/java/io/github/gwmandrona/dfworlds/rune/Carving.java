package io.github.gwmandrona.dfworlds.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/**
 * Runes on a thing.
 *
 * @param force how strong they are, by the hand that carved them and by what fills them
 * @param cost  how much of the usual price they ask for
 */
public record Carving(List<Integer> signs, double force, double cost) implements TooltipProvider {
	public static final Codec<Carving> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.listOf().fieldOf("signs").forGetter(Carving::signs), Codec.DOUBLE.optionalFieldOf("force", 1.0).forGetter(Carving::force),
		Codec.DOUBLE.optionalFieldOf("cost", 1.0).forGetter(Carving::cost)).apply(i, Carving::new));
	public static final DataComponentType<Carving> TYPE = DataComponentType.<Carving>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();
	private static final FontDescription FONT = new FontDescription.Resource(Runes.id("runes"));
	/** What the player who looks at them can tell of some runes. Set by the client, which knows its player. */
	private static Function<List<Integer>, List<Component>> reader = signs -> List.of();

	public Carving {
		signs = List.copyOf(signs);
	}

	public static Carving of(ItemStack stack) { return stack.get(TYPE); }

	public static void readWith(Function<List<Integer>, List<Component>> with) { reader = with; }

	/** The runes as they look. */
	public static MutableComponent letters(List<Integer> signs) { return Component.literal(Script.letters(signs)).withStyle(style -> style.withFont(FONT)); }

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		lines.accept(letters(signs).withStyle(ChatFormatting.AQUA));
		reader.apply(signs).forEach(lines);
	}
}
