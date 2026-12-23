package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What someone makes in a strange mood: from which material, and in which forms. */
enum Craft {
	METAL(Ingredient.METAL, Form.SWORD, Form.AXE, Form.HAMMER, Form.PICK, Form.HELM, Form.BREASTPLATE, Form.SHIELD, Form.CROWN, Form.RING),
	STONE(Ingredient.STONE, Form.FIGURINE, Form.GOBLET, Form.AMULET, Form.RING),
	WOOD(Ingredient.WOOD, Form.BOW, Form.CROSSBOW, Form.SHIELD, Form.SCEPTER, Form.FIGURINE),
	GEM(Ingredient.GEM, Form.AMULET, Form.RING, Form.SCEPTER, Form.FIGURINE),
	BONE(Ingredient.BONE, Form.BOW, Form.SCEPTER, Form.AMULET, Form.FIGURINE, Form.RING),
	LEATHER(Ingredient.LEATHER, Form.JERKIN, Form.HOOD, Form.BOOTS),
	CLOTH(Ingredient.CLOTH, Form.ROBE, Form.HOOD),
	GLASS(Ingredient.GLASS, Form.GOBLET, Form.AMULET, Form.FIGURINE);

	private static final List<Map.Entry<Craft, List<String>>> TRADES = List.of(
		Map.entry(GLASS, List.of("glass")), Map.entry(GEM, List.of("jewel", "gem")), Map.entry(BONE, List.of("bone")),
		Map.entry(WOOD, List.of("carpenter", "bowyer", "wood", "bowman", "hunter", "ranger")),
		Map.entry(LEATHER, List.of("leather", "tanner")),
		Map.entry(CLOTH, List.of("weaver", "cloth", "dyer", "spinner", "shearer")),
		Map.entry(STONE, List.of("mason", "stone", "engraver", "potter", "architect", "miner")),
		Map.entry(METAL, List.of("smith", "metal", "furnace", "armorer", "mechanic", "engineer")));

	private final Ingredient base;
	private final List<Form> forms;

	Craft(Ingredient base, Form... forms) {
		this.base = base;
		this.forms = List.of(forms);
	}

	Ingredient base() { return base; }
	List<Form> forms() { return forms; }

	/** By trade. Anyone without one carves stone, wood or bone, as in Dwarf Fortress, and always the same. */
	static Craft of(HistoricalFigure figure) {
		String job = figure.associatedType() == null ? "" : figure.associatedType().toLowerCase(Locale.ROOT);
		return TRADES.stream().filter(t -> t.getValue().stream().anyMatch(job::contains)).findFirst().map(Map.Entry::getKey)
			.orElseGet(() -> List.of(STONE, WOOD, BONE).get(Math.floorMod(figure.id(), 3)));
	}
}
