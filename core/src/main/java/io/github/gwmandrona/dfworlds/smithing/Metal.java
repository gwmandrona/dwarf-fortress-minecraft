package io.github.gwmandrona.dfworlds.smithing;

import java.util.Arrays;
import java.util.List;

/** What weapons and armor are made of, from the softest to the hardest. Saved by name, so never rename one. */
public enum Metal {
	BRONZE("bronze", "dfworlds:bronze_ingot", "dfworlds:bronze", 0),
	IRON("iron", "iron_ingot", "iron", 1),
	STEEL("steel", "dfworlds:steel_ingot", "dfworlds:steel", 4),
	ADAMANTINE("adamantine", "dfworlds:adamantine_wafer", "dfworlds:adamantine", 16);

	private final String title;
	private final String bar;
	private final String prefix;
	private final int fee;

	Metal(String title, String bar, String prefix, int fee) {
		this.title = title;
		this.bar = bar;
		this.prefix = prefix;
		this.fee = fee;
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
		return prefix + "_" + form;
	}

	/** Silver a smith asks on top, because it is harder to work. */
	int fee() {
		return fee;
	}

	/** Only dwarves know the secret of steel and how to work adamantine. Elves have no forges hot enough for iron. */
	public static List<Metal> knownTo(String race) {
		return switch (race) {
			case "DWARF" -> List.of(values());
			case "ELF" -> List.of(BRONZE);
			default -> Arrays.asList(BRONZE, IRON);
		};
	}
}
