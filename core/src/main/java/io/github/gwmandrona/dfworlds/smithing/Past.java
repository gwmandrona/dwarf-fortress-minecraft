package io.github.gwmandrona.dfworlds.smithing;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * What a weapon or a piece of armor went through. Renown grows with every enemy, and more with a strong one. With enough of
 * it a thing earns a name, and later a trait against those whom it met most.
 *
 * @param name   what it earned, or an empty string
 * @param kills  enemies killed with a weapon. For armor, blows that it softened.
 * @param lines  the deeds worth telling, the oldest first
 * @param bearer who carried it last
 */
public record Past(String name, double renown, Map<Foe, Integer> kills, List<String> lines, String bearer) {
	public static final Past NONE = new Past("", 0, Map.of(), List.of(), "");

	/** Renown for a name, and for each level of the trait that deeds give. */
	public static final double NAMED = 30, FIRST = 60, SECOND = 200;
	/** For somebody whom history knows, or a beast of legend. */
	private static final double NOTABLE = 15;
	private static final double WEAKEST = 0.25, STRONGEST = 8;
	private static final int MOST_LINES = 5;

	public Past {
		kills = Map.copyOf(kills);
		lines = List.copyOf(lines);
	}

	/**
	 * Another enemy.
	 *
	 * @param strength 1 for an ordinary zombie
	 * @param notable  a name, or an empty string for somebody whom nobody knows
	 */
	public Past slew(Foe foe, double strength, String notable, String bearer, int year) {
		Past next = carriedBy(bearer, year);
		List<String> told = next.lines;
		double more = Math.clamp(strength, WEAKEST, STRONGEST);
		if (!notable.isEmpty()) {
			more += NOTABLE;
			told = with(told, "Slew " + notable + " in the year " + year + ".");
		}
		return new Past(name, renown + more, plus(foe), told, next.bearer);
	}

	/** Armor that took a blow. @param damage in health */
	public Past withstood(Foe foe, double damage, String bearer, int year) {
		Past next = carriedBy(bearer, year);
		return new Past(name, renown + damage / 20, plus(foe), next.lines, next.bearer);
	}

	private Map<Foe, Integer> plus(Foe foe) {
		Map<Foe, Integer> more = new EnumMap<>(Foe.class);
		more.putAll(kills);
		more.merge(foe, 1, Integer::sum);
		return more;
	}

	/** Only a change of hands is worth a line. */
	private Past carriedBy(String who, int year) {
		if (who.isEmpty() || who.equals(bearer)) {
			return this;
		}
		return new Past(name, renown, kills, bearer.isEmpty() ? lines : with(lines, who + " took it from " + bearer + " in the year " + year + "."), who);
	}

	private static List<String> with(List<String> lines, String line) {
		List<String> all = new ArrayList<>(lines);
		all.add(line);
		// The oldest is the most worth keeping, so the second oldest goes.
		if (all.size() > MOST_LINES) {
			all.remove(1);
		}
		return all;
	}

	public Past called(String earned) {
		return new Past(earned, renown, kills, lines, bearer);
	}

	/** True once it deserves a name and has none. */
	public boolean earnsName() {
		return name.isEmpty() && renown >= NAMED;
	}

	/** Whom it met most, or null. */
	public Foe mostly() {
		Foe most = null;
		for (Foe foe : Foe.values()) {
			if (foe.bane() != null && kills.getOrDefault(foe, 0) > (most == null ? 0 : kills.get(most))) {
				most = foe;
			}
		}
		return most;
	}

	/** The trait that it earned, or null. */
	public Grant earned() {
		Foe most = mostly();
		return renown < FIRST || most == null ? null : new Grant(most.bane(), renown < SECOND ? 1 : 2, Grant.DEEDS);
	}

	public int total() {
		return kills.values().stream().mapToInt(Integer::intValue).sum();
	}

	/** Such as "Killed 38: 20 of the dead, 18 beasts", or an empty string. */
	public String tally(boolean isArmor) {
		int all = total();
		if (all == 0) {
			return "";
		}
		if (isArmor) {
			return "Took " + all + (all == 1 ? " blow" : " blows");
		}
		List<String> parts = new ArrayList<>();
		for (Foe foe : Foe.values()) {
			if (kills.getOrDefault(foe, 0) > 0) {
				String whom = foe.words();
				parts.add(kills.get(foe) + " " + (kills.get(foe) == 1 && (foe == Foe.BEAST || foe == Foe.OTHER) ? whom.substring(0, whom.length() - 1) : whom));
			}
		}
		return "Killed " + (parts.size() == 1 ? parts.getFirst() : all + ": " + String.join(", ", parts));
	}

	/** A name that fits what it did, such as "Wyrmsplitter the Oath". */
	public String deserved(Arms arms, RandomGenerator random) {
		Foe most = mostly();
		String[] firsts = (most == null ? Foe.OTHER : most).names();
		return Smith.name(firsts[random.nextInt(firsts.length)], arms, random);
	}

	/** The past of something that was in use for long before anybody found it. */
	public static Past madeUp(String name, RandomGenerator random) {
		Foe[] foes = Foe.values();
		Map<Foe, Integer> kills = new EnumMap<>(Foe.class);
		double renown = NAMED;
		Foe main = foes[random.nextInt(Foe.OTHER.ordinal())];
		kills.put(main, 12 + random.nextInt(40));
		kills.merge(foes[random.nextInt(foes.length)], 1 + random.nextInt(9), Integer::sum);
		for (int count : kills.values()) {
			renown += count;
		}
		return new Past(name, renown, kills, List.of(), "");
	}
}
