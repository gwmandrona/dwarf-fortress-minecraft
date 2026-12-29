package io.github.gwmandrona.dfworlds.job;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Which jobs a town has to give. */
public final class Openings {
	/** A town in need pays this much more for the work that helps. */
	private static final double NEED = 1.5;

	/**
	 * What matters about a town.
	 *
	 * @param large      true for places large enough for a trading hall
	 * @param neighbors  true if there is another town that a letter could go to
	 * @param foodShort  true if it goes hungry
	 * @param metalShort true if its forges stand still
	 * @param atWar      true if an army marches for or against its people
	 */
	public record Town(int id, String race, boolean large, boolean tavern, boolean smith, boolean neighbors, boolean foodShort, boolean metalShort, boolean atWar) {
	}

	private Openings() {
	}

	/** Always the same for the same town until something changes there. The most urgent first. */
	public static List<Job> of(Town town) {
		// Goblins take what they want, and pay nobody.
		if (town.race.equals("GOBLIN")) {
			return List.of();
		}
		List<Job> first = new ArrayList<>(), others = new ArrayList<>();
		for (Job job : Job.values()) {
			if (isPossible(job, town)) {
				(need(job, town) > 1 || isTrade(job, town) ? first : others).add(job);
			}
		}
		first.sort((a, b) -> Double.compare(need(b, town), need(a, town)));
		Collections.shuffle(others, new Random(town.id * 7919L + 17));
		first.addAll(others);
		return List.copyOf(first.subList(0, Math.min(first.size(), town.large ? 6 : 3)));
	}

	private static boolean isPossible(Job job, Town town) {
		return switch (job) {
			// Elves do not wound the earth, and no tree dies for their forges.
			case MINER -> !town.race.equals("ELF");
			case SMITH -> town.smith && !town.race.equals("ELF");
			case COURIER -> town.neighbors;
			case INNKEEPER -> town.tavern;
			default -> true;
		};
	}

	/** What a people always has work for. */
	private static boolean isTrade(Job job, Town town) {
		return switch (town.race) {
			case "DWARF" -> job == Job.MINER;
			case "ELF" -> job == Job.HUNTER;
			default -> job == Job.FARMER;
		};
	}

	/** How much more the town pays for this work, or 1 on most days. */
	public static double need(Job job, Town town) {
		return switch (job) {
			case FARMER, HUNTER -> town.foodShort ? NEED : 1;
			case MINER, SMITH -> town.metalShort ? NEED : 1;
			case GUARD -> town.atWar ? NEED : 1;
			default -> 1;
		};
	}

	/** Why it pays more, or an empty string. */
	public static String reason(Job job, Town town) {
		return need(job, town) == 1 ? "" : switch (job) {
			case FARMER, HUNTER -> "The town goes hungry, so this pays more than usual.";
			case GUARD -> "There is a war on, so this pays more than usual.";
			default -> "The town has no metal, so this pays more than usual.";
		};
	}
}
