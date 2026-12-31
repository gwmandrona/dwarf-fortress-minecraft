package io.github.gwmandrona.dfworlds.kitchen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/** What somebody likes to eat, and what they cannot stand. Made up, and always the same for the same person. */
public record Palate(Fare loves, Fare hates) {
	public enum Verdict { HATED, FINE, LOVED }

	private static final int SEED = 0x5A17;

	/** @param figure the id of a person in history */
	public static Palate of(int figure, String people) {
		Random dice = new Random(figure * 40_503L + SEED);
		dice.nextInt();
		List<Fare> all = new ArrayList<>(List.of(Fare.MEAT, Fare.FISH, Fare.GRAIN, Fare.ROOT, Fare.MUSHROOM, Fare.FRUIT, Fare.SWEET, Fare.DAIRY, Fare.SPICE));
		// Elves eat nothing that had a face. Half of all dwarves are what you would expect.
		if (people.equalsIgnoreCase("ELF")) {
			all.remove(Fare.MEAT);
			all.remove(Fare.FISH);
			return new Palate(all.get(dice.nextInt(all.size())), Fare.MEAT);
		}
		Fare loves = people.equalsIgnoreCase("DWARF") && dice.nextBoolean() ? Fare.MUSHROOM : people.equalsIgnoreCase("GOBLIN") ? Fare.MEAT : all.get(dice.nextInt(all.size()));
		all.remove(loves);
		return new Palate(loves, all.get(dice.nextInt(all.size())));
	}

	/** What they love makes up for the rest, except that an elf never forgives meat. */
	public Verdict of(Collection<Fare> fares) {
		if (hates == Fare.MEAT && fares.contains(Fare.MEAT)) return Verdict.HATED;
		return fares.contains(loves) ? Verdict.LOVED : fares.contains(hates) ? Verdict.HATED : Verdict.FINE;
	}

	public String words() { return "At table I like " + loves.title() + ", and cannot stand " + hates.title() + "."; }
}
