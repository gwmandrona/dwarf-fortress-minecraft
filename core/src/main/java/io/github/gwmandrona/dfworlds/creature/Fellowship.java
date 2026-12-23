package io.github.gwmandrona.dfworlds.creature;

/** Who agrees to travel with a player. */
public final class Fellowship {
	/** The standing at which people trust a player with their lives. Keeping one promise is enough. */
	public static final int TRUSTED = 10;
	private static final int HONORED = 60;

	public enum Answer { JOINS, STRANGER, HAS_DUTIES, TOO_YOUNG, PARTY_FULL }

	private Fellowship() {
	}

	/** Famous adventurers can lead one more. */
	public static int largestParty(int standing) {
		return standing >= HONORED ? 3 : 2;
	}

	/**
	 * @param standing  what the person's civilization thinks of the player
	 * @param partySize how many companions the player has already
	 */
	public static Answer ask(int standing, int partySize, boolean adult, boolean leadsPeople) {
		if (!adult) {
			return Answer.TOO_YOUNG;
		}
		if (leadsPeople) {
			return Answer.HAS_DUTIES;
		}
		if (standing < TRUSTED) {
			return Answer.STRANGER;
		}
		return partySize >= largestParty(standing) ? Answer.PARTY_FULL : Answer.JOINS;
	}
}
