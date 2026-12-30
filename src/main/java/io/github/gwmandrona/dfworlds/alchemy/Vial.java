package io.github.gwmandrona.dfworlds.alchemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/**
 * What is in a bottle, a flask or a pot, or on a blade.
 *
 * @param seconds how long it works, which also depends on who made it
 * @param hits    how many an oil is still good for
 */
public record Vial(Brew brew, int seconds, int hits) implements TooltipProvider {
	private static <E extends Enum<E>> Codec<E> named(Class<E> type) { return Codec.STRING.xmap(name -> Enum.valueOf(type, name), Enum::name); }

	private static final Codec<Brew> BREW = RecordCodecBuilder.create(i -> i.group(
		named(Form.class).fieldOf("form").forGetter(Brew::form),
		named(Virtue.class).fieldOf("virtue").forGetter(Brew::virtue),
		named(Temper.class).optionalFieldOf("temper").forGetter(Brew::temper),
		named(Virtue.class).optionalFieldOf("twin").forGetter(Brew::twin),
		Codec.INT.fieldOf("strength").forGetter(Brew::strength),
		named(Grade.class).optionalFieldOf("grade", Grade.PLAIN).forGetter(Brew::grade),
		Codec.INT.fieldOf("color").forGetter(Brew::color)
	).apply(i, Brew::new));
	public static final Codec<Vial> CODEC = RecordCodecBuilder.create(i -> i.group(
		BREW.fieldOf("brew").forGetter(Vial::brew),
		Codec.INT.fieldOf("seconds").forGetter(Vial::seconds),
		Codec.INT.optionalFieldOf("hits", 0).forGetter(Vial::hits)
	).apply(i, Vial::new));
	/** What a bottle holds. */
	public static final DataComponentType<Vial> TYPE = DataComponentType.<Vial>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();
	/** What is on a weapon. */
	public static final DataComponentType<Vial> COATING = DataComponentType.<Vial>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();

	/** @param skill bonus of whoever made it. Rounded, so that what they make stacks for a while. */
	public static Vial of(Brew brew, double skill) { return new Vial(brew, brew.seconds(Math.floor(skill * 10) / 10), brew.form() == Form.OIL ? brew.hits() : 0); }

	public static Optional<Vial> in(ItemStack stack) { return Optional.ofNullable(stack.get(TYPE)); }

	Vial used() { return new Vial(brew, seconds, hits - 1); }

	/** On a weapon. Bottles say more, see {@link BrewItem}. */
	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> lines, TooltipFlag flag, DataComponentGetter components) {
		lines.accept(Component.literal("Coated with " + brew.title() + ", " + hits + (hits == 1 ? " hit" : " hits") + " left").withStyle(style -> style.withColor(brew.color())));
		lines.accept(Component.literal(brew.virtue().effect(false)).withStyle(ChatFormatting.GRAY));
	}
}
