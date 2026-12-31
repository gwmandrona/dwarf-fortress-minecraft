package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.coin.Prices;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** What there is to do in each job today. */
public final class Offers {
	/** Kinds of enemies for {@link Kind#HUNT}. */
	public static final String MONSTERS = "monsters", SPIDERS = "spiders", PREDATORS = "predators";
	/** Where a letter goes, for {@link Kind#DELIVER}. */
	public static final String NEAR = "near", FAR = "far";

	/** A task and who may have it. */
	private record Idea(Rank from, Draft draft) {
	}

	private Offers() {
	}

	/**
	 * As many different tasks as this rank can choose from. The first one is always what only this job has, and whoever is
	 * an expert has a special order at the end.
	 */
	public static List<Draft> of(Job job, Rank rank, Openings.Town town, Random random) {
		List<Idea> ideas = ideas(job, town);
		ideas.removeIf(idea -> idea.from.compareTo(rank) > 0);
		List<Draft> all = new ArrayList<>(ideas.stream().map(Idea::draft).toList());
		List<Draft> offers = new ArrayList<>();
		offers.add(all.removeFirst());
		Collections.shuffle(all, random);
		offers.addAll(all.subList(0, Math.min(all.size(), rank.choices() - 1)));
		if (rank.compareTo(Rank.EXPERT) >= 0) {
			offers.set(offers.size() - 1, offers.getLast().asSpecial());
		}
		return List.copyOf(offers);
	}

