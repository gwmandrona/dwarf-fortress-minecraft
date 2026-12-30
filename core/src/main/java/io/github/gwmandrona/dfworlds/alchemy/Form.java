package io.github.gwmandrona.dfworlds.alchemy;

import java.util.List;

/** What a brew becomes, which follows from what it is boiled with. Saved by name, so never rename one. */
public enum Form {
	DRAUGHT("Draught", 2, true, "Drink it.", List.of("glass_bottle")),
	FLASK("Flask", 3, false, "Throw it. It takes everyone close to where it breaks.", List.of("gunpowder")),
	OIL("Oil", 2, false, "Hold a weapon in your other hand and use the oil. The next hits carry it.", List.of("slime_ball", "dfworlds:quarry_bush", "sunflower")),
	SALVE("Salve", 2, true, "Rub it on yourself, on a companion or on an animal. Weaker than a draught, but it lasts three times as long.", List.of("honeycomb", "porkchop"));

	private final String title;
	private final int yield;
	private final boolean kind;
	private final String use;
	private final List<String> bases;

	Form(String title, int yield, boolean kind, String use, List<String> bases) {
		this.title = title;
		this.yield = yield;
		this.kind = kind;
		this.use = use;
		this.bases = bases;
	}

	public String title() { return title; }

	/** How many come out of one still. */
	public int yield() { return yield; }

	/** True for what helps whoever gets it. The others do harm. */
	public boolean isKind() { return kind; }

	public String use() { return use; }

	/** Item ids, any of which will do. */
	public List<String> bases() { return bases; }

	/** Null if nothing can be boiled with this. */
	public static Form of(String item) {
		for (Form form : values()) {
			if (form.bases.contains(item)) return form;
		}
		return null;
	}
}
