package io.github.gwmandrona.dfworlds.smithing;

import java.util.Locale;

/** A soft metal that changes a hard one when a little of it is melted in. Saved by name. Never change their order, or every world's metals change. */
public enum Addition {
	COPPER("copper_ingot", 0xC8703C), TIN("dfworlds:tin_ingot", 0xD4DAD6), ZINC("dfworlds:zinc_ingot", 0x9CB6CC), NICKEL("dfworlds:nickel_ingot", 0xB8B486),
	BISMUTH("dfworlds:bismuth_ingot", 0xC488CC), SILVER("dfworlds:silver_ingot", 0xEEF2F8), GOLD("gold_ingot", 0xF2C440), LEAD("dfworlds:lead_ingot", 0x5E6480);

	private final String bar;
	private final int color;

	Addition(String bar, int color) {
		this.bar = bar;
		this.color = color;
	}

	/** Its ingot, as an id. Without a namespace it is Minecraft's own. */
	public String bar() {
		return bar;
	}

	public int color() {
		return color;
	}

	/** Such as "zinc". */
	public String title() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Null for a name that is none. */
	public static Addition of(String name) {
		for (Addition addition : values()) {
			if (addition.name().equals(name)) {
				return addition;
			}
		}
		return null;
	}
}
