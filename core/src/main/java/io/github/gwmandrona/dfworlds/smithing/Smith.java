package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.random.RandomGenerator;

/** The person in a town who makes weapons and armor to order, and the terms of the work. */
public final class Smith {
	private static final int GROWN_UP = 18;
	/** For those whose job says they are smiths, when the export does not say how good they are. */
	private static final int BY_TRADE = 8;
	/** Someone who only helps out at the forge. */
	private static final int HELPER = 3;
	private static final int BASE_FEE = 4;
	private static final List<String> FIRSTS = List.of("Grave", "Dusk", "Ember", "Oath", "Thunder", "Raven", "Frost", "Blood", "Dawn", "Stone", "Iron", "Storm", "Night", "Bright", "Doom", "Ash");
	private static final List<String> EDGES = List.of("fang", "splitter", "song", "bite", "talon", "reaver", "edge", "thorn", "strike", "cleaver");
	private static final List<String> GUARDS = List.of("ward", "wall", "shell", "mantle", "bulwark", "watch", "hold", "hide", "brow", "gate");
	private static final List<String> HEADS = List.of("fall", "breaker", "toll", "maul", "knell", "crusher", "thunder", "fist");
	private static final List<String> THINGS = List.of("Oath", "Ember", "Silence", "Anvil", "Crown", "Hammer", "Lantern", "Promise", "Ruin", "Mountain", "Echo", "Tomb", "Dawn", "Vengeance");

	private Smith() {
	}

	/**
	 * Whoever is best at it. If nobody ever learned it, someone without an office does what they can, so that every town
	 * with people has a smith.
	 *
	 * @param people those who are there now
	 */
	public static Optional<HistoricalFigure> among(List<HistoricalFigure> people, Residents residents, int year) {
		return people.stream().filter(f -> year - f.birthYear() >= GROWN_UP)
			.min(Comparator.comparingInt((HistoricalFigure f) -> -level(f)).thenComparing(residents::isLeader).thenComparingInt(HistoricalFigure::id));
	}

	/** Their level of the metalsmith's skill, or what can be expected of them. */
	public static int level(HistoricalFigure figure) {
		String job = figure.associatedType() == null ? "" : figure.associatedType().toLowerCase(Locale.ROOT);
		if (job.equals(Families.ELDER)) return 0;
		boolean trained = job.contains("smith") || job.contains("armorer") || job.contains("metal");
		return Math.max(SkillSheet.of(figure).level(Skill.METALSMITH), trained ? BY_TRADE : HELPER);
	}

	/** Silver for the work alone. The bars are the customer's to bring. */
	public static int fee(int level, Metal metal, Arms arms, boolean respected) {
		int full = BASE_FEE + Math.min(level, SkillLevels.LEGENDARY) / 2 + arms.bars() + metal.fee();
		return respected ? full / 2 : full;
	}

	/** Work to order gets more care than work for the shelf, so it is never plain. */
	public static Quality toOrder(int level, RandomGenerator random) {
		return Quality.roll(level, random).atLeast(level >= BY_TRADE ? Quality.SUPERIOR : Quality.FINELY_CRAFTED);
	}

	/**
	 * What somebody's work is known for. Every smith leaves the same trait in all good work, so that it is worth asking
	 * where the best one for a task lives.
	 */
	public static Trait hand(int figure) {
		return Trait.values()[Math.floorMod((figure * 0x9E3779B1) >>> 7, 13)];
	}

	/** Such as "Duskfang the Oath of Ember". */
	public static String name(Arms arms, RandomGenerator random) {
		return name(pick(FIRSTS, random), arms, random);
	}

	static String name(String first, Arms arms, RandomGenerator random) {
		String last = pick(arms.isArmor() ? GUARDS : arms == Arms.HAMMER || arms == Arms.FLAIL ? HEADS : EDGES, random);
		String thing = pick(THINGS, random), other = pick(THINGS, random);
		return first + last + (thing.equals(other) ? " the " + thing : " the " + thing + " of " + other);
	}

	private static String pick(List<String> words, RandomGenerator random) {
		return words.get(random.nextInt(words.size()));
	}
}
