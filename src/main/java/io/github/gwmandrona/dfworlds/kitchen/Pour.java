package io.github.gwmandrona.dfworlds.kitchen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.ItemStack;

/**
 * A drink out of a cask. It ages there and no longer in the bottle.
 *
 * @param taste what was added to it, as an item's id, or an empty string
 * @param label where and when it was laid down
 * @param skill tenths that a good brewer adds to the time it works
 */
public record Pour(Liquor liquor, Age age, String taste, String label, int skill) {
	static final Codec<Pour> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codecs.named(Liquor.class).fieldOf("liquor").forGetter(Pour::liquor),
		Codecs.named(Age.class).fieldOf("age").forGetter(Pour::age),
		Codec.STRING.optionalFieldOf("taste", "").forGetter(Pour::taste),
		Codec.STRING.optionalFieldOf("label", "").forGetter(Pour::label),
		Codec.INT.optionalFieldOf("skill", 0).forGetter(Pour::skill)
	).apply(i, Pour::new));
	public static final DataComponentType<Pour> TYPE = DataComponentType.<Pour>builder().persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).build();

	public static Optional<Pour> in(ItemStack stack) { return Optional.ofNullable(stack.get(TYPE)); }

	/** Such as "Old Mead with Apple". */
	public String title() {
		Ingredient more = Ingredient.of(taste);
		return age.title() + " " + liquor.title() + (more == null ? "" : " with " + more.word());
	}

	public Map<Boon, Integer> boons() {
		Map<Boon, Integer> boons = new LinkedHashMap<>();
		boons.put(liquor.boon(), age.level());
		Ingredient more = Ingredient.of(taste);
		if (more != null) boons.putIfAbsent(more.boon(), 1);
		return boons;
	}

	public int seconds() { return (int) Math.round(age.minutes() * 60 * (1 + skill / 10.0)); }
}
