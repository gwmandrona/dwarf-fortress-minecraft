package io.github.gwmandrona.dfworlds.guild;

import java.util.List;
import java.util.Random;

/**
 * Something that people hide, and thieves look for.
 *
 * @param shape which picture it has
 * @param worth in silver, to a fence
 */
public record Valuable(String title, Shape shape, int worth) {
	public enum Shape { JEWEL, CUP, FIGURE, BOX }

	private record Thing(String name, Shape shape, int worth) {}

	private static final List<Thing> THINGS = List.of(new Thing("ring", Shape.JEWEL, 4), new Thing("brooch", Shape.JEWEL, 3), new Thing("necklace", Shape.JEWEL, 5), new Thing("goblet", Shape.CUP, 3),
		new Thing("candlestick", Shape.CUP, 2), new Thing("figurine", Shape.FIGURE, 4), new Thing("chess piece", Shape.FIGURE, 2), new Thing("snuff box", Shape.BOX, 3), new Thing("music box", Shape.BOX, 5));
	private static final List<String> MADE = List.of("brass", "tin", "bone", "silver", "jade", "gilded", "amber");
	private static final List<String> TREASURES = List.of("opal", "star ruby", "black pearl", "platinum");

	/** @param rich how well the place does, from 0 to 2 */
	public static Valuable of(Random dice, int rich) {
		Thing thing = THINGS.get(dice.nextInt(THINGS.size()));
		if (dice.nextInt(14) == 0) return new Valuable(TREASURES.get(dice.nextInt(TREASURES.size())) + " " + thing.name(), thing.shape(), 14 + thing.worth() + dice.nextInt(5));
		int made = dice.nextInt(MADE.size());
		return new Valuable(MADE.get(made) + " " + thing.name(), thing.shape(), thing.worth() + made / 3 + dice.nextInt(1 + rich));
	}
}
