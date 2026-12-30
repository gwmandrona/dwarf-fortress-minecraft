package io.github.gwmandrona.dfworlds.smithing;

import java.util.Collection;

/**
 * One trait of one thing, and where it has it from. A thing can have the same trait from several sources: their levels are
 * added up.
 *
 * @param trait  the name of a {@link Trait}. Kept as text, so that things from a newer version lose nothing in an older one.
 * @param source one of the names below, or whatever a later part of the mod calls itself
 */
public record Grant(String trait, int level, String source) {
	public static final String METAL = "metal", ALLOY = "alloy", MAKER = "maker", DEEDS = "deeds";

	public Grant(Trait trait, int level, String source) {
		this(trait.name(), level, source);
	}

	/** The level that a thing with all these has. */
	public static int level(Collection<Grant> all, Trait trait) {
		int level = 0;
		for (Grant grant : all) {
			if (grant.trait.equals(trait.name())) {
				level += grant.level;
			}
		}
		return Math.min(level, Trait.MOST);
	}
}
