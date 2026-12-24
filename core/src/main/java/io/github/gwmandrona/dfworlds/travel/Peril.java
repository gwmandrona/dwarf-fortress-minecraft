package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.settings.Strength;

/**
 * Something that may stop a traveler on one stretch of the way.
 *
 * @param who    the entity id of the gang or civilization, or -1
 * @param site   the camp it comes from, or -1
 * @param chance from 0 to 1
 */
public record Peril(Kind kind, int who, int site, double chance) {
	public Peril at(Strength strength) { return new Peril(kind, who, site, strength.odds(chance)); }

	public enum Kind {
		/** Wolves and bears. */
		ANIMALS,
		UNDEAD,
		/** Those of a known gang, near its camp. */
		BANDITS,
		/** Soldiers of a people that counts the traveler as an enemy. */
		PATROL
	}
}
