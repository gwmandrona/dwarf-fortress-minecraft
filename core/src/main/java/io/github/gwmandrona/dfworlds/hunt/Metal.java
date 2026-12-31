package io.github.gwmandrona.dfworlds.hunt;

import java.util.Locale;

/** Metals that unnatural beasts may not be able to bear. Every world has all of them. Saved by name, so never rename one. A new one changes some weaknesses in worlds that exist. */
public enum Metal {
	COPPER, IRON, GOLD, BRONZE, SILVER;

	public String word() { return name().toLowerCase(Locale.ROOT); }
}
