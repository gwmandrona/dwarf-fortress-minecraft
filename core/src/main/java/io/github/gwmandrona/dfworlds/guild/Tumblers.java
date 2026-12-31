package io.github.gwmandrona.dfworlds.guild;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A lock. Its pins have to be set in the right order. A wrong pin tells on which side of it the right one is, but the last one that was set
 * falls back, and it makes a noise. Not safe to share between threads.
 */
public final class Tumblers {
	public static final int FEWEST = 4, MOST = 7;

	public enum Answer { SET, OPEN, LEFT, RIGHT, ALREADY }

	private final List<Integer> order;
	private int set;

	public Tumblers(int pins, long seed) {
		order = new ArrayList<>();
		for (int pin = 0; pin < pins; pin++) order.add(pin);
		Collections.shuffle(order, new Random(seed * 0x9E3779B97F4A7C15L));
	}

	public int pins() { return order.size(); }
	public boolean isOpen() { return set == order.size(); }
	/** Which pins are set, from left to right. */
	public List<Boolean> pinsSet() {
		List<Boolean> now = new ArrayList<>(Collections.nCopies(order.size(), false));
		order.subList(0, set).forEach(pin -> now.set(pin, true));
		return now;
	}

	/** The pin that has to go up next, or -1 if it is open. */
	public int next() { return isOpen() ? -1 : order.get(set); }

	public Answer push(int pin) {
		if (isOpen() || pin < 0 || pin >= order.size() || order.subList(0, set).contains(pin)) return Answer.ALREADY;
		int right = next();
		if (pin == right) return ++set == order.size() ? Answer.OPEN : Answer.SET;
		if (set > 0) set--;
		return right < pin ? Answer.LEFT : Answer.RIGHT;
	}
}
