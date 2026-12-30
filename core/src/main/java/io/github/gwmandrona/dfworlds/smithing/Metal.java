package io.github.gwmandrona.dfworlds.smithing;

import java.util.Arrays;
import java.util.List;

/** What weapons and armor are made of, from the softest to the hardest. Saved by name, so never rename one. */
public enum Metal {
	BRONZE("bronze", "dfworlds:bronze_ingot", "dfworlds:bronze", 0, 0xD49A4E),
	SILVER("silver", "dfworlds:silver_ingot", "dfworlds:silver", 2, 0xE4EAF2),
	IRON("iron", "iron_ingot", "iron", 1, 0xD8D8D8),
	STEEL("steel", "dfworlds:steel_ingot", "dfworlds:steel", 4, 0x8E9DB4),
	PLATINUM("platinum", "dfworlds:platinum_ingot", "dfworlds:platinum", 8, 0xC9D3C6),
	ADAMANTINE("adamantine", "dfworlds:adamantine_wafer", "dfworlds:adamantine", 16, 0x5CD2EA);

	/** What Minecraft does not make of any metal. */
	private static final List<String> OURS = List.of("dagger", "greatsword", "war_hammer", "halberd", "flail");

	private final String title;
	private final String bar;
	private final String prefix;
	private final int fee;
	private final int color;

	Metal(String title, String bar, String prefix, int fee, int color) {
		this.title = title;
		this.bar = bar;
		this.prefix = prefix;
		this.fee = fee;
		this.color = color;
	}

	/** Red, green and blue. */
	public int color() {
		return color;
	}

	/** Adamantine is what it is, and lets nothing into it. */
	public boolean takesAdditions() {
		return this != ADAMANTINE;
	}

	/** Bronze is a mixture itself, and holds together what other metals would not. */
	boolean isForgiving() {
		return this == BRONZE;
	}

	/** Null for a name that is none. */
	public static Metal of(String name) {
		return Arrays.stream(values()).filter(metal -> metal.name().equals(name)).findFirst().orElse(null);
	}

	public String title() {
		return title;
	}

	/** The item a smith needs, as an id. Without a namespace it is Minecraft's own. */
	public String bar() {
		return bar;
	}

	/** The item made of it, as an id. */
	public String itemOf(Arms arms) {
		return item(arms.item());
	}

	/** The same for anything else, such as "sword" or "hoe". */
	public String item(String form) {
		// Minecraft has iron, but not everything that can be made of it.
		return (this == IRON && OURS.contains(form) ? "dfworlds:" : "") + prefix + "_" + form;
	}

	/** Silver a smith asks on top, because it is harder to work. */
	int fee() {
		return fee;
	}

	/** Only dwarves know the secret of steel and how to work adamantine. Elves have no forges hot enough for iron. */
	public static List<Metal> knownTo(String race) {
		return switch (race) {
			case "DWARF" -> List.of(values());
			case "ELF" -> List.of(BRONZE, SILVER);
			default -> List.of(BRONZE, SILVER, IRON);
		};
	}
}
