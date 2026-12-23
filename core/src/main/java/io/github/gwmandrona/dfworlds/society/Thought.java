package io.github.gwmandrona.dfworlds.society;

/**
 * A feeling and the reason for it.
 *
 * @param key      tells feelings apart. A new one replaces an old one with the same key.
 * @param words    what the person says about it, as a whole sentence
 * @param strength from -{@link #STRONGEST} for grief to {@link #STRONGEST} for joy
 * @param until    the game time at which it has faded
 */
public record Thought(String key, String words, int strength, long until) {
	public static final int STRONGEST = 50;
	/** Strong enough to bring up without being asked. */
	public static final int TELLING = 15;

	public Thought {
		strength = Math.clamp(strength, -STRONGEST, STRONGEST);
	}
}
