package io.github.gwmandrona.dfworlds.loot;

import io.github.gwmandrona.dfworlds.smithing.Arms;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Smith;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Thinks up what is found. Things that are one of a kind come from history, so the game makes those. */
public final class Finder {
	private static final List<Arms> WEAPONS = Arrays.stream(Arms.values()).filter(Arms::isWeapon).toList();

	private record Treasure(String item, int count, String kind) {
		Find find(Tier tier) {
			return new Find(tier, item, count, kind, Quality.ORDINARY, "", Map.of());
		}
	}

	private static final List<Treasure> SMALL = List.of(new Treasure("gold_ingot", 3, "3 gold ingots"), new Treasure("ender_pearl", 2, "2 ender pearls"),
		new Treasure("diamond", 1, "diamond"), new Treasure("experience_bottle", 4, "4 bottles o' enchanting"), new Treasure("dfworlds:steel_ingot", 3, "3 steel ingots"),
		new Treasure("name_tag", 1, "name tag"), new Treasure("golden_carrot", 6, "6 golden carrots"));
	private static final List<Treasure> LARGE = List.of(new Treasure("diamond", 4, "4 diamonds"), new Treasure("golden_apple", 3, "3 golden apples"),
		new Treasure("dfworlds:adamantine_strand", 3, "3 strands of adamantine"), new Treasure("totem_of_undying", 1, "totem of undying"),
		new Treasure("experience_bottle", 16, "16 bottles o' enchanting"), new Treasure("ender_pearl", 8, "8 ender pearls"), new Treasure("enchanted_golden_apple", 1, "enchanted golden apple"));

	private Finder() {
	}

	/** @param tier anything but {@link Tier#UNIQUE} */
	public static Find of(Tier tier, Random random) {
		if (tier == Tier.STORIED || random.nextInt(5) < 3) {
			return arms(tier, Arms.values()[random.nextInt(Arms.values().length)], random);
		}
		return treasure(tier, random);
	}

	private static Find treasure(Tier tier, Random random) {
		List<Treasure> from = tier == Tier.FINE ? SMALL : LARGE;
		return from.get(random.nextInt(from.size())).find(tier);
	}

	private static Find arms(Tier tier, Arms arms, Random random) {
		Metal metal = switch (tier) {
			case FINE -> List.of(Metal.BRONZE, Metal.IRON, Metal.SILVER).get(random.nextInt(3));
			case RARE -> random.nextInt(4) == 0 ? List.of(Metal.IRON, Metal.SILVER, Metal.PLATINUM).get(random.nextInt(3)) : Metal.STEEL;
			default -> List.of(Metal.ADAMANTINE, Metal.PLATINUM, Metal.STEEL, Metal.STEEL, Metal.STEEL, Metal.STEEL).get(random.nextInt(6));
		};
		Quality quality = switch (tier) {
			case FINE -> random.nextBoolean() ? Quality.FINELY_CRAFTED : Quality.SUPERIOR;
			case RARE -> random.nextBoolean() ? Quality.SUPERIOR : Quality.EXCEPTIONAL;
			default -> random.nextBoolean() ? Quality.EXCEPTIONAL : Quality.MASTERWORK;
		};
		int magic = tier == Tier.FINE ? 0 : tier == Tier.RARE ? 1 : 2;
		String name = tier.compareTo(Tier.STORIED) >= 0 ? Smith.name(arms, random) : "";
		return new Find(tier, metal.itemOf(arms), 1, metal.title() + " " + arms.title(), quality, name, enchantments(arms, magic, random));
	}

	private static Map<String, Integer> enchantments(Arms arms, int count, Random random) {
		Map<String, Integer> all = new LinkedHashMap<>(switch (arms) {
			case SWORD -> Map.of("sharpness", 4, "looting", 2, "fire_aspect", 1, "unbreaking", 3);
			case AXE -> Map.of("sharpness", 4, "efficiency", 3, "unbreaking", 3);
			case GREATSWORD -> Map.of("sharpness", 4, "looting", 2, "fire_aspect", 1, "unbreaking", 3);
			case DAGGER, HALBERD -> Map.of("sharpness", 4, "looting", 2, "unbreaking", 3);
			case HAMMER, FLAIL -> Map.of("sharpness", 4, "fire_aspect", 1, "unbreaking", 3);
			case SPEAR -> Map.of("sharpness", 4, "looting", 2, "unbreaking", 3);
			case PICK -> Map.of("efficiency", 4, "fortune", 2, "unbreaking", 3);
			case HELM -> Map.of("protection", 3, "respiration", 2, "unbreaking", 3);
			case BREASTPLATE -> Map.of("protection", 3, "thorns", 2, "unbreaking", 3);
		});
		// Their order in the map above is not the same on every start of the game.
		List<String> names = new ArrayList<>(all.keySet());
		Collections.sort(names);
		Collections.shuffle(names, random);
		Map<String, Integer> chosen = new LinkedHashMap<>();
		names.stream().limit(count).forEach(name -> chosen.put(name, all.get(name)));
		return chosen;
	}

	/**
	 * What somebody offers for a hard task: a weapon, a piece of armor and something else. The same task always has the same
	 * choice, so that it can be named beforehand.
	 *
	 * @param key    of the task
	 * @param named  true if the weapon has a name and a past
	 */
	public static List<Find> choices(String key, boolean named) {
		Random random = new Random(key.hashCode() * 0x9E3779B97F4A7C15L);
		random.nextInt();
		return List.of(arms(named ? Tier.STORIED : Tier.RARE, WEAPONS.get(random.nextInt(WEAPONS.size())), random),
			arms(Tier.RARE, random.nextBoolean() ? Arms.HELM : Arms.BREASTPLATE, random), treasure(Tier.RARE, random));
	}
}
