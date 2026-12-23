package io.github.gwmandrona.dfworlds.injury;

import java.util.function.DoubleSupplier;

/** Decides whether a hit leaves a lasting wound, and which. */
public enum Blow {
	/** Blades, points and arrows. */
	SHARP(0.85),
	/** Maces, and creatures of great weight. */
	HEAVY(0.15),
	/** Fists, teeth and claws. */
	NATURAL(0.6),
	/** Always a leg. */
	FALL(0),
	EXPLOSION(0.4);

	/** Half hearts lost, after armor. Lighter hits never wound. */
	static final float LEAST_DAMAGE = 4;
	private static final double CHANCE_PER_DAMAGE = 0.06;
	private static final double HIGHEST_CHANCE = 0.6;

	/** The share of wounds that are cuts. The rest are broken bones. */
	private final double cuts;

	Blow(double cuts) {
		this.cuts = cuts;
	}

	/** @param armored whether something is worn over the part that was hit, which halves the chance */
	public static double chance(float damage, boolean armored) {
		if (damage < LEAST_DAMAGE) {
			return 0;
		}
		return Math.min(HIGHEST_CHANCE, (damage - 2) * CHANCE_PER_DAMAGE) * (armored ? 0.5 : 1);
	}

	/** @param random gives numbers from 0 up to 1 */
	public BodyPart part(DoubleSupplier random) {
		if (this == FALL) {
			return random.getAsDouble() < 0.5 ? BodyPart.LEFT_LEG : BodyPart.RIGHT_LEG;
		}
		double roll = random.getAsDouble() * 100;
		for (BodyPart part : BodyPart.values()) {
			roll -= part.weight;
			if (roll < 0) {
				return part;
			}
		}
		return BodyPart.TORSO;
	}

	public Wound.Kind kind(DoubleSupplier random) {
		return random.getAsDouble() < cuts ? Wound.Kind.CUT : Wound.Kind.FRACTURE;
	}
}
