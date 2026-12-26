package io.github.gwmandrona.dfworlds.machine;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Queue;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** How much power machines give and take. The numbers are those of Dwarf Fortress. */
public final class Power {
	public static final int WATER_WHEEL = 90;
	public static final int WINDMILL = 20;
	/** On high ground, or in a storm. */
	public static final int WINDMILL_IN_STRONG_WIND = 40;
	public static final int AXLE = 1;
	public static final int GEAR_BOX = 5;
	public static final int PUMP = 10;
	public static final int MILLSTONE = 10;
	/** The most parts that turn together. */
	public static final int MOST_PARTS = 1024;

	/**
	 * Everything that is joined together.
	 *
	 * @param parts  all of them, the first one found first
	 * @param supply what wheels and windmills give
	 * @param demand what everything takes
	 */
	public record Train<P>(Set<P> parts, int supply, int demand) {
		/** All of it turns, or nothing does. */
		public boolean turns() {
			return supply > 0 && supply >= demand && parts.size() <= MOST_PARTS;
		}
	}

	private Power() {
	}

	/**
	 * Finds everything that is joined to one part, directly or through others.
	 *
	 * @param joined the parts that touch a part and turn with it
	 * @param change what a part gives, or below zero what it takes
	 */
	public static <P> Train<P> train(P start, Function<P, Collection<P>> joined, ToIntFunction<P> change) {
		Set<P> parts = new LinkedHashSet<>();
		Queue<P> open = new ArrayDeque<>();
		int supply = 0, demand = 0;
		parts.add(start);
		open.add(start);
		while (!open.isEmpty()) {
			P part = open.remove();
			int power = change.applyAsInt(part);
			if (power > 0) supply += power;
			else demand -= power;
			// One too many is enough to know that there are too many.
			if (parts.size() > MOST_PARTS) continue;
			for (P next : joined.apply(part)) {
				if (parts.add(next)) open.add(next);
			}
		}
		return new Train<>(parts, supply, demand);
	}

	/**
	 * What the wind gives.
	 *
	 * @param height above the sea
	 */
	public static int wind(int height, boolean raining) {
		return height >= 32 || raining ? WINDMILL_IN_STRONG_WIND : WINDMILL;
	}
}
