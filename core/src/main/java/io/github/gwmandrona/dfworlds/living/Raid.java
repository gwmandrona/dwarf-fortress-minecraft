package io.github.gwmandrona.dfworlds.living;

/**
 * An attack on a town where a player is. It is not decided by chance but fought out in the game, and then told to
 * {@link Chronicler#conclude}.
 *
 * @param attackerId civilization that sends the army, or -1 for a beast
 * @param defenderId civilization that holds the town
 * @param leaderId   the figure in front: a general, the beast itself, or -1
 * @param size       how many raiders come, the leader included
 */
public record Raid(int siteId, int attackerId, int defenderId, int leaderId, int size) {
	public boolean isBeast() { return attackerId < 0; }
}
