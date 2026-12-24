package io.github.gwmandrona.dfworlds.cavern;

import java.util.List;
import java.util.stream.Stream;

/** The nameless creatures of the caverns, with the layers Dwarf Fortress gives them. Layer 0 is the one nearest the surface. */
public enum CavernBeast {
	ELK_BIRD("Elk Bird", Temper.CALM, 0, 2, 10, 2, 4),
	DRALTHA("Draltha", Temper.CALM, 0, 1, 7, 1, 2),
	GIANT_BAT("Giant Bat", Temper.CALM, 0, 1, 6, 1, 3),
	/** Lives in the lakes. */
	GIANT_OLM("Giant Olm", Temper.CALM, 0, 1, 8, 1, 2),
	RUTHERER("Rutherer", Temper.CALM, 1, 2, 7, 1, 3),
	CAVE_FLOATER("Cave Floater", Temper.CALM, 1, 2, 5, 2, 4),
	/** Calm until someone looks it in the eye. */
	REACHER("Reacher", Temper.CALM, 1, 2, 4, 1, 1),
	TROGLODYTE("Troglodyte", Temper.FIERCE, 0, 1, 9, 2, 4),
	CREEPER("", Temper.FIERCE, 0, 2, 5, 1, 1),
	CAVE_BEAR("Blind Cave Bear", Temper.FIERCE, 0, 1, 5, 1, 2),
	CAVE_CRAWLER("Voracious Cave Crawler", Temper.FIERCE, 1, 2, 8, 1, 3),
	CAVE_OGRE("Blind Cave Ogre", Temper.FIERCE, 1, 2, 5, 1, 2),
	GREEN_DEVOURER("Green Devourer", Temper.FIERCE, 1, 2, 7, 1, 2),
	HUNGRY_HEAD("Hungry Head", Temper.FIERCE, 2, 2, 7, 2, 4),
	GIANT_CAVE_SPIDER("Giant Cave Spider", Temper.DEADLY, 0, 1, 2, 1, 1),
	CAVE_DRAGON("Cave Dragon", Temper.DEADLY, 2, 2, 2, 1, 1);

	public enum Temper {
		/** Leaves people alone, unless they start it. */
		CALM,
		/** Attacks people. */
		FIERCE,
		/** So dangerous that there is never more than one around a player. */
		DEADLY
	}

	private final String title;
	private final Temper temper;
	private final int highest;
	private final int deepest;
	private final int weight;
	private final int fewest;
	private final int most;

	CavernBeast(String title, Temper temper, int highest, int deepest, int weight, int fewest, int most) {
		this.title = title;
		this.temper = temper;
		this.highest = highest;
		this.deepest = deepest;
		this.weight = weight;
		this.fewest = fewest;
		this.most = most;
	}

	/** Empty for those that keep Minecraft's name. */
	public String title() { return title; }
	public Temper temper() { return temper; }
	public boolean isCalm() { return temper == Temper.CALM; }
	public boolean swims() { return this == GIANT_OLM; }
	public boolean flies() { return this == GIANT_BAT || this == CAVE_FLOATER || this == HUNGRY_HEAD; }
	public boolean livesIn(int layer) { return layer >= highest && layer <= deepest; }
	public int fewest() { return fewest; }
	public int most() { return most; }

	public static List<CavernBeast> in(int layer) {
		return Stream.of(values()).filter(beast -> beast.livesIn(layer)).toList();
	}

	/**
	 * Who comes next in a layer. Swimmers are left out: they come where there is a lake.
	 *
	 * @param calm true for a calm one, false for one that attacks
	 * @param roll from 0 to 1
	 */
	public static CavernBeast pick(int layer, boolean calm, double roll) {
		List<CavernBeast> all = in(layer).stream().filter(beast -> beast.isCalm() == calm && !beast.swims()).toList();
		double left = roll * all.stream().mapToInt(beast -> beast.weight).sum();
		for (CavernBeast beast : all) {
			left -= beast.weight;
			if (left < 0) {
				return beast;
			}
		}
		return all.getLast();
	}

	/** The great beast of a layer, which a tribe may want gone. */
	public static CavernBeast terrorOf(int layer) {
		return layer == 2 ? CAVE_DRAGON : GIANT_CAVE_SPIDER;
	}
}
