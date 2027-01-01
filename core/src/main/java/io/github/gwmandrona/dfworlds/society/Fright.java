package io.github.gwmandrona.dfworlds.society;

/** What someone does when danger comes close. */
public enum Fright {
	/** Stays where they are, and strikes at whoever comes near enough. */
	STAND,
	/** Runs for the nearest guard, and then indoors. */
	CALL,
	/** Goes indoors, and stays there until it is over. */
	HIDE,
	/** Runs to their mother or father. */
	PARENT;

	/** Those who are hurt worse than this do not fight on. */
	public static final double GIVES_UP = 0.5;
	/** Nobody takes on more than this many alone. */
	private static final int MANY = 2;
	private static final int STEADY = 42;

	/**
	 * @param health   from 0 to 1
	 * @param monster  true for something that no townsperson could fight
	 * @param foes     how many there are
	 * @param guard    true if a guard is near enough to run to
	 * @param parent   true if one of their parents is near
	 */
	public static Fright of(Nature nature, boolean child, double health, boolean monster, int foes, boolean guard, boolean parent) {
		if (child) return parent ? PARENT : HIDE;
		if (nature.isBrave() && !monster && foes <= MANY && health > GIVES_UP) return STAND;
		return guard && nature.bold() >= STEADY ? CALL : HIDE;
	}
}
