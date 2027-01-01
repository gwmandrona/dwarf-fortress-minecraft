package io.github.gwmandrona.dfworlds.doom;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** What it takes to make a town ready, or to make the thing that lays a {@link Doom} to rest. The same for everyone in a world. */
public record Goods(String item, String words, int count) {
	private static final List<List<Goods>> TOWN = List.of(
		List.of(new Goods("bread", "loaves of bread", 32), new Goods("baked_potato", "baked potatoes", 40), new Goods("cooked_beef", "steaks", 24), new Goods("cooked_mutton", "legs of mutton", 24)),
		List.of(new Goods("iron_ingot", "iron ingots", 16), new Goods("copper_ingot", "copper ingots", 32), new Goods("arrow", "arrows", 48), new Goods("leather", "hides of leather", 16)),
		List.of(new Goods("cobblestone", "cobblestones", 96), new Goods("oak_planks", "oak planks", 64), new Goods("torch", "torches", 48), new Goods("bricks", "blocks of bricks", 16)));

	/** One thing to eat, one to fight with and one to build with. */
	public static List<Goods> forTown(int doom, int site) {
		List<Goods> all = new ArrayList<>();
		int luck = (site * 31 + doom) * 0x9E3779B9 >>> 8;
		for (List<Goods> shelf : TOWN) {
			all.add(shelf.get(luck % shelf.size()));
			luck /= shelf.size();
		}
		return all;
	}

	public static List<Goods> forToken(Origin origin) {
		return switch (origin) {
			case BEAST -> List.of(new Goods("gold_ingot", "gold ingots", 8), new Goods("copper_ingot", "copper ingots", 16), new Goods("amethyst_shard", "amethyst shards", 8));
			case DEMON -> List.of(new Goods("obsidian", "blocks of obsidian", 8), new Goods("gold_ingot", "gold ingots", 6), new Goods("ink_sac", "ink sacs", 6));
			case SORCERER -> List.of(new Goods("gold_ingot", "gold ingots", 6), new Goods("diamond", "diamonds", 2), new Goods("string", "strings", 12));
			case KING -> List.of(new Goods("gold_ingot", "gold ingots", 12), new Goods("diamond", "diamonds", 2), new Goods("leather", "hides of leather", 6));
			case GOD -> List.of(new Goods("bread", "loaves of bread", 16), new Goods("gold_ingot", "gold ingots", 6), new Goods("honey_bottle", "bottles of honey", 4));
		};
	}

	/** Such as "32 loaves of bread, 16 iron ingots and 48 torches". */
	public static String tell(List<Goods> goods) {
		String all = goods.stream().map(g -> g.count + " " + g.words).collect(Collectors.joining(", "));
		int last = all.lastIndexOf(", ");
		return last < 0 ? all : all.substring(0, last) + " and " + all.substring(last + 2);
	}
}
