package io.github.gwmandrona.dfworlds.living;

/**
 * An army on its way to an enemy town. It sets out in one season, and what comes of it is known by the next at the latest.
 *
 * @param id              the event that began it
 * @param originId        where it set out from
 * @param generalId       who leads it, or -1
 * @param mustered        how many soldiers set out
 * @param size            how many of them are left
 * @param fieldSize       how many the defenders send to meet it on the way, or 0 if they wait behind their walls or are beaten already
 * @param fieldGeneralId  who leads those, or -1
 * @param edge            how well the attackers fight, in percent of the usual. It changes with what players find out or give away.
 */
public record Campaign(int id, int attackerId, int defenderId, int originId, int targetId, int generalId, int mustered, int size,
		int fieldSize, int fieldGeneralId, int edge) {
	public static final int USUAL_EDGE = 100;

	/** What became of an army on the way, as it was fought out in the game. */
	public record Report(int id, int size, int fieldSize, int edge) {}

	Campaign after(Report report) {
		return new Campaign(id, attackerId, defenderId, originId, targetId, generalId, mustered, report.size, report.fieldSize, fieldGeneralId, report.edge);
	}

	Report report() { return new Report(id, size, fieldSize, edge); }

	/** Which share of the army is left. */
	public double share() { return (double) size / Math.max(1, mustered); }

	public boolean isBetween(int a, int b) { return attackerId == a && defenderId == b || attackerId == b && defenderId == a; }
}
