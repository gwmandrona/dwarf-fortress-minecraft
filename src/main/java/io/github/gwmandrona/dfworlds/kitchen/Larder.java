package io.github.gwmandrona.dfworlds.kitchen;

import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** Ready dishes, drinks and recipes for traders and chests. */
public final class Larder {
	public static final String DISH = "dish", DRINK = "drink", PAGE = "page";

	private Larder() {}

	/** One of a kind. @param people whose kitchen it comes from, such as "DWARF" */
	public static ItemStack of(ServerLevel level, String people, String what, RandomGenerator random) {
		return switch (what) {
			case DISH -> {
				List<Recipe> all = Recipe.of(people);
				yield Cookery.plate(level, all.get(random.nextInt(all.size())).dish(List.of()), 1);
			}
			case DRINK -> {
				List<Liquor> all = Arrays.stream(Liquor.values()).filter(l -> l.people().equals(people)).toList();
				Liquor liquor = all.isEmpty() ? Liquor.values()[random.nextInt(Liquor.values().length)] : all.get(random.nextInt(all.size()));
				yield Cookery.bottle(new Pour(liquor, random.nextInt(4) == 0 ? Age.OLD : Age.MELLOW, "", "", 0), 1);
			}
			default -> CooksPage.create(level, random);
		};
	}

	/** Something that somebody laid down long ago and never came back for. */
	public static ItemStack forgotten(RandomGenerator random) {
		return Cookery.bottle(new Pour(Liquor.values()[random.nextInt(Liquor.values().length)], Age.VINTAGE, "", "Nobody remembers who laid it down", 0), 2 + random.nextInt(3));
	}
}
