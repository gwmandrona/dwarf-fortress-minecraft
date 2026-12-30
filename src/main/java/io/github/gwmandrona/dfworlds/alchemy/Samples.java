package io.github.gwmandrona.dfworlds.alchemy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Brews and recipes that others made, for shelves and for chests. */
public final class Samples {
	public static final String PAGE = "page";

	private Samples() {}

	/** @param what the name of a {@link Form}, or {@link #PAGE} */
	public static ItemStack of(ServerLevel level, String what, Random random) {
		if (what.equals(PAGE)) return PageItem.create(level, random);
		Rules rules = Alchemy.rules(level);
		int essence = random.nextInt(Rules.ESSENCES);
		// Nobody sells their best work.
		Brew brew = new Brew(Form.valueOf(what.toUpperCase(Locale.ROOT)), rules.virtue(essence), Optional.empty(), Optional.empty(), random.nextInt(4) == 0 ? 2 : 1, Grade.PLAIN, rules.essence(essence).color());
		return BrewItem.stack(Vial.of(brew, 0), 1);
	}

	/** Any kind of brew, one to three of it. */
	public static ItemStack any(ServerLevel level, Random random) {
		List<Form> forms = new ArrayList<>(List.of(Form.values()));
		return of(level, forms.get(random.nextInt(forms.size())).name(), random).copyWithCount(1 + random.nextInt(3));
	}
}
