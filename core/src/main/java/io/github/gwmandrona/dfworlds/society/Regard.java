package io.github.gwmandrona.dfworlds.society;

import java.util.ArrayList;
import java.util.List;

/**
 * What one person thinks of one player. Immutable.
 *
 * @param score    from -100 to 100
 * @param talkedOn the day they last talked, or -1
 * @param giftOn   the day of the last gift, or -1
 * @param toldTies true once the player has heard who is close to them
 * @param toldTaste true once the player has heard what they like
 * @param memories what they remember the player for, newest first
 */
public record Regard(int score, long talkedOn, long giftOn, boolean toldTies, boolean toldTaste, List<String> memories) {
	public static final Regard NEW = new Regard(0, -1, -1, false, false, List.of());
	public static final int LIMIT = 100;
	private static final int MOST_MEMORIES = 4;

	/** From worst to best. */
	public enum Rank {
		HATED("Hates you", -LIMIT),
		DISLIKED("Dislikes you", -49),
		ACQUAINTANCE("Acquaintance", -9),
		FRIENDLY("Friendly", 15),
		FRIEND("Friend", 40),
		CLOSE_FRIEND("Close friend", 75);

		private final String title;
		private final int from;

		Rank(String title, int from) {
			this.title = title;
			this.from = from;
		}

		public String title() { return title; }

		public static Rank of(int score) {
			Rank found = HATED;
			for (Rank rank : values()) if (score >= rank.from) found = rank;
			return found;
		}
	}

	public Regard {
		score = Math.clamp(score, -LIMIT, LIMIT);
		memories = List.copyOf(memories);
	}

	public Rank rank() { return Rank.of(score); }

	/** @param memory why, or an empty string for something too small to remember */
	public Regard change(int amount, String memory) {
		List<String> next = new ArrayList<>(memories);
		if (!memory.isEmpty()) {
			next.remove(memory);
			next.addFirst(memory);
		}
		return new Regard((int) Math.clamp((long) score + amount, -LIMIT, LIMIT), talkedOn, giftOn, toldTies, toldTaste,
			next.subList(0, Math.min(MOST_MEMORIES, next.size())));
	}

	public Regard talked(long day) { return new Regard(score, day, giftOn, toldTies, toldTaste, memories); }
	public Regard gifted(long day) { return new Regard(score, talkedOn, day, toldTies, toldTaste, memories); }
	public Regard withTies() { return new Regard(score, talkedOn, giftOn, true, toldTaste, memories); }
	public Regard withTaste() { return new Regard(score, talkedOn, giftOn, toldTies, true, memories); }
}
