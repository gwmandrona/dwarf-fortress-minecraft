package io.github.gwmandrona.dfworlds.civic;

import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Something a ruler wants brought to them within a week. It follows from who they are and the date, so only what players
 * do about it has to be saved.
 *
 * @param item   Minecraft item id without its namespace
 * @param reward in emeralds
 * @param luxury true if it is for the ruler alone, and false for a mandate, which is for the town
 * @param until  the first day on which it is too late
 */
public record Demand(int rulerId, long week, String item, int count, int reward, boolean luxury, long until) {
	public static final int WEEK = 7;
	/** How long someone waits for their punishment after a mandate nobody met. */
	private static final int GRACE = 3;

	private record Want(String item, int count, int reward) {
	}

	private static final List<Want> LUXURIES = List.of(new Want("painting", 3, 5), new Want("lantern", 4, 5), new Want("clock", 1, 7),
		new Want("candle", 4, 5), new Want("bookshelf", 2, 6), new Want("flower_pot", 4, 4), new Want("gold_ingot", 4, 8),
		new Want("glass_pane", 16, 4), new Want("armor_stand", 2, 4), new Want("cake", 1, 5));
	private static final List<Want> WORKS_OF_DWARVES = List.of(new Want("iron_pickaxe", 2, 9), new Want("iron_sword", 2, 8), new Want("bucket", 3, 9),
		new Want("stone_bricks", 32, 5), new Want("coal", 24, 6), new Want("barrel", 4, 5));
	private static final List<Want> WORKS_OF_ELVES = List.of(new Want("bow", 2, 5), new Want("arrow", 32, 7), new Want("bone_meal", 16, 5),
		new Want("honeycomb", 6, 6), new Want("sweet_berries", 24, 5));
	private static final List<Want> WORKS = List.of(new Want("bread", 16, 6), new Want("leather", 10, 6), new Want("shield", 2, 6),
		new Want("white_wool", 12, 5), new Want("torch", 48, 5), new Want("iron_hoe", 2, 6));

	/** What this ruler wants on this day, or null in the weeks when they are content. */
	public static Demand on(int rulerId, String race, long day) {
		return inWeek(rulerId, race, week(rulerId, day));
	}

	/** Not every ruler starts the week on the same day. */
	static long week(int rulerId, long day) {
		return Math.floorDiv(day + offset(rulerId), (long) WEEK);
	}

	private static int offset(int rulerId) {
		return Math.floorMod(rulerId * 3, WEEK);
	}

	private static Demand inWeek(int rulerId, String race, long week) {
		Random random = new Random(rulerId * 0x9E3779B97F4A7C15L ^ week * 0xD1342543DE82EF95L);
		// The first numbers of similar seeds are alike.
		random.nextInt();
		if (random.nextInt(4) == 0) return null;
		boolean luxury = random.nextBoolean();
		List<Want> wants = luxury ? LUXURIES : switch (race.toUpperCase(Locale.ROOT)) {
			case "DWARF" -> WORKS_OF_DWARVES;
			case "ELF" -> WORKS_OF_ELVES;
			default -> WORKS;
		};
		Want want = wants.get(random.nextInt(wants.size()));
		return new Demand(rulerId, week, want.item(), want.count(), want.reward(), luxury, (week + 1) * WEEK - offset(rulerId));
	}

	/**
	 * The mandate that ran out a few days ago, for which someone is about to be punished if it was not met. Null if there is
	 * none. Nobody is punished for what happened before the world began.
	 */
	public static Demand lapsed(int rulerId, String race, long day) {
		long before = week(rulerId, day) - 1;
		Demand demand = inWeek(rulerId, race, before);
		return demand == null || demand.luxury() || demand.until() < WEEK || day - demand.until() >= GRACE ? null : demand;
	}

	/** Which of so many townspeople gets the blame. */
	public int blames(int people) {
		return new Random(rulerId * 31L + week).nextInt(people);
	}

	/** What buys them free. */
	public int bail() {
		return reward;
	}

	/** For saving. */
	public String key() {
		return rulerId + ":" + week;
	}

	/** The demand behind a saved key, or null if it is not one. */
	public static Demand of(String key, String race) {
		String[] parts = key.split(":");
		try {
			return parts.length == 2 ? inWeek(Integer.parseInt(parts[0]), race, Long.parseLong(parts[1])) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static int rulerOf(String key) {
		int colon = key.indexOf(':');
		return colon < 0 ? -1 : Integer.parseInt(key.substring(0, colon));
	}

	/** Such as "3 days". */
	public String timeLeft(long day) {
		long days = until - day;
		return days <= 1 ? "today" : "within " + days + " days";
	}
}
