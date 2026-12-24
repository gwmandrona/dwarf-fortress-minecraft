package io.github.gwmandrona.dfworlds.cavern;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * What tribes give and what they want for it. They have no use for emeralds: they want what does not exist down there. Items
 * are Minecraft's names, or the mod's own with "dfworlds:" in front.
 */
public final class Barter {
	/** @param friends true if only friends of the tribe get to see it */
	public record Deal(String wants, int wantsCount, String gives, int givesCount, int times, boolean friends) {}

	private record Have(String item, int count, int worth, boolean friends) {}

	private record Want(String item, int each) {}

	/** By what they can be had for: worth 1 is about one iron ingot. */
	private static final List<Want> WANTS = List.of(new Want("iron_ingot", 1), new Want("bread", 3), new Want("leather", 2), new Want("glass", 5), new Want("coal", 4),
		new Want("copper_ingot", 3), new Want("lantern", 1), new Want("cooked_beef", 2));

	private static final List<List<Have>> HAVES = List.of(
		List.of(new Have("dfworlds:plump_helmet", 6, 1, false), new Have("dfworlds:cave_wheat", 9, 1, false), new Have("glow_berries", 8, 1, false),
			new Have("string", 8, 2, false), new Have("raw_copper", 6, 2, false), new Have("dfworlds:raw_tin", 5, 2, false), new Have("cobweb", 3, 3, true),
			new Have("emerald", 2, 4, true)),
		List.of(new Have("dfworlds:plump_helmet", 6, 1, false), new Have("dfworlds:pig_tail", 8, 1, false), new Have("dfworlds:dimple_cup", 6, 1, false),
			new Have("raw_iron", 4, 3, false), new Have("raw_gold", 3, 3, false), new Have("amethyst_shard", 6, 2, false), new Have("lapis_lazuli", 8, 3, true),
			new Have("spider_eye", 4, 1, false), new Have("emerald", 3, 5, true)),
		List.of(new Have("dfworlds:quarry_bush", 8, 1, false), new Have("redstone", 12, 3, false), new Have("raw_gold", 4, 3, false), new Have("obsidian", 4, 3, false),
			new Have("glowstone_dust", 8, 2, false), new Have("diamond", 1, 6, true), new Have("dfworlds:raw_adamantine", 1, 12, true)));

	private Barter() {
	}

	/** A tribe's deals. They are the same each time, so it is worth coming back. */
	public static List<Deal> of(Tribe tribe) {
		RandomGenerator random = tribe.random(2);
		List<Have> haves = new ArrayList<>(HAVES.get(tribe.layer()));
		List<Deal> deals = new ArrayList<>();
		// Leave out one that everyone may see, so two tribes of a layer differ.
		List<Have> open = haves.stream().filter(have -> !have.friends).toList();
		haves.remove(open.get(random.nextInt(open.size())));
		int turn = random.nextInt(WANTS.size());
		for (Have have : haves) {
			Want want = WANTS.get(turn++ % WANTS.size());
			deals.add(new Deal(want.item, want.each * have.worth, have.item, have.count, have.friends ? 2 : 6, have.friends));
		}
		return deals;
	}

	/** How welcome a gift is, from 0 for nothing they would take to 3. See {@link Trust#gift}. */
	public static int worth(CavernPeople people, String item, boolean food) {
		String name = item.startsWith("minecraft:") ? item.substring("minecraft:".length()) : item;
		if (name.equals(people.treat()) || name.equals("cooked_" + people.treat())) {
			return 3;
		}
		return switch (name) {
			case "diamond", "emerald", "gold_ingot", "iron_axe", "iron_sword", "iron_pickaxe", "dfworlds:steel_ingot", "golden_apple", "gold_block", "iron_block" -> 3;
			case "iron_ingot", "lantern", "copper_ingot", "dfworlds:bronze_ingot", "leather", "honey_bottle", "cake", "glass", "coal", "spyglass", "bell" -> 2;
			case "rotten_flesh", "poisonous_potato", "spider_eye", "pufferfish" -> 0;
			default -> food ? 1 : 0;
		};
	}
}
