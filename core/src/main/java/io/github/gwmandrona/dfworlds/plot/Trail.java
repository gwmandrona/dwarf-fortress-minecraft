package io.github.gwmandrona.dfworlds.plot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * What can be found out in one town about someone who hides there. Taken together, the clues fit nobody else in town, so
 * nobody ever has to guess. Clues are given to witnesses, and those who saw nothing know whom to ask.
 */
public final class Trail {
	/** @param traits every clue that would fit this person, the last resort {@link Clue.Kind#FACE} left out */
	public record Suspect(int id, String name, Set<Clue> traits) {
		public Suspect {
			traits = Set.copyOf(traits);
		}
	}

	/** Someone who saw something. */
	public record Witness(int id, Clue clue) {
	}

	/** One clue alone would make it too easy. */
	private static final int FEWEST = 2;

	private Trail() {
	}

	/**
	 * Lays a trail to one of these people.
	 *
	 * @param town everyone who lives there and could be suspected, the culprit included
	 * @return who knows what. With only a few people around, one may know two things. Empty if there are no others.
	 */
	public static List<Witness> lay(long seed, int culprit, Collection<Suspect> town) {
		Suspect wanted = town.stream().filter(s -> s.id() == culprit).findFirst().orElseThrow();
		List<Suspect> others = new ArrayList<>(town.stream().filter(s -> s.id() != culprit).toList());
		if (others.isEmpty()) return List.of();
		// Sets have no order of their own, and the same seed has to give the same trail.
		others.sort(Comparator.comparingInt(Suspect::id));
		Random random = new Random(seed);
		List<Clue> fitting = new ArrayList<>(wanted.traits().stream().sorted(Comparator.comparing(Clue::kind).thenComparing(Clue::value)).toList());
		Collections.shuffle(fitting, random);
		List<Clue> chosen = new ArrayList<>();
		List<Suspect> left = others;
		for (Clue clue : fitting) {
			// Each clue says something new, and the first few should leave somebody to wonder about.
			if (chosen.stream().anyMatch(c -> c.kind() == clue.kind())) continue;
			List<Suspect> after = left.stream().filter(s -> s.traits().contains(clue)).toList();
			if (after.size() == left.size()) continue;
			chosen.add(clue);
			left = after;
			if (left.isEmpty()) break;
		}
		for (Clue clue : fitting) {
			if (chosen.size() >= FEWEST) break;
			if (chosen.stream().noneMatch(c -> c.kind() == clue.kind())) chosen.add(clue);
		}
		if (!left.isEmpty() || chosen.size() < FEWEST) chosen.add(new Clue(Clue.Kind.FACE, wanted.name()));
		List<Suspect> witnesses = new ArrayList<>(others);
		Collections.shuffle(witnesses, random);
		List<Witness> trail = new ArrayList<>();
		for (int i = 0; i < chosen.size(); i++) trail.add(new Witness(witnesses.get(i % witnesses.size()).id(), chosen.get(i)));
		return trail;
	}

	/** Those who fit everything in these clues. */
	public static List<Suspect> fitting(Collection<Suspect> town, Collection<Clue> clues) {
		return town.stream().filter(s -> clues.stream().allMatch(c -> c.kind() == Clue.Kind.FACE ? c.value().equals(s.name()) : s.traits().contains(c))).toList();
	}
}
