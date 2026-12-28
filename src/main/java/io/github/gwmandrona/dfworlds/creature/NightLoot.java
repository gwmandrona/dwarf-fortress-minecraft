package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Shape;
import io.github.gwmandrona.dfworlds.beast.Telling;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What trolls, bogeymen and experiments leave behind. This is the only place that decides it, so change it here. */
final class NightLoot {
	private NightLoot() {
	}

	static List<ItemStack> of(Mob creature, Form form) {
		RandomSource random = creature.getRandom();
		return switch (form.size()) {
			// Whatever it took from those it carried off.
			case LANKY -> List.of(new ItemStack(Items.EMERALD, 3 + random.nextInt(4)), new ItemStack(Items.BONE, 2 + random.nextInt(3)),
				Remains.trophy(creature, form.shape() == Shape.HUMANOID ? Items.STRING : Items.BONE, "Hair", Telling.describe(form)));
			case HULKING -> List.of(new ItemStack(Items.ROTTEN_FLESH, 4 + random.nextInt(4)), new ItemStack(Items.LEATHER, 2 + random.nextInt(3)), new ItemStack(Items.SLIME_BALL, 1 + random.nextInt(3)));
			case MIDDLING -> List.of(new ItemStack(random.nextBoolean() ? Items.LEATHER : Items.BONE), new ItemStack(Items.ROTTEN_FLESH, 1 + random.nextInt(2)));
			// A shadow leaves nothing but a little of the dark.
			default -> random.nextInt(3) > 0 ? List.of() : List.of(new ItemStack(form.isShadow() ? Items.INK_SAC : Items.SLIME_BALL));
		};
	}
}
