package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.hunt.Part;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntUnaryOperator;

/** The work in a house of a guild. It follows from the house and the day, so nothing of it is saved. */
public final class GuildBoard {
	/** Days until there is new work. */
	public static final int DAYS = 3;
	private static final List<String> FORMS = List.of("sword", "axe", "pickaxe", "helmet", "chestplate", "leggings", "boots", "shovel");
	private static final List<Part> EASY = List.of(Part.SINEW, Part.FANG, Part.GREAT_BONE, Part.THICK_HIDE, Part.MARROW, Part.SLIME_CORE), HARD = List.of(Part.CLAW, Part.HORN, Part.VENOM_SAC, Part.GREAT_FEATHER, Part.CHITIN);

	private record Supply(String item, int count, int pay) {}

	private GuildBoard() {}

	private static List<Supply> supplies(Craft craft) {
		return switch (craft) {
			case ALCHEMISTS -> List.of(new Supply("minecraft:glass_bottle", 12, 3), new Supply("minecraft:charcoal", 24, 3), new Supply("minecraft:redstone", 16, 4), new Supply("minecraft:honeycomb", 6, 4), new Supply("minecraft:brown_mushroom", 12, 3));
			case SMITHS -> List.of(new Supply("minecraft:coal", 32, 4), new Supply("minecraft:raw_iron", 16, 5), new Supply("minecraft:raw_copper", 24, 4), new Supply("minecraft:leather", 8, 3), new Supply("minecraft:flint", 16, 3));
			case HUNTERS -> List.of(new Supply("minecraft:arrow", 32, 4), new Supply("minecraft:string", 16, 4), new Supply("minecraft:leather", 10, 4), new Supply("minecraft:feather", 16, 3), new Supply("minecraft:bone", 16, 3));
			case THIEVES -> List.of(new Supply("minecraft:string", 12, 3), new Supply("minecraft:candle", 6, 3), new Supply("minecraft:ink_sac", 6, 3), new Supply("minecraft:iron_nugget", 32, 3), new Supply("minecraft:gunpowder", 8, 4));
		};
	}

	/**
	 * @param period  counts up every {@link #DAYS} days
	 * @param rival   how the rival stands, or null
	 * @param virtues what can be brewed in this world
	 * @param reach   how far a town is from this house, in world tiles
	 */
	public static List<GuildTask> tasks(Chapter chapter, Chapter rival, int site, long period, GuildRank rank, List<Virtue> virtues, IntUnaryOperator reach) {
		Guild guild = chapter.guild();
		Random dice = new Random((guild.id() * 7_349L + site * 31L + period) * 0x9E3779B97F4A7C15L);
		List<GuildTask> tasks = new ArrayList<>();
		String id = guild.id() + "/" + site + "/" + period + "/";
		boolean skilled = rank.atLeast(GuildRank.FELLOW);
		tasks.add(craft(chapter, site, id + 0, false, dice, virtues));
		// Always made, so that a higher rank changes nothing else.
		GuildTask harder = craft(chapter, site, id + 1, true, dice, virtues);
		if (skilled) tasks.add(harder);
		Supply supply = supplies(guild.craft()).get(dice.nextInt(5));
		tasks.add(new GuildTask(id + 2, GuildTask.Kind.SUPPLY, guild.id(), site, supply.item(), supply.count(), -1, pay(chapter, supply.pay()), 6, null));
		List<Integer> others = chapter.houses().stream().filter(h -> h != site).toList();
		if (!others.isEmpty()) {
			int to = others.get(dice.nextInt(others.size()));
			tasks.add(new GuildTask(id + 3, GuildTask.Kind.LETTER, guild.id(), site, "", 1, to, pay(chapter, 3 + Math.min(9, reach.applyAsInt(to) / 2)), 10, null));
		}
		if (chapter.feud() && rival != null && rival.stands() && skilled) {
			tasks.add(new GuildTask(id + 4, GuildTask.Kind.LEDGER, guild.id(), site, "", 1, rival.houses().get(dice.nextInt(rival.houses().size())), pay(chapter, 12), 20, null));
		}
		return tasks;
	}

