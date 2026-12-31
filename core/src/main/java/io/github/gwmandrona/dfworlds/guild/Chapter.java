package io.github.gwmandrona.dfworlds.guild;

import java.util.List;

/**
 * How a guild stands now.
 *
 * @param houses  the towns where it has a house. Without any it is gone.
 * @param master  the historical figure who leads it, or -1
 * @param hero    the player who leads it, or an empty string
 * @param feud    true while it and its rival harm each other
 * @param blows   what it has lost in that feud
 * @param wages   true if it pays better this season
 * @param motions what the council talks about this season
 */
public record Chapter(Guild guild, List<Integer> houses, int master, String hero, boolean feud, int blows, boolean wages, List<Motion> motions) {
	public boolean stands() { return !houses.isEmpty(); }
}
