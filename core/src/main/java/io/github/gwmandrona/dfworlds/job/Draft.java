package io.github.gwmandrona.dfworlds.job;

/**
 * A task before anyone in town has put their name to it.
 *
 * @param what    an item, an animal or a kind of enemy, depending on the kind of work
 * @param count   how many of them. For a patrol the places to look at, for a trail its signs, for an outlaw those in the
 *                gang, and for an evening in the tavern the guests.
 * @param labor   copper for the work alone, for an apprentice
 * @param special true for an order that only goes to those who know their trade, and counts for more
 */
public record Draft(Kind kind, String what, int count, int labor, boolean special, String title, String text) {
	/** The harder version of the same task. */
	Draft asSpecial() {
		int more = switch (kind) {
			case PATROL, TRACK, WANTED, SERVE -> count + 2;
			case PROSPECT -> count + 1;
			// Nobody carries two letters to the same person, but this one is in a hurry.
			case CRAFT, DELIVER -> count;
			case HUNT -> count * 3 / 2;
			case BRING, HERD -> count * 2;
		};
		return new Draft(kind, what, more, labor * 3 / 2, true, title, text);
	}

	/** What the task is worth to someone who does it well. */
	public int points() {
		return special ? 2 : 1;
	}

	/** True if part of the pay is for goods that change hands. */
	public boolean isForGoods() {
		return kind == Kind.BRING || kind == Kind.HERD || kind == Kind.CRAFT;
	}
}