	private static GuildTask craft(Chapter chapter, int site, String id, boolean hard, Random dice, List<Virtue> virtues) {
		Guild guild = chapter.guild();
		int pay = pay(chapter, hard ? 10 : 6), honor = hard ? 14 : 9;
		return switch (guild.craft()) {
			case ALCHEMISTS -> new GuildTask(id, GuildTask.Kind.BREW, guild.id(), site, virtues.get(dice.nextInt(virtues.size())).name(), hard ? 2 : 1, -1, pay, honor, null);
			case SMITHS -> {
				String metal = !hard ? dice.nextInt(3) == 0 ? "dfworlds:bronze_" : "minecraft:iron_" : dice.nextBoolean() ? "dfworlds:steel_" : "dfworlds:bronze_";
				yield new GuildTask(id, GuildTask.Kind.FORGE, guild.id(), site, metal + FORMS.get(dice.nextInt(FORMS.size())), hard ? Quality.WELL_CRAFTED.ordinal() : 0, -1, pay, honor, null);
			}
			case HUNTERS -> new GuildTask(id, GuildTask.Kind.PART, guild.id(), site, (hard ? HARD.get(dice.nextInt(HARD.size())) : EASY.get(dice.nextInt(EASY.size()))).name(), hard ? 1 : 2, -1, pay, honor, null);
			case THIEVES -> new GuildTask(id, GuildTask.Kind.LOOT, guild.id(), site, "", hard ? 6 : 1, chapter.houses().get(dice.nextInt(chapter.houses().size())), pay(chapter, hard ? 8 : 5), honor, null);
		};
	}

	private static int pay(Chapter chapter, int silver) {
		int pay = Math.max(2, silver + chapter.guild().temper().pay());
		return chapter.wages() ? Math.round(pay * 1.25F) : pay;
	}

	/** What somebody has to do before the guild takes them as a prentice, or gives them a higher rank. It stays the same until they have done it. */
	public static GuildTask trial(Guild guild, int site, GuildRank rank, List<Virtue> virtues) {
		Random dice = new Random((guild.id() * 613L + rank.ordinal()) * 0x9E3779B97F4A7C15L);
		int step = rank.ordinal();
		String id = "trial/" + guild.id() + "/" + rank;
		return switch (guild.craft()) {
			case ALCHEMISTS -> new GuildTask(id, GuildTask.Kind.BREW, guild.id(), site, step == 0 ? "" : virtues.get(dice.nextInt(virtues.size())).name(), Math.max(1, step), -1, 0, 0, rank);
			case SMITHS -> new GuildTask(id, GuildTask.Kind.FORGE, guild.id(), site, "*_" + FORMS.get(dice.nextInt(FORMS.size())), step, -1, 0, 0, rank);
			case HUNTERS -> new GuildTask(id, GuildTask.Kind.PART, guild.id(), site, switch (rank) {
				case PRENTICE -> EASY.get(dice.nextInt(EASY.size())).name();
				case FELLOW -> HARD.get(dice.nextInt(HARD.size())).name();
				case WARDEN -> List.of(Part.PALE_EYE, Part.SHADOW_WISP, Part.EMBER_GLAND).get(dice.nextInt(3)).name();
				case MASTER -> dice.nextBoolean() ? Part.GREAT_HEART.name() : Part.WYRM_SCALE.name();
			}, step == 0 ? 2 : 1, -1, 0, 0, rank);
			case THIEVES -> new GuildTask(id, GuildTask.Kind.LOOT, guild.id(), site, "", step == 0 ? 1 : step == 1 ? 4 : step == 2 ? 7 : 16, -1, 0, 0, rank);
		};
	}
}
