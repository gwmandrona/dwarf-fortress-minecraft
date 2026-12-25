package io.github.gwmandrona.dfworlds.fortress;

import io.github.gwmandrona.dfworlds.caravan.Wares;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * What a fortress and the traders of one people exchange each time they come.
 *
 * @param given  what the fortress hands over: an item id, or {@link Work#ALE}
 * @param gotten what the traders leave: an item id, without a namespace for Minecraft's own
 */
public record Deal(String given, int givenCount, String gotten, int gottenCount) {
	/** Offers that a trader makes at once. */
	public static final int OFFERS = 3;
	/** Visits in a row without the goods, after which the traders want no more of it. */
	public static final int PATIENCE = 2;
	/** Emeralds that change hands on one visit, in goods. */
	private static final int WORTH = 6;
	/** A promise is worth more to a trader than what someone happens to have. */
	private static final double REBATE = 0.7;
	/** Nobody can carry more of one thing. */
	private static final int MOST = 128;

	/** @param count how many are worth an emerald */
	private record Produce(String item, int count) {
	}

	/** What everyone wants, and farmers, cooks and brewers can make. */
	private static final List<Produce> HARVEST = List.of(new Produce("wheat", 20), new Produce("bread", 12), new Produce(Work.ALE, 6));

	/** What a trader from this people would agree to. The same seed always gives the same offers. */
	public static List<Deal> offers(String race, long seed) {
		Random random = new Random(seed * 0x9E3779B97F4A7C15L + 3);
		List<Produce> produce = new ArrayList<>(HARVEST);
		produce.addAll(needs(race));
		Collections.shuffle(produce, random);
		List<Wares.Lot> goods = new ArrayList<>(Wares.sold(race, seed));
		// Things with a name are drinks, and people in a fortress have their own.
		goods.removeIf(lot -> !lot.name().isEmpty());
		// The best is always among them.
		Wares.Lot best = goods.removeLast();
		Collections.shuffle(goods, random);
		goods.add(random.nextInt(OFFERS), best);
		List<Deal> deals = new ArrayList<>();
		for (Wares.Lot lot : goods) {
			int times = Math.max(1, WORTH / lot.emeralds());
			for (Produce price : produce) {
				int count = (int) Math.ceil(times * lot.emeralds() * price.count * REBATE);
				if (count > MOST || price.item.equals(lot.item())) continue;
				deals.add(new Deal(price.item, count, lot.item(), times * lot.count()));
				// The next offer asks for something else if it can, so that a fortress without a brewer has a choice.
				produce.remove(price);
				produce.add(price);
				break;
			}
			if (deals.size() == OFFERS) break;
		}
		return List.copyOf(deals);
	}

	/** What a people would rather buy than make. Settlers can bring in all of it. */
	private static List<Produce> needs(String race) {
		return switch (race) {
			case "DWARF" -> List.of(new Produce("carrot", 22), new Produce("potato", 26));
			case "ELF" -> List.of(new Produce("potato", 26), new Produce("carrot", 22));
			default -> List.of(new Produce("iron_ingot", 4), new Produce("coal", 15), new Produce("stone_bricks", 48));
		};
	}
}
