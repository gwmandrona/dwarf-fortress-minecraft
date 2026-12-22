package io.github.gwmandrona.dwarffortress.creature;

/** Large predators pick on people who are alone or hurt. */
public final class Hunting {
	static final double WEAK_HEALTH = 0.5;

	private Hunting() {
	}

	/**
	 * @param packSize predators hunting together, including this one
	 * @param groupSize people close together, including the possible victim
	 */
	public static boolean willAttackPerson(int packSize, int groupSize, double victimHealthShare, boolean agitated) {
		if (agitated) {
			return true;
		}
		if (groupSize <= 1) {
			return true;
		}
		return victimHealthShare <= WEAK_HEALTH && packSize >= groupSize;
	}
}