	private static List<Idea> ideas(Job job, Openings.Town town) {
		boolean dwarven = town.race().equals("DWARF"), elven = town.race().equals("ELF");
		List<Idea> ideas = new ArrayList<>();
		switch (job) {
			case MINER -> {
				add(ideas, Rank.APPRENTICE, Kind.PROSPECT, "ore", 3, Prices.JOB_PROSPECT_COPPER, "Look for new veins",
					"Nobody knows any more what lies in the ground around here. Break into veins of different kinds of ore within a day's walk, and keep what comes out.");
				goods(ideas, Rank.APPRENTICE, "raw_iron", 16, "Iron ore for the forge", "The smelters are cold. Raw iron, straight from the rock.");
				goods(ideas, Rank.APPRENTICE, "coal", 32, "Coal for the winter", "Every hearth in town wants coal, and so does the forge.");
				goods(ideas, Rank.APPRENTICE, dwarven ? "cobbled_deepslate" : "cobblestone", 192, "Stone for the walls", "The masons sit on their hands. They need good rough stone, and a lot of it.");
				goods(ideas, Rank.APPRENTICE, "raw_copper", 48, "Copper ore", "Pots, pipes and roofs. Copper goes into everything.");
				goods(ideas, Rank.JOURNEYMAN, "dfworlds:raw_tin", 16, "Tin for bronze", "Without tin, copper stays copper. We want to cast bronze again.");
				goods(ideas, Rank.JOURNEYMAN, "raw_gold", 8, "Gold for the crown", "Somebody important wants something shiny. I do not ask.");
				goods(ideas, Rank.JOURNEYMAN, "lapis_lazuli", 24, "Blue stone", "The painters are out of blue, and the priests complain.");
				goods(ideas, Rank.EXPERT, "diamond", 3, "Diamonds", "A few good stones, not too small. You know where to look.");
				goods(ideas, Rank.EXPERT, "obsidian", 12, "Black glass", "For the tomb of someone who asked for it. Mind the lava.");
			}
			case FARMER -> {
				String animal = elven ? "sheep" : dwarven ? "pig" : "cow";
				add(ideas, Rank.APPRENTICE, Kind.HERD, animal, 2, Prices.JOB_GOODS_COPPER, "Fresh blood for the herd",
					"The herd is getting old. Find some that belong to nobody, and lead them here alive.");
				if (dwarven) {
					goods(ideas, Rank.APPRENTICE, "dfworlds:plump_helmet", 32, "Plump helmets", "For the pot and for the still. Mostly for the still.");
				} else {
					goods(ideas, Rank.APPRENTICE, "wheat", 48, "Wheat for the mill", "The mill stands still. Bring us grain.");
				}
				goods(ideas, Rank.APPRENTICE, "carrot", 48, "Carrots", "For the kitchens, and for one very spoiled donkey.");
				goods(ideas, Rank.APPRENTICE, "potato", 48, "Potatoes", "They keep all winter. That is all I ask of them.");
				goods(ideas, Rank.APPRENTICE, "bread", 16, "Bread for the poor", "There are people here who do not say that they are hungry.");
				add(ideas, Rank.JOURNEYMAN, Kind.HERD, "chicken", 4, Prices.JOB_GOODS_COPPER, "Hens", "The fox came. Again. We need to begin anew.");
				goods(ideas, Rank.JOURNEYMAN, "pumpkin", 16, "Pumpkins for the feast", "It is no feast without them. The children count on it.");
				goods(ideas, Rank.JOURNEYMAN, "milk_bucket", 4, "Milk", "The cheesemaker ran dry. In buckets, please, and do not drink any on the way.");
				goods(ideas, Rank.EXPERT, "honeycomb", 24, "Wax for the temple", "Candles, hundreds of them. The bees will not like it.");
			}
			case HUNTER -> {
				add(ideas, Rank.APPRENTICE, Kind.TRACK, "wolf", 3, Prices.JOB_TRACK_COPPER, "Track a killer",
					"Something kills far more than it eats. This is no ordinary wolf. Find its trail outside the town, follow it, and end this.");
				goods(ideas, Rank.APPRENTICE, "leather", 12, "Hides for the tanner", "Boots, belts and buckets. Everybody wants leather.");
				goods(ideas, Rank.APPRENTICE, "feather", 32, "Feathers", "For arrows and for pillows.");
				goods(ideas, Rank.APPRENTICE, elven ? "string" : "mutton", elven ? 24 : 16, elven ? "Bowstrings" : "Meat for the kitchens", elven ? "Good bows want good strings. Take them from the spiders. They have too much of it." : "Fresh, please. We will do the cooking.");
				add(ideas, Rank.APPRENTICE, Kind.HUNT, SPIDERS, 6, Prices.JOB_WATCH_COPPER, "Too many spiders", "The woods are full of webs, and the shepherds will not go out any more. Thin them out, not far from here.");
				add(ideas, Rank.JOURNEYMAN, Kind.TRACK, "bear", 4, Prices.JOB_TRACK_COPPER * 5 / 4, "Track a great bear", "It broke into two storehouses, walls and all. Its trail begins outside the town.");
				add(ideas, Rank.JOURNEYMAN, Kind.HUNT, PREDATORS, 4, Prices.JOB_WATCH_COPPER, "Keep them off the herds", "Wolves and bears come closer every year. Remind them who lives here.");
				goods(ideas, Rank.APPRENTICE, "dfworlds:sinew", 10, "Sinew for the bowyer", "Cut it out clean. You need a proper skinning knife for that, not whatever hangs on your belt.");
				goods(ideas, Rank.JOURNEYMAN, "dfworlds:venom_sac", 4, "Venom, still in the sac", "The healer makes a cure from it. Do not ask me how. And do not drop them.");
				goods(ideas, Rank.JOURNEYMAN, "dfworlds:fang", 5, "Teeth for the feast", "The young ones wear them at the feast, and tell everybody that they did it themselves.");
				goods(ideas, Rank.EXPERT, "rabbit_foot", 3, "Luck, by the foot", "For the gamblers. They swear by it, and they pay.");
			}
			case SMITH -> {
				craft(ideas, Rank.APPRENTICE, "iron_pickaxe", "A pick for %s", "%s breaks a pick every month, and says it is the pick.");
				craft(ideas, Rank.APPRENTICE, "iron_axe", "An axe for %s", "%s has wood to cut, and nothing to cut it with.");
				craft(ideas, Rank.APPRENTICE, "iron_sword", "A sword for %s", "%s sleeps badly these days. A sword over the bed would help.");
				craft(ideas, Rank.APPRENTICE, "iron_helmet", "A helmet for %s", "A stone fell on %s, and the next one may be bigger.");
				goods(ideas, Rank.APPRENTICE, "iron_ingot", 20, "Good iron bars", "Twenty bars. Dig them, smelt them or trade for them, I do not care.");
				goods(ideas, Rank.APPRENTICE, "copper_ingot", 40, "Copper bars", "For the coppersmith, who has begun to beat his own pots flat again.");
				craft(ideas, Rank.JOURNEYMAN, "iron_chestplate", "A breastplate for %s", "%s joins the guard this season. Their family wants to see them again.");
				goods(ideas, Rank.JOURNEYMAN, "dfworlds:bronze_ingot", 12, "Bronze bars", "Copper and tin, in the right measure. You know how it is done.");
				craft(ideas, Rank.EXPERT, "dfworlds:steel_sword", "Steel for %s", "%s wants steel, has the money for it, and would not take it from just anyone.");
				craft(ideas, Rank.EXPERT, "diamond_pickaxe", "A pick that lasts, for %s", "%s digs where iron gives up.");
			}
			case GUARD -> {
				add(ideas, Rank.APPRENTICE, Kind.PATROL, "", 4, Prices.JOB_PATROL_COPPER, "Walk the rounds", "Look in at a few places in town, and see to whatever is wrong there.");
				add(ideas, Rank.APPRENTICE, Kind.HUNT, MONSTERS, 8, Prices.JOB_WATCH_COPPER, "Stand the night watch", "They come out when the light goes. Keep them away from our walls.");
				goods(ideas, Rank.APPRENTICE, "arrow", 48, "Arrows for the wall", "An archer without arrows is only somebody standing on a wall.");
				add(ideas, Rank.JOURNEYMAN, Kind.WANTED, "", 2, Prices.JOB_OUTLAW_COPPER, "Break up a gang", "%s, and boasts about it in a camp not far from here. Go and put an end to it.");
				goods(ideas, Rank.JOURNEYMAN, "shield", 4, "Shields for the guard", "Ours are more hole than shield.");
			}
			case BOUNTY_HUNTER -> {
				add(ideas, Rank.APPRENTICE, Kind.WANTED, "", 1, Prices.JOB_OUTLAW_COPPER, "Wanted: %s", "%s. Dead or alive, but alive pays half as much again.");
				add(ideas, Rank.APPRENTICE, Kind.WANTED, "", 2, Prices.JOB_OUTLAW_COPPER + Prices.JOB_GANG_COPPER, "Wanted: %s", "%s, and has company. Dead or alive, but alive pays half as much again.");
				add(ideas, Rank.JOURNEYMAN, Kind.WANTED, "", 3, Prices.JOB_OUTLAW_COPPER + 2 * Prices.JOB_GANG_COPPER, "Wanted: %s", "%s, and leads others now. Dead or alive, but alive pays half as much again.");
			}
			case COURIER -> {
				add(ideas, Rank.APPRENTICE, Kind.DELIVER, NEAR, 1, Prices.JOB_LETTER_COPPER, "A letter for %s", "It is only across town, but the two do not speak to each other, so somebody has to carry it.");
				add(ideas, Rank.APPRENTICE, Kind.DELIVER, FAR, 1, Prices.JOB_LETTER_COPPER, "A letter for %s", "It has a way to go. %s pays you when it arrives.");
				add(ideas, Rank.JOURNEYMAN, Kind.DELIVER, FAR, 1, Prices.JOB_LETTER_COPPER * 2, "A parcel for %s", "Do not shake it, do not open it, and do not ask. %s pays you when it arrives.");
			}
			case INNKEEPER -> {
				add(ideas, Rank.APPRENTICE, Kind.SERVE, "", 4, Prices.JOB_TAVERN_COPPER, "Wait on the guests", "They come when you are ready. They never say plainly what they want, so listen, and be quick about it.");
				goods(ideas, Rank.APPRENTICE, "bread", 16, "Bread for the kitchen", "The baker is ill, and the guests are not.");
				goods(ideas, Rank.APPRENTICE, elven ? "sweet_berries" : "porkchop", elven ? 32 : 16, elven ? "Berries for the cellar" : "Pork for the spit", elven ? "They will be wine before the moon is full." : "The spit has been empty for days. People have begun to sing about it.");
				goods(ideas, Rank.APPRENTICE, "glass_bottle", 24, "Bottles", "People take them home and never bring them back.");
				add(ideas, Rank.JOURNEYMAN, Kind.SERVE, "", 6, Prices.JOB_TAVERN_COPPER * 3 / 2, "A full house", "Everybody comes tonight, and all of them at once.");
				goods(ideas, Rank.JOURNEYMAN, "honey_bottle", 8, "Honey for the mead", "Good mead is mostly patience, and honey.");
				goods(ideas, Rank.EXPERT, "cake", 2, "Cakes for a wedding", "One for each family. They would never share.");
			}
		}
		return ideas;
	}

	private static void add(List<Idea> ideas, Rank from, Kind kind, String what, int count, int labor, String title, String text) {
		ideas.add(new Idea(from, new Draft(kind, what, count, labor, false, title, text)));
	}

	private static void goods(List<Idea> ideas, Rank from, String item, int count, String title, String text) {
		add(ideas, from, Kind.BRING, item, count, Prices.JOB_GOODS_COPPER, title, text);
	}

	private static void craft(List<Idea> ideas, Rank from, String item, String title, String text) {
		add(ideas, from, Kind.CRAFT, item, 1, Prices.JOB_CRAFT_COPPER, title, text);
	}
}
