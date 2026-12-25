package io.github.gwmandrona.dfworlds.living;

/**
 * An attack on a town where a player is. It is not decided by chance but fought out in the game, and then told to
 * {@link Chronicler#conclude}.
 *
 * @param attackerId civilization that sends the army, or -1 for a beast
 * @param defenderId civilization that holds the town
 * @param leaderId   the figure in front: a general, the beast itself, or -1
 * @param size       how many raiders come, the leader included
 * @param campaign   the {@link Campaign} that this is the end of, or -1
 */
public record Raid(int siteId, int attackerId, int defenderId, int leaderId, int size, int campaign) {
	public Raid(int siteId, int attackerId, int defenderId, int leaderId, int size) { this(siteId, attackerId, defenderId, leaderId, size, -1); }

	/** The same raid with another number of raiders. */
	public Raid of(int size) { return new Raid(siteId, attackerId, defenderId, leaderId, size, campaign); }

	public boolean isBeast() { return attackerId < 0; }
}
