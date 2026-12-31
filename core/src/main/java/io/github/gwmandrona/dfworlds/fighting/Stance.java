package io.github.gwmandrona.dfworlds.fighting;

import java.util.Arrays;
import java.util.List;

/**
 * How somebody fights between their moves. Each is good at one thing and bad at another. Saved by name, so never rename one.
 */
public enum Stance {
	DUELIST("Single Combat", Use.ANY, "20% more damage while only one enemy is near you. 10% less while there are more."),
	TIDE("Tide", Use.MELEE, "25% more damage to another enemy than the one you struck last. 10% less to the same one."),
	ROOTED("Rooted", Use.ANY, "Once you have stood still for a second, 15% more damage, and a quarter less harm to you. 15% less damage while you run."),
	FLOWING("Flowing", Use.ANY, "20% more damage while you move. 15% less while you stand."),
	ANSWERING("Answering", Use.MELEE, "60% more damage in the 3 seconds after you block a blow or read a move. 10% less at any other time."),
	GRIM("Grim", Use.ANY, "30% more damage while you have less than half of your health. 10% less while you have nearly all of it."),
	OPENING("First Blood", Use.ANY, "50% more damage to whoever is still unhurt. 10% less once they are below half."),
	FINISHING("Last Word", Use.ANY, "30% more damage to whoever has less than half of their health. 10% less before that."),
	BREAKER("Breaker", Use.MELEE, "25% more damage to those in good armor. 10% less to those with little or none."),
	FAR_EYE("Far Eye", Use.RANGED, "2% more damage for each block beyond 10, up to 40%. 15% less to whoever is closer."),
	CLOSE_EYE("Close Eye", Use.RANGED, "25% more damage within 10 blocks. 15% less beyond 20."),
	BULWARK("Bulwark", Use.SHIELD, "Every blow you block gives you twice the focus. 10% less damage with whatever is in your other hand."),
	THORNS("Thorns", Use.SHIELD, "Whoever strikes your raised shield is hurt and pushed back. You get no focus from blocking.");

	private enum Use { ANY, MELEE, RANGED, SHIELD }

	private final String title;
	private final Use use;
	private final String about;

	Stance(String title, Use use, String about) {
		this.title = title;
		this.use = use;
		this.about = about;
	}

	public String title() {
		return title;
	}

	public String about() {
		return about;
	}

	public boolean fits(Weapon weapon) {
		return switch (use) {
			case ANY -> weapon != Weapon.SHIELD;
			case MELEE -> weapon != Weapon.SHIELD && !weapon.isRanged();
			case RANGED -> weapon.isRanged();
			case SHIELD -> weapon == Weapon.SHIELD;
		};
	}

	public static List<Stance> of(Weapon weapon) {
		return Arrays.stream(values()).filter(stance -> stance.fits(weapon)).toList();
	}

	/**
	 * What decides about a blow.
	 *
	 * @param still     seconds for which the attacker has stood still
	 * @param moving    true while they walk or run
	 * @param health    the attacker's share of health
	 * @param near      enemies near the attacker, the victim included
	 * @param another   true if it is not the one they struck last
	 * @param answering true shortly after a block or after reading a move
	 * @param theirs    the victim's share of health
	 * @param armor     the victim's armor points
	 * @param distance  in blocks
	 */
	public record Moment(double still, boolean moving, double health, int near, boolean another, boolean answering, double theirs, double armor, double distance) {
	}

	/** What the damage is multiplied with. */
	public double damage(Moment now) {
		return switch (this) {
			case DUELIST -> now.near <= 1 ? 1.2 : 0.9;
			case TIDE -> now.another ? 1.25 : 0.9;
			case ROOTED -> now.still >= 1 ? 1.15 : now.moving ? 0.85 : 1;
			case FLOWING -> now.moving ? 1.2 : 0.85;
			case ANSWERING -> now.answering ? 1.6 : 0.9;
			case GRIM -> now.health < 0.5 ? 1.3 : now.health > 0.9 ? 0.9 : 1;
			case OPENING -> now.theirs >= 0.999 ? 1.5 : now.theirs < 0.5 ? 0.9 : 1;
			case FINISHING -> now.theirs < 0.5 ? 1.3 : 0.9;
			case BREAKER -> now.armor >= 8 ? 1.25 : now.armor < 4 ? 0.9 : 1;
			case FAR_EYE -> now.distance < 10 ? 0.85 : 1 + Math.min(0.4, (now.distance - 10) * 0.02);
			case CLOSE_EYE -> now.distance <= 10 ? 1.25 : now.distance > 20 ? 0.85 : 1;
			case BULWARK -> 0.9;
			case THORNS -> 1;
		};
	}

	/** What harm to its user is multiplied with. */
	public double harm(double still) {
		return this == ROOTED && still >= 1 ? 0.75 : 1;
	}
}
