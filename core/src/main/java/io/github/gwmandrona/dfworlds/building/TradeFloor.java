package io.github.gwmandrona.dfworlds.building;

import java.util.Comparator;
import java.util.List;

import io.github.gwmandrona.dfworlds.trade.Stall;

/** Where people stand and where notices hang in a trading hall. Coordinates are from its middle, with the door in the south. */
public final class TradeFloor {
	/** How wide and how deep it is. */
	public static final int SIZE = 2 * Exchange.HALF + 1;

	private TradeFloor() {}

	/** Behind the counter of a stall, as x and z. */
	public static int[] trader(Stall stall) { return Exchange.trader(stall); }

	public static int[] banker() { return Exchange.banker(); }

	/** The signs on both boards, in the order in which people read them: the left board first, from the top. */
	public static List<int[]> notices(Drawing hall) {
		return Architect.find(hall, Stuff.NOTICE).stream().sorted(Comparator.<int[]>comparingInt(at -> at[0] < 0 ? 0 : 1).thenComparingInt(at -> -at[1]).thenComparingInt(at -> at[0])).toList();
	}
}
