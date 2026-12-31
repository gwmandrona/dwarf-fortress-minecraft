package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** What is kept in shops, taverns and hoards. The same place always holds the same things. */
public final class Goods {
	/** Things that belonged to the dead, in one hoard. */
	private static final int MAX_KEEPSAKES = 4;

	/**
	 * @param item item id, without a namespace for Minecraft's own
	 * @param name a name of its own, or an empty string
	 * @param lore a line about its past, or an empty string
	 */
	public record Stack(String item, int count, String name, String lore) {
		static Stack of(String item, int count) {
			return new Stack(item, count, "", "");
		}
	}

	private record Kind(String item, int most, String name) {
		static Kind of(String item, int most) {
			return new Kind(item, most, "");
		}

		static Kind drink(String name) {
			return new Kind("honey_bottle", 6, name);
		}
	}

	private Goods() {}

	/** The creature id of the people who hold a site, or who founded it. */
	public static String peopleOf(History history, Site site) {
		return history.entity(site.ownerId()).or(() -> history.entity(site.civId())).map(Entity::race).orElse("HUMAN")
			.toUpperCase(Locale.ROOT);
	}

	/**
	 * The civilization that holds a site or founded it. A town's own government is part of one. Groups outside any
	 * civilization stand for themselves. -1 if nobody ever held it.
	 */
	public static int civilizationOf(History history, Site site) {
		int group = site.ownerId() >= 0 ? site.ownerId() : site.civId();
		Entity civilization = WorldLookup.civilizationOf(history.world(), history.world().entity(group));
		return civilization == null ? group : civilization.id();
	}

	/**
	 * The villager profession, as an id without its namespace, that suits a job from the export. Empty for people
	 * without one, such as children and nobles. Soldiers sell the kind of weapon they know.
	 */
	public static String tradeOf(String job) {
		String j = job == null ? "" : job.toLowerCase(Locale.ROOT).replace('_', ' ');
		if (has(j, "weaponsmith", "sword", "axe", "hammer", "mace", "spear", "pike", "lasher", "wrestler", "recruit", "guard")) return "weaponsmith";
		if (has(j, "armorer", "armorsmith")) return "armorer";
		if (has(j, "bow", "ranger", "hunter", "wood", "carpenter")) return "fletcher";
		if (has(j, "leather", "tanner")) return "leatherworker";
		if (has(j, "weaver", "cloth", "dyer", "spinner", "shearer")) return "shepherd";
		if (has(j, "miner", "mason", "stone", "engraver", "gem", "architect", "potter")) return "mason";
		if (has(j, "smith", "metal", "mechanic", "furnace", "engineer")) return "toolsmith";
		if (has(j, "fish")) return "fisherman";
		if (has(j, "tavern", "butcher", "cook", "brewer", "animal")) return "butcher";
		if (has(j, "farm", "plant", "herbalist", "miller", "cheese")) return "farmer";
		if (has(j, "priest", "monk", "prophet", "pilgrim", "doctor", "surgeon", "alchemist")) return "cleric";
		if (has(j, "schol", "scribe", "poet", "philosopher", "historian", "mathematic", "bard", "astronom", "chemist", "necromancer")) return "librarian";
		if (has(j, "trader", "merchant", "peddler", "clerk", "bookkeep", "broker", "geograph", "scout")) return "cartographer";
		return "";
	}

	/** The profession for a person's job, or for what they do best if the export names no job for them. */
	public static String tradeOf(HistoricalFigure figure) {
		// Those who handed on their work no longer do it, however good they were.
		if (Families.ELDER.equals(figure.associatedType()) || Families.CHILD.equalsIgnoreCase(figure.associatedType())) return "";
		String job = tradeOf(figure.associatedType());
		if (!job.isEmpty()) return job;
		SkillSheet skills = SkillSheet.of(figure);
		Skill best = Arrays.stream(Skill.values()).filter(s -> s.group() == Skill.Group.EVERYDAY && !professionFor(s).isEmpty())
			.max(Comparator.comparingInt(skills::experience)).orElseThrow();
		return skills.level(best) > 0 ? professionFor(best) : "";
	}

