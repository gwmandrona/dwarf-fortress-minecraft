package io.github.gwmandrona.dfworlds.creature;

/** When a fighter gives up and runs. */
public final class Morale {
	/** A squad breaks once this share of its starting members, or less, is still alive. */
	static final double BREAKING_SHARE = 1.0 / 3.0;
	/** A lone fighter runs at or below this share of its health. */
	static final double LONE_FLEE_HEALTH = 0.35;

	/** Below this share of its health, a lone fighter who was caught gives up. */
	static final double SURRENDER_HEALTH = 0.2;

	private Morale() {
	}

	/**
	 * @param startingSize squad size when it formed, including this member
	 * @param alive members still alive, including this member
	 * @param healthShare this member's health from 0 to 1
	 */
	public static boolean shouldFlee(Role role, int startingSize, int alive, double healthShare) {
		if (!role.losesNerve()) {
			return false;
		}
		if (startingSize >= 3 && alive <= startingSize * BREAKING_SHARE) {
			return true;
		}
		return alive <= 1 && healthShare <= LONE_FLEE_HEALTH;
	}

	/** Running comes first. Giving up is for goblins, bandits and soldiers who are alone and nearly dead. */
	public static boolean shouldSurrender(Role role, int alive, double healthShare) {
		return (role == Role.GOBLIN || role == Role.BANDIT || role == Role.SOLDIER) && alive <= 1 && healthShare <= SURRENDER_HEALTH;
	}
}
