package io.github.gwmandrona.dfworlds.market;

import java.util.Optional;

/** What a town can run short of, or have more than enough of. */
public enum Ware {
	FOOD("food"), METAL("metal");

	private final String word;

	Ware(String word) { this.word = word; }

	/** In the middle of a sentence. */
	public String word() { return word; }

	/** What kind of ware an item is, if any. @param item its id, with or without a namespace */
	public static Optional<Ware> of(String item, boolean edible) {
		String path = item.substring(item.indexOf(':') + 1);
		if (metalIn(path) > 0 || path.matches("(iron|chainmail|copper|bronze|steel|tin)_.*") || path.matches("raw_(iron|copper|tin)|bucket|shears|shield|anvil|bell")) return Optional.of(METAL);
		return edible || path.equals("wheat") || path.equals("hay_block") ? Optional.of(FOOD) : Optional.empty();
	}

	/** How much one of these ingots helps a town without metal. 0 for everything else. */
	public static int metalIn(String item) {
		return switch (item.substring(item.indexOf(':') + 1)) {
			case "steel_ingot" -> 4;
			case "iron_ingot", "bronze_ingot" -> 2;
			case "copper_ingot", "tin_ingot" -> 1;
			default -> 0;
		};
	}
}
