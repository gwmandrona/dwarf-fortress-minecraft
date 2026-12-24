package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.creature.Reputation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What one civilization holds against a player, and how far the trial has come. Immutable.
 *
 * @param plea what the player said to it, which cannot be taken back
 */
public record Docket(List<Charge> charges, Plea plea) {
	public static final Docket CLEAN = new Docket(List.of(), Plea.NONE);
	/** Nobody reads a longer list. */
	private static final int LONGEST = 12;

	/** @param siteId where it happened, or -1 in the wilds */
	public record Charge(Reputation.Deed deed, int siteId, long day) {
		int gravity() {
			return switch (deed) {
				case MURDER -> 6;
				case NECROMANCY -> 4;
				case DESECRATION -> 3;
				case THEFT, ASSAULT -> 2;
				default -> 0;
			};
		}

		private String crime() {
			return switch (deed) {
				case MURDER -> "murder";
				case DESECRATION -> "breaking an altar";
				case NECROMANCY -> "raising the dead";
				case THEFT -> "theft";
				case ASSAULT -> "assault";
				default -> "a crime";
			};
		}
	}

	public enum Plea { NONE, ADMITTED, DENIED_AND_CONVICTED }

	public Docket {
		charges = List.copyOf(charges);
	}

	/** True for what a town brings to trial. Killing a soldier in a war is not such a thing. */
	public static boolean isCrime(Reputation.Deed deed) {
		return new Charge(deed, -1, 0).gravity() > 0;
	}

	public boolean isClean() {
		return charges.isEmpty();
	}

	public Docket add(Charge charge) {
		List<Charge> all = new ArrayList<>(charges);
		all.add(charge);
		// The worst are never forgotten.
		while (all.size() > LONGEST) all.remove(all.stream().min(Comparator.comparingInt(Charge::gravity)).orElseThrow());
		return new Docket(all, plea);
	}

	public Docket plead(Plea now) {
		return new Docket(charges, now);
	}

	public int gravity() {
		return charges.stream().mapToInt(Charge::gravity).sum();
	}

	public boolean hasMurder() {
		return charges.stream().anyMatch(c -> c.deed() == Reputation.Deed.MURDER);
	}

	/** The standing these crimes have cost, as a positive number. */
	public int cost() {
		return -charges.stream().mapToInt(c -> c.deed().change()).sum();
	}

	/** Such as "theft (2) and murder". */
	public String describe() {
		Map<String, Long> counts = charges.stream().collect(Collectors.groupingBy(Charge::crime, LinkedHashMap::new, Collectors.counting()));
		List<String> parts = counts.entrySet().stream().map(e -> e.getKey() + (e.getValue() > 1 ? " (" + e.getValue() + ")" : "")).toList();
		return parts.size() < 2 ? String.join("", parts)
			: String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
	}
}
