package io.github.gwmandrona.dfworlds.society;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Decides what someone sets out to do next. */
public final class Errand {
	/** Evening, when taverns fill up. */
	private static final int EVENING = 11_000;
	private static final int BEDTIME = 12_000;
	private static final int LATE = 16_000;
	/** Nobody gets up for less. */
	private static final int WORTH_IT = 40;

	private Errand() {}

	/**
	 * @param levels   how much each need is felt
	 * @param possible those that can be met here
	 * @param time     of day, in ticks since sunrise
	 */
	public static Optional<Need> next(Map<Need, Integer> levels, Set<Need> possible, int time) {
		Need best = null;
		int most = WORTH_IT - 1;
		for (Need need : Need.values()) {
			if (!possible.contains(need) || !levels.containsKey(need) || time >= BEDTIME && need != Need.DRINK || time >= LATE) continue;
			int felt = levels.get(need) + liking(need, time);
			if (felt > most) {
				best = need;
				most = felt;
			}
		}
		return Optional.ofNullable(best);
	}

	/** Everything has its time of day. */
	private static int liking(Need need, int time) {
		return switch (need) {
			case PRAYER -> time < 4_000 ? 25 : 0;
			case WORK -> time >= 1_000 && time < 8_000 ? 20 : -20;
			case COMPANY -> time >= 5_000 ? 15 : 0;
			case FAMILY -> time >= 7_000 ? 20 : 0;
			case DRINK -> time >= EVENING ? 40 : time >= 9_000 ? 15 : -25;
		};
	}
}
