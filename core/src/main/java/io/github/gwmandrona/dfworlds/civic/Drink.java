package io.github.gwmandrona.dfworlds.civic;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** What taverns pour. Each does a little good, and too many in a row do not. */
public enum Drink {
	DWARVEN_WINE("Dwarven Wine", 2, "haste", 90),
	DWARVEN_ALE("Dwarven Ale", 1, "resistance", 60),
	DWARVEN_RUM("Dwarven Rum", 3, "strength", 60),
	STRAWBERRY_WINE("Strawberry Wine", 2, "regeneration", 10),
	SUNSHINE("Sunshine", 3, "speed", 120),
	SWAMP_WHISKEY("Swamp Whiskey", 3, "strength", 60),
	LONGLAND_BEER("Longland Beer", 1, "absorption", 90),
	MEAD("Mead", 2, "regeneration", 10);

	private final String title;
	private final int strength;
	private final String effect;
	private final int seconds;

	Drink(String title, int strength, String effect, int seconds) {
		this.title = title;
		this.strength = strength;
		this.effect = effect;
		this.seconds = seconds;
	}

	public String title() {
		return title;
	}

	/** How far it goes to the head. See {@link Tipsiness}. */
	public int strength() {
		return strength;
	}

	/** The id of a Minecraft effect, without its namespace. */
	public String effect() {
		return effect;
	}

	public int seconds() {
		return seconds;
	}

	public static Optional<Drink> named(String title) {
		return Arrays.stream(values()).filter(drink -> drink.title.equals(title)).findFirst();
	}

	/** What a tavern of this people has to sell. */
	public static List<Drink> of(String race) {
		return switch (race) {
			case "DWARF" -> List.of(DWARVEN_WINE, DWARVEN_ALE, DWARVEN_RUM);
			case "ELF" -> List.of(STRAWBERRY_WINE, SUNSHINE);
			case "GOBLIN" -> List.of(SWAMP_WHISKEY);
			default -> List.of(LONGLAND_BEER, MEAD);
		};
	}
}
