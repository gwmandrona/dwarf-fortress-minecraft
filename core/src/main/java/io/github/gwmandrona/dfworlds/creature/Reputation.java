package io.github.gwmandrona.dfworlds.creature;

import java.util.HashMap;
import java.util.Map;

/** What each civilization thinks of one player, from -100 to 100. Immutable. */
public final class Reputation {
	public static final Reputation EMPTY = new Reputation(Map.of());
	static final int LIMIT = 100;

	/** From worst to best. */
	public enum Rank {
		ENEMY("Enemy", -LIMIT),
		DISTRUSTED("Distrusted", -49),
		STRANGER("Stranger", -14),
		RESPECTED("Respected", 25),
		HONORED("Honored", 60);

		private final String title;
		private final int from;

		Rank(String title, int from) {
			this.title = title;
			this.from = from;
		}

		public String title() {
			return title;
		}

		public static Rank of(int score) {
			Rank found = ENEMY;
			for (Rank rank : values()) {
				if (score >= rank.from) {
					found = rank;
				}
			}
			return found;
		}
	}

	/** What a player did, and how much the civilization cares. */
	public enum Deed {
		ASSAULT(-10),
		THEFT(-15),
		MURDER(-40),
		DESECRATION(-20),
		/** Raising the dead, or being seen with them. */
		NECROMANCY(-30),
		KILLED_SOLDIER(-5),
		KILLED_THEIR_ENEMY(2),
		SPARED(10);

		private final int change;

		Deed(int change) {
			this.change = change;
		}

		public int change() {
			return change;
		}
	}

	private final Map<Integer, Integer> scores;

	public Reputation(Map<Integer, Integer> scores) {
		Map<Integer, Integer> kept = new HashMap<>();
		scores.forEach((civ, score) -> {
			if (score != 0) {
				kept.put(civ, Math.clamp(score, -LIMIT, LIMIT));
			}
		});
		this.scores = Map.copyOf(kept);
	}

	public int score(int civId) {
		return scores.getOrDefault(civId, 0);
	}

	public Rank rank(int civId) {
		return Rank.of(score(civId));
	}

	public Reputation change(int civId, int amount) {
		Map<Integer, Integer> next = new HashMap<>(scores);
		next.put(civId, Math.clamp((long) score(civId) + amount, -LIMIT, LIMIT));
		return new Reputation(next);
	}

	/** Scores by civilization id, without the zeros. */
	public Map<Integer, Integer> asMap() {
		return scores;
	}
}
