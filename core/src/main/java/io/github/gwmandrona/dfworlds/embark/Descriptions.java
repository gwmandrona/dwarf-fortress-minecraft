package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.Locale;

/** Says in a sentence or two what a player is about to choose. The embark pages are narrow, so every text is short. */
public final class Descriptions {
	private Descriptions() {
	}

	/** @param race creature id in upper case, or an empty string for an outsider */
	public static String ofPeople(String race) {
		return switch (race) {
			case "DWARF" -> "Sturdy miners and smiths who love strong drink. Their oldest homes are cut into the mountains.";
			case "HUMAN" -> "Traders and soldiers of the open plains. They live in large towns and small hamlets.";
			case "ELF" -> "Archers of the deep forest, who hold every tree sacred. They live long and remember much.";
			case "GOBLIN" -> "Raiders who never grow old. They live in dark fortresses and pits, and strength rules there.";
			case "" -> "A traveler from beyond the edge of the map.";
			default -> "A people that travelers tell few stories about.";
		};
	}

	/** @param type of a site, as exported */
	public static String ofSettlement(String type) {
		return switch (type.toLowerCase(Locale.ROOT)) {
			case "town", "city" -> "A large town.";
			case "hamlet" -> "A small village.";
			case "fortress" -> "A fortress cut into the rock. You start at its gate.";
			case "mountain halls" -> "Halls deep inside a mountain. You start at the gate.";
			case "hillocks" -> "A small dwarven village above ground.";
			case "forest retreat" -> "A village in the woods.";
			case "dark fortress" -> "A large goblin stronghold.";
			case "dark pits" -> "A small goblin settlement.";
			case "monastery" -> "A small religious settlement.";
			case "castle", "fort" -> "A small fortified settlement.";
			default -> "A small settlement.";
		};
	}

	/** What lies around a town, and whether it is dangerous. */
	public static String ofLand(WorldTile tile) {
		String land = land(tile.biome());
		String words = tile.river() && !tile.biome().isLake() ? "Around it: " + land + " and a river." : "Around it: " + land + ".";
		return tile.isEvil() ? words + " The land is evil, so never go out alone at night." : words;
	}

	private static String land(Biome biome) {
		if (biome.isOcean()) {
			return "the sea";
		}
		String name = biome.name();
		String kind = name.contains("_") ? name.substring(0, name.indexOf('_')) : name;
		return switch (kind) {
			case "MOUNTAIN" -> "mountains";
			case "GLACIER" -> "ice";
			case "TUNDRA" -> "frozen tundra";
			case "SWAMP" -> "swamp";
			case "MARSH" -> "marsh";
			case "FOREST" -> biome == Biome.FOREST_TAIGA ? "cold pine forest" : name.contains("TROPICAL") ? "tropical forest" : "forest";
			case "SAVANNA" -> "savanna";
			case "SHRUBLAND" -> "shrubland";
			case "DESERT" -> "desert";
			case "LAKE", "POOL" -> "a lake";
			default -> "grassland";
		};
	}
}
