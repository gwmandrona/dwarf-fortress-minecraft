package io.github.gwmandrona.dfworlds.husbandry;

import java.util.Locale;

/** Which animals the peoples of the world take to war. */
public enum Mounts {
	HORSE("Warhorse", true),
	/** Elves have a way with them. */
	UNICORN("Unicorn", true),
	BEAK_DOG("Beak Dog", true),
	WAR_BEAR("War Bear", false),
	WAR_DOG("War Dog", false);

	private final String title;
	private final boolean ridden;

	Mounts(String title, boolean ridden) {
		this.title = title;
		this.ridden = ridden;
	}

	public String title() {
		return title;
	}

	/** False for one that runs along on its own feet. */
	public boolean isRidden() {
		return ridden;
	}

	/**
	 * What one of their fighters brings, or null for nothing. Dwarves and gnomes do not ride, but they breed dogs.
	 *
	 * @param race creature id, such as DWARF
	 * @param roll from 0 to 1
	 */
	public static Mounts of(String race, double roll) {
		return switch (race.toUpperCase(Locale.ROOT)) {
			case "HUMAN" -> roll < 0.25 ? HORSE : roll < 0.35 ? WAR_DOG : null;
			case "GOBLIN" -> roll < 0.3 ? BEAK_DOG : null;
			case "ELF" -> roll < 0.2 ? UNICORN : roll < 0.3 ? WAR_BEAR : null;
			case "DWARF", "GNOME" -> roll < 0.25 ? WAR_DOG : null;
			default -> null;
		};
	}
}
