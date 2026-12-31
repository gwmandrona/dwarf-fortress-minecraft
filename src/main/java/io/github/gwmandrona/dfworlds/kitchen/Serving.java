package io.github.gwmandrona.dfworlds.kitchen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * One plate of a {@link Dish}.
 *
 * @param cooked when, in quarters of a day
 * @param skill  tenths that a good cook adds to the time it works, rounded so that what they make stacks
 * @param cook   who made it, or an empty string
 */
public record Serving(Dish dish, long cooked, int skill, String cook) {
	static final Codec<Serving> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codecs.DISH.fieldOf("dish").forGetter(Serving::dish),
		Codec.LONG.fieldOf("cooked").forGetter(Serving::cooked),
		Codec.INT.optionalFieldOf("skill", 0).forGetter(Serving::skill),
		Codec.STRING.optionalFieldOf("cook", "").forGetter(Serving::cook)
	).apply(i, Serving::new));
	public static final DataComponentType<Serving> TYPE = DataComponentType.<Serving>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();

	public static Optional<Serving> in(ItemStack stack) { return Optional.ofNullable(stack.get(TYPE)); }

	/** @param clock ticks of the clock of the world */
	public Freshness freshness(long clock) { return Freshness.of(dish.style(), cooked, clock / Freshness.QUARTER); }

	public int seconds(long clock) { return dish.seconds(freshness(clock), skill / 10.0); }

	Meals.Course course(long clock) { return new Meals.Course(dish.title(), dish.boons(), seconds(clock) * 20); }
}
