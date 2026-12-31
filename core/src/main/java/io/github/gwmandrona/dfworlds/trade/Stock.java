package io.github.gwmandrona.dfworlds.trade;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Quality;

/** What the traders of a town have to sell. {@code dfworlds/stock.txt} lists what there can be. */
public final class Stock {
	/** Days until the traders have new goods. */
	public static final int DAYS = 3;
	/** Goods that are not simply an item: a living animal, a find, a book with a spell, a potion, something of an alchemist, and a page of a hunter. */
	public static final String ANIMAL = "animal:", FIND = "find:", BOOK = "book:", POTION = "potion:", BREW = "brew:", HUNT = "hunt:", RUNE = "rune:", MEAL = "meal:";
	private static final int LEVEL_OF_TRADERS = 6;

	/**
	 * Some of one thing.
	 *
	 * @param what    an item's id, or one of the words above and what follows it
	 * @param quality ordinary unless a smith made it
	 */
	public record Goods(Stall stall, String what, int count, Quality quality) {
	}

	private record Line(Stall stall, String what, int fewest, int most, int chance, String who, boolean small) {
		static Line of(String text) {
			String[] parts = text.split("\\|");
			for (int i = 0; i < parts.length; i++) {
				parts[i] = parts[i].strip();
			}
			String[] count = parts[2].split("-");
			return new Line(Stall.valueOf(parts[0].toUpperCase(Locale.ROOT)), parts[1], Integer.parseInt(count[0]), Integer.parseInt(count[1]),
				Integer.parseInt(parts[3]), parts[4], parts.length > 5);
		}

		boolean isSoldBy(Culture culture) {
			return who.equals("*") || who.indexOf(Character.toLowerCase(culture.name().charAt(0))) >= 0;
		}
	}

	private static final List<Line> LINES = Worth.lines("stock.txt").stream().map(Line::of).toList();

	private Stock() {
	}

	/** True if some trader somewhere may have this. @param item an item's id */
	public static boolean canHave(String item) {
		String brief = item.startsWith("minecraft:") ? item.substring("minecraft:".length()) : item;
		return LINES.stream().anyMatch(line -> line.what.equals(brief));
	}

	/** @param hall false for the one trader of a small place, who has less */
	public static List<Goods> roll(Culture culture, boolean hall, RandomGenerator random) {
		List<Goods> goods = new ArrayList<>();
		for (Line line : LINES) {
			boolean here = line.isSoldBy(culture) && (hall || line.small) && random.nextInt(100) < line.chance;
			if (!here) {
				continue;
			}
			int count = line.fewest + random.nextInt(line.most - line.fewest + 1);
			if (!line.what.endsWith("~")) {
				goods.add(new Goods(line.stall, line.what, hall ? count : Math.max(1, count / 2), Quality.ORDINARY));
				continue;
			}
			List<Metal> known = Metal.knownTo(culture.name());
			Metal usual = known.contains(Metal.IRON) ? Metal.IRON : known.getFirst();
			for (Metal metal : known) {
				// Nobody parts with adamantine often, and a village has only what its smith makes.
				if (metal != usual && (!hall || random.nextInt(metal == Metal.ADAMANTINE ? 12 : 3) > (metal == Metal.ADAMANTINE ? 0 : 1))) {
					continue;
				}
				String item = metal.item(line.what.substring(0, line.what.length() - 1));
				goods.add(new Goods(line.stall, item, count, hall ? Quality.roll(LEVEL_OF_TRADERS, random) : Quality.ORDINARY));
			}
		}
		return goods;
	}
}
