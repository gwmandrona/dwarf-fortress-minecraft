package io.github.gwmandrona.dfworlds.faith;

/**
 * How one player and one god get along. Immutable. Days are counted from the start of the world, and {@link #NEVER}
 * stands for no day.
 *
 * @param favor       from -100 to 100
 * @param prayed      the last day the player prayed
 * @param offered     the last day the player made an offering
 * @param given       favor earned by the offerings of that day
 * @param cast        the day the player last cast the god's die
 * @param warned      true if they tried again too soon and were let off
 * @param cursedUntil the day a curse ends
 */
public record Devotion(int favor, long prayed, long offered, int given, long cast, boolean warned, long cursedUntil) {
	public static final long NEVER = -1;
	public static final Devotion NONE = new Devotion(0, NEVER, NEVER, 0, NEVER, false, NEVER);

	private static final int LIMIT = 100;
	private static final int PRAYER = 5;
	/** Words alone go no further than this. */
	private static final int MOST_BY_PRAYER = 40;
	/** The favor it takes to be blessed. */
	static final int BLESSED = 10;
	/** The favor it takes for the stronger blessing. */
	static final int CHOSEN = 60;
	/** Days between two casts of the die. */
	public static final int WEEK = 7;
	private static final int IMPATIENCE = 20;
	private static final int CURSE_DAYS = 3;

	/** What came of a prayer. */
	public enum Answer {
		/** The player has prayed today already. */
		SILENCE,
		/** The god is still angry. */
		ANGER,
		/** The god is no longer angry, and any curse is over. */
		FORGIVENESS,
		/** The god hears, but does not know the player well enough. */
		HEARD,
		BLESSING,
		GREAT_BLESSING
	}

	/** What the die shows. */
	public enum Fortune {
		/** The god is angry and the die says nothing. */
		REFUSED,
		/** It is too soon to ask again. The next time will not be forgiven. */
		WARNING,
		/** The player was warned, and is cursed. */
		CURSED,
		/** Cursed for a day, through no fault of their own. */
		DOOM,
		/** A few bad minutes. */
		MISFORTUNE,
		/** An omen without effect. */
		OMEN,
		BLESSING,
		GIFT,
		/** Healed, and blessed greatly. */
		MIRACLE
	}

	public record Prayer(Devotion after, Answer answer) {
	}

	public record Cast(Devotion after, Fortune fortune) {
	}

	public boolean isCursed(long day) {
		return cursedUntil != NEVER && day < cursedUntil;
	}

	public boolean isAngry() {
		return favor < 0;
	}

	/** What the god thinks of the player, to follow its name. */
	public String describe(long day) {
		return isCursed(day) ? "has cursed you" : favor < 0 ? "is angry with you" : favor < BLESSED ? "does not know you yet"
			: favor < MOST_BY_PRAYER ? "has noticed you" : favor < CHOSEN ? "favors you" : "has chosen you";
	}

	public Prayer pray(long day) {
		if (prayed == day) {
			return new Prayer(this, Answer.SILENCE);
		}
		Devotion after = with(Math.max(favor, Math.min(MOST_BY_PRAYER, favor + PRAYER))).appeased();
		after = new Devotion(after.favor, day, offered, given, cast, warned, after.cursedUntil);
		if (isAngry() || isCursed(day)) {
			return new Prayer(after, after.isAngry() ? Answer.ANGER : Answer.FORGIVENESS);
		}
		return new Prayer(after, after.favor >= CHOSEN ? Answer.GREAT_BLESSING : after.favor >= BLESSED ? Answer.BLESSING : Answer.HEARD);
	}

	/** The player did something that this god asks for. */
	public Devotion please(int earned) { return with(favor + earned); }

	public boolean isChosen(long day) { return favor >= CHOSEN && !isCursed(day); }

	/** Favor that offerings have earned today. */
	public int givenOn(long day) {
		return offered == day ? given : 0;
	}

	public Devotion offer(int earned, long day) {
		Devotion after = with(favor + earned).appeased();
		return new Devotion(after.favor, prayed, day, givenOn(day) + earned, cast, warned, after.cursedUntil);
	}

	/** True if casting the die now would be too soon. */
	public boolean isTooSoon(long day) {
		return cast != NEVER && day >= cast && day - cast < WEEK;
	}

	/** @param roll from 1 to 20 */
	public Cast cast(int roll, long day) {
		if (isTooSoon(day)) {
			return warned ? new Cast(offend(IMPATIENCE, day), Fortune.CURSED)
				: new Cast(new Devotion(favor, prayed, offered, given, cast, true, cursedUntil), Fortune.WARNING);
		}
		if (isAngry() || isCursed(day)) {
			return new Cast(this, Fortune.REFUSED);
		}
		Fortune fortune = roll <= 1 ? Fortune.DOOM : roll <= 5 ? Fortune.MISFORTUNE : roll <= 11 ? Fortune.OMEN
			: roll <= 16 ? Fortune.BLESSING : roll <= 19 ? Fortune.GIFT : Fortune.MIRACLE;
		return new Cast(new Devotion(favor, prayed, offered, given, day, false, fortune == Fortune.DOOM ? day + 1 : NEVER), fortune);
	}

	/** The player loses all favor and more, and is cursed. */
	public Devotion offend(int anger, long day) {
		Devotion after = with(Math.min(favor, 0) - anger);
		return new Devotion(after.favor, prayed, offered, given, cast, warned, Math.max(cursedUntil, day + CURSE_DAYS));
	}

	/** Ends the curse without a change of heart, once its time is up. */
	public Devotion released() {
		return new Devotion(favor, prayed, offered, given, cast, warned, NEVER);
	}

	private Devotion with(int favor) {
		return new Devotion(Math.clamp(favor, -LIMIT, LIMIT), prayed, offered, given, cast, warned, cursedUntil);
	}

	/** A god that is no longer angry lifts its curse. */
	private Devotion appeased() {
		return isAngry() ? this : released();
	}
}
