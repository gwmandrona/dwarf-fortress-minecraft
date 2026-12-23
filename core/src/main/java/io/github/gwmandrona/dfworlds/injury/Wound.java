package io.github.gwmandrona.dfworlds.injury;

/**
 * One lasting wound. Times are in seconds of play.
 *
 * @param healsIn   until it is gone
 * @param bleedsFor until it stops bleeding by itself
 * @param treated   dressed or splinted, which halves its effect
 */
public record Wound(BodyPart part, Kind kind, int healsIn, int bleedsFor, boolean treated) {
	public enum Kind {
		/** Bleeds at first. */
		CUT(20 * 60, 60),
		/** Hinders more, and takes longer to heal. */
		FRACTURE(60 * 60, 0);

		final int healsIn;
		final int bleedsFor;

		Kind(int healsIn, int bleedsFor) {
			this.healsIn = healsIn;
			this.bleedsFor = bleedsFor;
		}
	}

	public static Wound fresh(BodyPart part, Kind kind) {
		return new Wound(part, kind, kind.healsIn, kind.bleedsFor, false);
	}

	public boolean isBleeding() {
		return bleedsFor > 0;
	}

	Wound after(int seconds) {
		return new Wound(part, kind, Math.max(0, healsIn - seconds), Math.max(0, bleedsFor - seconds), treated);
	}

	/** @param skill from 0 to 1. The best wound dressers make a wound heal in a quarter of the time. */
	Wound dressed(double skill) {
		return treated ? this : new Wound(part, kind, (int) Math.ceil(healsIn / (2 * (1 + skill))), 0, true);
	}

	/** Such as "broken left leg". */
	public String title() {
		return switch (kind) {
			case CUT -> isBleeding() ? "bleeding " + part.title() : "cut " + part.title();
			case FRACTURE -> part == BodyPart.TORSO ? "broken rib" : part == BodyPart.HEAD ? "cracked skull" : "broken " + part.title();
		};
	}

	/** What it does to whoever has it, in a few words. */
	public String effect() {
		int percent = (int) Math.round(strength() * 100);
		return switch (part) {
			case HEAD -> "Strike " + percent + "% slower";
			case TORSO -> healthLoss() == 2 ? "1 heart less" : healthLoss() / 2 + " hearts less";
			case SWORD_ARM -> "Hit and dig " + percent + "% weaker";
			case SHIELD_ARM -> "Blocking drops the shield";
			case LEFT_LEG, RIGHT_LEG -> "Walk " + percent + "% slower";
		};
	}

	/** Such as "heals in 12 min". */
	public String healsWhen() {
		return "heals in " + (healsIn + 59) / 60 + " min";
	}

	/** The share of speed or strength it takes from its body part. */
	double strength() {
		double full = switch (part) {
			case HEAD -> 0.2;
			case SWORD_ARM -> 0.25;
			case LEFT_LEG, RIGHT_LEG -> 0.3;
			case TORSO, SHIELD_ARM -> 0;
		};
		return full * (kind == Kind.CUT ? 0.4 : 1) * (treated ? 0.5 : 1);
	}

	/** In half hearts, always whole hearts. */
	int healthLoss() {
		return part == BodyPart.TORSO ? kind == Kind.FRACTURE && !treated ? 4 : 2 : 0;
	}

	/** For how many ticks a blocked blow leaves the shield useless. */
	int shieldDrop() {
		return part == BodyPart.SHIELD_ARM ? (kind == Kind.CUT ? 10 : 30) / (treated ? 2 : 1) : 0;
	}
}
