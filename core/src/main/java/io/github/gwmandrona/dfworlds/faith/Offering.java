package io.github.gwmandrona.dfworlds.faith;

import java.util.List;
import java.util.Map;

/**
 * What a god takes of the things held out to it.
 *
 * @param count items it takes
 * @param favor what they earn, which is 0 if the god wants none of it
 */
public record Offering(int count, int favor) {
	/** The most favor that offerings can earn from one god in a day. */
	public static final int DAILY = 20;
	public static final Offering NONE = new Offering(0, 0);
	/** Worth is counted in quarters of a point, so that small things add up. */
	private static final int QUARTERS = 4;
	private static final Map<String, Integer> PRECIOUS = Map.ofEntries(
		Map.entry("gold_nugget", 1), Map.entry("gold_ingot", 8), Map.entry("emerald", 8), Map.entry("gold_block", 72),
		Map.entry("emerald_block", 72), Map.entry("diamond", 40), Map.entry("golden_apple", 64), Map.entry("golden_carrot", 8),
		Map.entry("ender_pearl", 8), Map.entry("netherite_ingot", 80), Map.entry("enchanted_golden_apple", 80), Map.entry("totem_of_undying", 80));
	/** Made things that only stack to one are worth more than a handful of grain. */
	private static final Map<String, Integer> CRAFTED = Map.of("iron_sword", 12, "iron_axe", 16, "shield", 8, "bow", 8, "crossbow", 12,
		"saddle", 12, "leather_boots", 8, "cake", 12, "milk_bucket", 12, "iron_ingot", 4);

	/**
	 * @param liked ordinary things the god is glad of, from {@link Domain#likedBy}
	 * @param item  the item's id without its namespace
	 * @param held  how many there are
	 * @param today favor that offerings have earned from this god today
	 */
	public static Offering of(List<String> liked, String item, int held, int today) {
		int room = DAILY - today;
		int worth = worth(liked, item);
		if (worth == 0 || room <= 0) {
			return NONE;
		}
		int count = Math.min(held, Math.ceilDiv(room * QUARTERS, worth));
		int favor = Math.min(room, count * worth / QUARTERS);
		if (favor == 0) {
			return NONE;
		}
		// Whatever would not earn another point stays with the player.
		return new Offering(Math.min(count, Math.ceilDiv(favor * QUARTERS, worth)), favor);
	}

	/** In quarters of a point, or 0 for things no god wants. */
	static int worth(List<String> liked, String item) {
		int precious = PRECIOUS.getOrDefault(item, 0);
		return liked.contains(item) ? Math.max(precious, CRAFTED.getOrDefault(item, 1)) : precious;
	}
}
