package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.List;

/**
 * A place where the land still shows what happened there.
 *
 * @param id      the same for the same export, so that saves can refer to it
 * @param site    the town it lies in front of, or -1 for a battle in the open
 * @param x       its middle in blocks, as is z
 * @param side    where the enemy came from
 * @param battles what was fought here, oldest first. Empty for what a beast did.
 * @param beast   the beast that came, or -1
 * @param year    when the last of it happened
 * @param victims whoever the beast killed here
 * @param slain   true if the beast died here
 * @param fallen  true if nobody has lived in the town since
 */
public record Scar(int id, int site, int x, int z, Side side, List<Battle> battles, int beast, int year, List<Battle.Fallen> victims, boolean slain, boolean fallen) {
	/** Blocks from the middle to the edge, along the way of the enemy and across it. */
	public static final int LENGTH = 30, WIDTH = 24;

	public boolean isBattle() { return beast < 0; }

	/** From steps east and south as seen by someone whom the enemy comes to from the south, to steps in the world. */
	public int turnX(int dx, int dz) { return switch (side) { case NORTH -> -dx; case WEST -> -dz; case EAST -> dz; default -> dx; }; }

	public int turnZ(int dx, int dz) { return switch (side) { case NORTH -> -dz; case WEST -> dx; case EAST -> -dx; default -> dz; }; }

	/** The other way around. */
	public int ownX(int east, int south) { return switch (side) { case NORTH -> -east; case WEST -> south; case EAST -> -south; default -> east; }; }

	public int ownZ(int east, int south) { return switch (side) { case NORTH -> -south; case WEST -> -east; case EAST -> east; default -> south; }; }

	public boolean contains(int atX, int atZ) { return Math.abs(ownX(atX - x, atZ - z)) <= WIDTH && Math.abs(ownZ(atX - x, atZ - z)) <= LENGTH; }

	/** The battle that most died in, or null. */
	public Battle greatest() { return battles.stream().reduce((a, b) -> b.dead() > a.dead() ? b : a).orElse(null); }

	public int dead() { return isBattle() ? battles.stream().mapToInt(Battle::dead).sum() : victims.size(); }
}
