package io.github.gwmandrona.dfworlds.dungeon;

import java.util.List;

/**
 * A question whose answer can be read elsewhere in the same dungeon.
 *
 * @param answers what is written over the levers, from left to right
 * @param right   which of them to pull, one after the other
 * @param clue    where to look, for whoever got it wrong
 */
public record Riddle(String question, List<String> answers, List<Integer> right, String clue) {
	/** Whether this pull is right after so many right ones. */
	public boolean isRight(int pulled, int lever) { return pulled < right.size() && right.get(pulled) == lever; }
}
