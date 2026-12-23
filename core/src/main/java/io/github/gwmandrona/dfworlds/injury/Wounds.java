package io.github.gwmandrona.dfworlds.injury;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/** Every wound one person has, oldest first. Immutable, so it can be saved and synced safely. */
public record Wounds(List<Wound> list) {
	public static final Wounds NONE = new Wounds(List.of());
	/** Nobody gets more than this, however long the fight. */
	public static final int MOST = 4;
	/** However bad the legs are, a player can still get away. */
	private static final double MOST_SLOWED = 0.4;
	/** Under a healer's care a broken bone needs this many seconds. */
	private static final int HEALER_MENDS_IN = 5 * 60;

	public Wounds {
		list = List.copyOf(list);
	}

	/** A second blow to the same place opens the old wound again. */
	public Wounds with(Wound fresh) {
		List<Wound> next = new ArrayList<>(list);
		boolean known = next.removeIf(w -> w.part() == fresh.part() && w.kind() == fresh.kind());
		if (!known && next.size() >= MOST) {
			return this;
		}
		next.add(fresh);
		return new Wounds(next);
	}

	public Wounds after(int seconds) {
		return list.isEmpty() ? this : new Wounds(list.stream().map(w -> w.after(seconds)).filter(w -> w.healsIn() > 0).toList());
	}

	/** @param skill the dresser's, from 0 to 1 */
	public Wounds dress(BodyPart part, Wound.Kind kind, double skill) {
		return new Wounds(list.stream().map(w -> w.part() == part && w.kind() == kind ? w.dressed(skill) : w).toList());
	}

	/** Cuts are closed at once. Bones are set, and mend soon. */
	public Wounds underHealer() {
		return new Wounds(list.stream().filter(w -> w.kind() == Wound.Kind.FRACTURE)
			.map(w -> new Wound(w.part(), w.kind(), Math.min(w.healsIn(), HEALER_MENDS_IN), 0, true)).toList());
	}

	/** True if a healer can do something about them. */
	public boolean needHealer() {
		return !underHealer().equals(this);
	}

	public boolean isEmpty() {
		return list.isEmpty();
	}

	public boolean areBleeding() {
		return list.stream().anyMatch(Wound::isBleeding);
	}

	public List<Wound> untreated() {
		return list.stream().filter(w -> !w.treated()).toList();
	}

	/** Shares of the normal value, from 0 to 1. */
	public double walkingLoss() {
		return Math.min(MOST_SLOWED, sum(w -> w.part().isLeg(), Wound::strength));
	}

	public double strengthLoss() {
		return sum(w -> w.part() == BodyPart.SWORD_ARM, Wound::strength);
	}

	public double strikingLoss() {
		return sum(w -> w.part() == BodyPart.HEAD, Wound::strength);
	}

	/** In half hearts. */
	public int healthLoss() {
		return (int) sum(w -> true, Wound::healthLoss);
	}

	/** For how many ticks a blocked blow leaves the shield useless. */
	public int shieldDrop() {
		return list.stream().mapToInt(Wound::shieldDrop).max().orElse(0);
	}

	private double sum(Predicate<Wound> which, ToDoubleFunction<Wound> amount) {
		return list.stream().filter(which).mapToDouble(amount).sum();
	}

	/** Such as "broken left leg, bleeding head", or empty. */
	public String describe() {
		return list.stream().map(w -> w.title() + (w.treated() ? " (treated)" : "")).collect(Collectors.joining(", "));
	}
}
