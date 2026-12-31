package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.trade.Worth;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Something that goes into a pot. {@code dfworlds/larder.txt} lists all of them.
 *
 * @param item an item's id, without "minecraft:"
 * @param boon what it is good for. The same in every world, and never a secret.
 * @param word what it is called in the name of a dish, such as "Rabbit"
 */
public record Ingredient(String item, Fare fare, Boon boon, String word) {
	/** What a cask holds. What it is good for as an ingredient does not depend on its age. */
	public static final String DRINK = "dfworlds:cask_drink";

	public static final List<Ingredient> ALL = Worth.lines("larder.txt").stream().map(Ingredient::read).toList();
	private static final Map<String, Ingredient> BY_ITEM = ALL.stream().collect(Collectors.toMap(Ingredient::item, Function.identity()));

	private static Ingredient read(String line) {
		String[] parts = line.split("\\|");
		return new Ingredient(parts[0].strip(), Fare.valueOf(parts[1].strip().toUpperCase(Locale.ROOT)), Boon.valueOf(parts[2].strip().toUpperCase(Locale.ROOT)), parts[3].strip());
	}

	/** Null for what nobody cooks with. */
	public static Ingredient of(String item) { return BY_ITEM.get(item); }
}
