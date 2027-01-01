package io.github.gwmandrona.dfworlds.creature;

/**
 * What the guards and soldiers of one people have against one player right now. They say so before they fight, they forgive a
 * blow that was meant for somebody else, and they let go of anyone who gives in or leaves.
 */
public final class Quarrel {
	public enum Stage { CALM, WARNED, FIGHTING, LEAVING }

	/** Why they are angry. */
	public enum Cause {
		/** The player struck one of them. */
		BLOW(0, 0),
		/** The player comes from a people they are at war with, but has done nothing to them. */
		WAR(160, 7),
		/** The player is wanted for crimes. */
		WANTED(100, 14),
		/** Somebody called them: a trader who is robbed, or a monster in the street. */
		CALLED(0, 0);

		/** Ticks they give the player to leave. */
		private final int time;
		/** Whoever is farther away by then has listened. */
		private final double reach;

		Cause(int time, double reach) {
			this.time = time;
			this.reach = reach;
		}
	}

	/** What one of them should say now. */
	public enum Say { NOTHING, MIND_YOUR_BLADE, STOP_THAT, HALT, ATTACK, STAND_DOWN, LOST_SIGHT }

	/** Blows this close together are one. A sword sweeps through several people at once. */
	static final int ONE_BLOW = 10;
	/** A second blow within this time was no accident. */
	static final int ANGRY = 400;
	/** So many blows that were meant for others are too many. */
	static final int STRAYS = 4, STRAYS_FADE = 300;
	/** Time to leave for whoever gave in. */
	static final int LET_GO = 300;
	/** They do not chase anyone farther than this, or look for them longer. */
	static final double CHASE = 28;
	static final int LOST = 80;
	/** They forget a warning once the player has been out of their sight this long. */
	static final int FORGET = 300;

	private Stage stage = Stage.CALM;
	private Cause cause = Cause.BLOW;
	private long until, lastBlow = Long.MIN_VALUE / 2, lastStray = Long.MIN_VALUE / 2, lastNear;
	private int strays;

	public Stage stage() { return stage; }
	public Cause cause() { return cause; }
	public boolean isFighting() { return stage == Stage.FIGHTING; }

	/** True once there is nothing left to remember. */
	public boolean isOver(long now) { return stage == Stage.CALM && now - lastBlow > ANGRY && now - lastStray > STRAYS_FADE; }

	/**
	 * The player struck one of them.
	 *
	 * @param stray  true if the player was fighting somebody else close by
	 * @param deadly true if it killed
	 */
	public Say blow(long now, boolean stray, boolean deadly) {
		if (stage == Stage.FIGHTING) return Say.NOTHING;
		lastNear = now;
		if (stray && !deadly) {
			if (now - lastStray <= ONE_BLOW) return Say.NOTHING;
			strays = now - lastStray > STRAYS_FADE ? 1 : strays + 1;
			lastStray = now;
			if (strays < STRAYS) return Say.MIND_YOUR_BLADE;
		}
		boolean again = now - lastBlow <= ANGRY;
		if (again && now - lastBlow <= ONE_BLOW && !deadly) return Say.NOTHING;
		lastBlow = now;
		if (deadly || again || stage != Stage.CALM) return fight(Cause.BLOW, now);
		return Say.STOP_THAT;
	}

	/** Somebody sets them on the player without a warning. */
	public Say call(long now) { return stage == Stage.FIGHTING ? Say.NOTHING : fight(Cause.CALLED, now); }

	private Say fight(Cause why, long now) {
		stage = Stage.FIGHTING;
		cause = why;
		lastNear = now;
		return Say.ATTACK;
	}

	/**
	 * Call about twice a second while any of them may be near.
	 *
	 * @param grudge   why they would not have the player here, or null if they have no reason
	 * @param distance from the nearest of them who sees the player, or infinity
	 * @param yields   true while the player shows that they do not want to fight
	 */
	public Say tick(long now, Cause grudge, double distance, boolean yields) {
		boolean near = distance <= CHASE;
		if (near) lastNear = now;
		switch (stage) {
			case CALM -> {
				if (grudge == null || distance > 16) return Say.NOTHING;
				stage = Stage.WARNED;
				cause = grudge;
				until = now + grudge.time;
				return Say.HALT;
			}
			case WARNED -> {
				if (grudge == null || now - lastNear > FORGET) {
					stage = Stage.CALM;
				} else if (now >= until && distance <= grudge.reach) {
					return fight(grudge, now);
				}
			}
			case FIGHTING -> {
				if (yields) {
					stage = Stage.LEAVING;
					until = now + LET_GO;
					return Say.STAND_DOWN;
				}
				if (now - lastNear > LOST) {
					stage = Stage.CALM;
					return Say.LOST_SIGHT;
				}
			}
			case LEAVING -> {
				if (now >= until) stage = Stage.CALM;
			}
		}
		return Say.NOTHING;
	}
}
