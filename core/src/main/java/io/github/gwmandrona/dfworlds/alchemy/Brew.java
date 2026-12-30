package io.github.gwmandrona.dfworlds.alchemy;

import java.util.Optional;

/**
 * Something an alchemist made, with everything that matters for what it does.
 *
 * @param temper   empty if nothing stood out besides the strongest essence
 * @param twin     the second power of a {@link Temper#TWOFOLD} one
 * @param strength from 1 to 3
 * @param color    of the liquid
 */
public record Brew(Form form, Virtue virtue, Optional<Temper> temper, Optional<Virtue> twin, int strength, Grade grade, int color) {
	/** Seconds that a plain draught works, and that somebody hit by a flask or a blade suffers. */
	private static final int DRAUGHT = 120, FLASK = 8, OIL = 4;
	/** How long a second life waits at most is the same, but it only happens once. */
	private static final int SALVE_TIMES = 3;
	private static final int HITS = 15;
	private static final double RADIUS = 3;

	public boolean is(Temper wanted) { return temper.filter(wanted::equals).isPresent(); }

	public boolean isKind() { return form.isKind(); }

	/** Such as "Lasting Draught of Stoneflesh II". */
	public String title() {
		return temper.map(t -> t.title() + " ").orElse("") + form.title() + " of " + virtue.name(isKind()) + (strength == 1 ? "" : strength == 2 ? " II" : " III");
	}

	/** From 0, as Minecraft counts the strength of effects. */
	public int amplifier() {
		int level = strength - 1 + (is(Temper.FIERCE) || isKind() && is(Temper.VENOMOUS) ? 1 : 0) - (form == Form.SALVE ? 1 : 0);
		return Math.max(0, level);
	}

	/** Of the second power of a twofold one, which is weaker. */
	public int twinAmplifier() { return Math.max(0, amplifier() - 1); }

	/** @param skill the bonus of whoever made it, where 0.5 stands for half as long again */
	public int seconds(double skill) {
		double base = switch (form) {
			case DRAUGHT -> DRAUGHT;
			case SALVE -> DRAUGHT * SALVE_TIMES;
			case FLASK -> FLASK;
			case OIL -> OIL;
		};
		return (int) Math.round(base * grade.lasts() * (1 + skill) * (is(Temper.LASTING) ? 2 : is(Temper.FIERCE) ? 0.5 : 1));
	}

	/** How many hits an oil is good for. */
	public int hits() { return HITS * (is(Temper.PATIENT) ? 2 : 1); }

	/** How far a flask reaches, in blocks. */
	public double radius() { return RADIUS + 0.5 * (strength - 1) + (is(Temper.SPREADING) ? 2 : 0); }

	/** How many come out of one still. */
	public int yield() { return form.yield() * (is(Temper.GENEROUS) ? 2 : 1); }
}
