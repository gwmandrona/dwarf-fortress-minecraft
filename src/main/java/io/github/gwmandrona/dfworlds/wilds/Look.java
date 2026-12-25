package io.github.gwmandrona.dfworlds.wilds;

import io.github.gwmandrona.dfworlds.creature.BeastKind;
import io.github.gwmandrona.dfworlds.model.Coord;
import java.util.Map;
import java.util.function.IntBinaryOperator;

/**
 * How land should look now, by world tile. It never changes, so any thread may read it.
 *
 * @param evil   tiles that turned evil since the export, or were healed
 * @param hunted tiles on which a beast hunts
 */
public record Look(Map<Coord, Boolean> evil, Map<Coord, Marks> hunted) {
	public static final Look AS_EXPORTED = new Look(Map.of(), Map.of());
	private static final int EVIL = 80, HEALED = 50;

	/** What a beast leaves behind on its hunting ground. */
	public enum Marks {
		CLAWED, SCORCHED, POISONED, WEBBED;

		public static Marks of(BeastKind beast) {
			return beast.has(BeastKind.Power.FIRE_BREATH) ? SCORCHED : beast.has(BeastKind.Power.POISON_BREATH) ? POISONED : beast.body() == BeastKind.Body.SPIDER ? WEBBED : CLAWED;
		}
	}

	public Look {
		evil = Map.copyOf(evil);
		hunted = Map.copyOf(hunted);
	}

	/** @param exported evilness of a tile in the export */
	int evilness(int tileX, int tileY, IntBinaryOperator exported) {
		Boolean now = evil.get(new Coord(tileX, tileY));
		return now == null ? exported.applyAsInt(tileX, tileY) : now ? EVIL : HEALED;
	}

	/** The same number for a place that should look the same. 0 if all is as exported for a tile around. */
	int around(Coord tile) {
		int look = 0;
		for (int y = tile.y() - 1; y <= tile.y() + 1; y++) {
			for (int x = tile.x() - 1; x <= tile.x() + 1; x++) {
				Coord at = new Coord(x, y);
				Boolean turned = evil.get(at);
				Marks marks = hunted.get(at);
				look = look * 15 + (turned == null ? 0 : turned ? 1 : 2) * 5 + (marks == null ? 0 : 1 + marks.ordinal());
			}
		}
		return look;
	}
}