	private static String professionFor(Skill skill) {
		return switch (skill) {
			case MINER -> "mason";
			case WOOD_CUTTER -> "fletcher";
			case GROWER -> "farmer";
			case FISHERMAN -> "fisherman";
			case COOK -> "butcher";
			case METALSMITH -> "toolsmith";
			case APPRAISER -> "cartographer";
			default -> "";
		};
	}

	private static boolean has(String job, String... words) {
		return Arrays.stream(words).anyMatch(job::contains);
	}

	/** One barrel in a tavern or on a market. */
	public static List<Stack> barrel(TownPlan.Use use, String race, long seed) {
		List<Kind> kinds = use == TownPlan.Use.TAVERN ? tavern(race) : market(race);
		Random random = new Random(seed * 0x9E3779B97F4A7C15L);
		List<Stack> stacks = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			Kind kind = kinds.get(random.nextInt(kinds.size()));
			stacks.add(new Stack(kind.item(), 1 + random.nextInt(kind.most()), kind.name(), ""));
		}
		return stacks;
	}

	/** What the people of a guild keep at hand. Little enough that nobody lives on it. */
	public static List<Stack> guildChest(Craft craft, long seed) {
		List<Kind> kinds = switch (craft) {
			case ALCHEMISTS -> List.of(Kind.of("glass_bottle", 4), Kind.of("charcoal", 6), Kind.of("glowstone_dust", 3), Kind.of("paper", 5), Kind.of("sugar", 5));
			case SMITHS -> List.of(Kind.of("coal", 8), Kind.of("iron_nugget", 9), Kind.of("leather", 2), Kind.of("flint", 4), Kind.of("copper_ingot", 3));
			case HUNTERS -> List.of(Kind.of("arrow", 12), Kind.of("string", 4), Kind.of("leather", 3), Kind.of("cooked_beef", 3), Kind.of("feather", 6));
			case THIEVES -> List.of(Kind.of("torch", 8), Kind.of("bread", 4), Kind.of("string", 3), Kind.of("gold_nugget", 3), Kind.of("black_dye", 2));
		};
		Random random = new Random(seed * 0x9E3779B97F4A7C15L);
		return kinds.stream().map(kind -> new Stack(kind.item(), 1 + random.nextInt(kind.most()), kind.name(), "")).toList();
	}

	private static List<Kind> tavern(String race) {
		return switch (race) {
			case "DWARF" -> List.of(Kind.drink("Dwarven Wine"), Kind.drink("Dwarven Ale"), Kind.drink("Dwarven Rum"),
				Kind.of("cooked_beef", 6), Kind.of("brown_mushroom", 12), Kind.of("bread", 8));
			case "ELF" -> List.of(Kind.drink("Strawberry Wine"), Kind.drink("Sunshine"), Kind.of("sweet_berries", 16),
				Kind.of("apple", 10), Kind.of("honeycomb", 4));
			case "GOBLIN" -> List.of(Kind.drink("Swamp Whiskey"), Kind.of("beef", 6), Kind.of("rotten_flesh", 8), Kind.of("bone", 6));
			default -> List.of(Kind.drink("Longland Beer"), Kind.drink("Mead"), Kind.of("bread", 10), Kind.of("cooked_porkchop", 6),
				Kind.of("baked_potato", 10));
		};
	}

	private static List<Kind> market(String race) {
		return switch (race) {
			case "DWARF" -> List.of(Kind.of("iron_ingot", 8), Kind.of("coal", 16), Kind.of("iron_pickaxe", 1), Kind.of("gold_ingot", 4),
				Kind.of("redstone", 8), Kind.of("iron_axe", 1), Kind.of("dfworlds:tin_ingot", 6), Kind.of("dfworlds:steel_ingot", 3));
			case "ELF" -> List.of(Kind.of("bow", 1), Kind.of("arrow", 16), Kind.of("oak_sapling", 6), Kind.of("string", 10), Kind.of("leather", 6));
			case "GOBLIN" -> List.of(Kind.of("iron_nugget", 16), Kind.of("leather", 6), Kind.of("string", 10), Kind.of("stone_axe", 1));
			default -> List.of(Kind.of("white_wool", 8), Kind.of("leather", 8), Kind.of("wheat", 16), Kind.of("iron_ingot", 4), Kind.of("paper", 10),
				Kind.of("dfworlds:copper_coin", 12), Kind.of("dfworlds:tin_ingot", 6), Kind.of("dfworlds:bronze_ingot", 4));
		};
	}

	/**
	 * What lies in a lair, tomb, ruin or bandit camp: some wealth, and things that belonged to those who died there or
	 * were killed by what lives there. Empty for a town that is still lived in.
	 */
	public static List<Stack> hoard(History history, Site site) {
		SiteFate fate = SiteFate.of(history, site);
		boolean camp = Outlaws.isCamp(site);
		if (fate.kind() == SiteFate.Kind.STANDING && !camp) return List.of();
		List<HistoricalEvent> deaths = new ArrayList<>();
		history.eventsAt(site.id()).stream().filter(e -> e.isType("hf died")).forEach(deaths::add);
		for (HistoricalFigure owner : history.livingAt(site.id())) deaths.addAll(history.killsBy(owner.id()));
		List<HistoricalEvent> known = deaths.stream().distinct().filter(e -> history.figure(History.id(e, History.VICTIM)).isPresent())
			.sorted(History.ORDER.reversed()).limit(MAX_KEEPSAKES).toList();

		Random random = new Random(site.id() * 0xD1342543DE82EF95L);
		// The more a beast has killed, the richer it is. Ruins were mostly emptied by whoever ruined them.
		int wealth = fate.kind().ruined() ? 1 : 2 + Math.min(deaths.size(), 6);
		List<Stack> stacks = new ArrayList<>();
		stacks.add(Stack.of("gold_ingot", wealth * 2 + random.nextInt(4)));
		stacks.add(Stack.of("iron_ingot", wealth + random.nextInt(4)));
		if (wealth > 1) stacks.add(Stack.of("dfworlds:silver_coin", wealth * 4 + random.nextInt(8)));
		if (wealth > 3) stacks.add(Stack.of("diamond", wealth / 2));
		Teller teller = new Teller(history);
		for (HistoricalEvent death : known) {
			HistoricalFigure victim = history.figure(History.id(death, History.VICTIM)).orElseThrow();
			String[] thing = keepsake(victim.associatedType());
			stacks.add(new Stack(thing[0], 1, Names.title(victim.name()) + "'s " + thing[1], teller.tell(death).orElse("")));
		}
		return stacks;
	}

	/** What was laid in somebody's grave. */
	public static List<Stack> gifts(HistoricalFigure dead, Random random) {
		String[] thing = keepsake(dead.associatedType());
		return List.of(Stack.of("dfworlds:silver_coin", 3 + random.nextInt(5)), Stack.of("gold_ingot", 1 + random.nextInt(2)),
			new Stack(thing[0], 1, Names.title(dead.name()) + "'s " + thing[1], "Laid in the grave in the year " + dead.deathYear() + "."));
	}

	/** What those before left on the way down, and can be of use there. */
	public static List<Stack> cache(Random random) {
		List<Stack> all = new ArrayList<>(List.of(Stack.of("bread", 2 + random.nextInt(4)), Stack.of("torch", 6 + random.nextInt(8)), Stack.of("arrow", 5 + random.nextInt(10))));
		if (random.nextInt(2) == 0) all.add(Stack.of("golden_apple", 1));
		all.add(Stack.of("dfworlds:silver_coin", 2 + random.nextInt(4)));
		return all;
	}

	/** An item and a word for it that suit the profession. */
	private static String[] keepsake(String profession) {
		String p = profession == null ? "" : profession.toLowerCase(Locale.ROOT);
		if (p.contains("axe") || p.contains("wood")) return new String[] {"iron_axe", "Axe"};
		if (p.contains("bow") || p.contains("ranger") || p.contains("hunter")) return new String[] {"bow", "Bow"};
		if (p.contains("sword") || p.contains("hammer") || p.contains("mace") || p.contains("spear") || p.contains("pike") || p.contains("lash")) {
			return new String[] {"iron_sword", "Blade"};
		}
		if (p.contains("miner") || p.contains("mason") || p.contains("smith")) return new String[] {"iron_pickaxe", "Pick"};
		if (p.contains("scholar") || p.contains("priest") || p.contains("scribe")) return new String[] {"book", "Book"};
		if (p.contains("farmer") || p.contains("planter")) return new String[] {"iron_hoe", "Hoe"};
		return new String[] {"gold_nugget", "Ring"};
	}
}
