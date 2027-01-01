package io.github.gwmandrona.dfworlds.society;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** What people do between the things they need, so that nobody wanders about for nothing. */
public enum Pastime {
	/** At their workbench. */
	WORK(700, 1200),
	/** In a circle with others on the square. */
	GATHER(500, 900),
	/** To have a look at one of the sights of the town. */
	STROLL(100, 240),
	/** Sweeping, and watching who passes. */
	DOORSTEP(300, 600),
	/** In a garden or a field. */
	GARDEN(500, 900),
	/** Looking over what there is to buy. */
	SHOP(240, 440),
	/** At home, or in some other house where they are welcome. */
	INDOORS(400, 900);

	private static final int MORNING = 1_000, AFTERNOON = 8_500, NIGHT = 12_500, DAWN = 23_000;

	private final int least, most;

	Pastime(int least, int most) {
		this.least = least;
		this.most = most;
	}

	/** Ticks they stay at it. */
	public int stay(Nature nature, int luck) { return least + Math.floorMod(luck, most - least) * (150 - nature.lively()) / 150; }

	public boolean isOutside() { return this == GATHER || this == STROLL || this == DOORSTEP || this == GARDEN; }

	/** True at the hours when people belong in a house. */
	public static boolean isNight(int time) { return time >= NIGHT && time < DAWN; }

	/**
	 * @param possible what there is a place for here
	 * @param time     of day, in ticks since sunrise
	 * @param wet      true while it rains or snows
	 * @param luck     any number. The same one always gives the same answer.
	 */
	public static Pastime pick(Nature nature, Set<Pastime> possible, int time, boolean wet, int luck) {
		if (isNight(time)) return INDOORS;
		Map<Pastime, Integer> likes = new EnumMap<>(Pastime.class);
		boolean working = time >= MORNING && time < AFTERNOON;
		likes.put(WORK, working ? 34 : 4);
		likes.put(GATHER, (working ? 14 : 34) * (40 + nature.warm()) / 90);
		likes.put(STROLL, 12 * (30 + nature.lively() + nature.curious()) / 130);
		likes.put(DOORSTEP, working ? 12 : 18);
		likes.put(GARDEN, working ? 16 : 6);
		likes.put(SHOP, 10 * (50 + nature.curious()) / 100);
		likes.put(INDOORS, working ? 7 : 12);
		likes.keySet().removeIf(p -> !possible.contains(p) || wet && p.isOutside());
		int sum = likes.values().stream().mapToInt(Integer::intValue).sum();
		if (sum == 0) return INDOORS;
		int left = Math.floorMod(luck, sum);
		for (Map.Entry<Pastime, Integer> one : likes.entrySet()) {
			left -= one.getValue();
			if (left < 0) return one.getKey();
		}
		return INDOORS;
	}
}
