package io.github.gwmandrona.dfworlds.sound;

import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/** Decides when something is heard, so that nothing comes too often and there is silence in between. All times are in ticks. */
public final class Director {
	private static final int SECOND = 20;
	/** Between any two single sounds. */
	private static final int BREATH = 6 * SECOND;
	private static final int FIRST_MUSIC = 100 * SECOND;
	private static final int MUSIC_PAUSE = 4 * 60 * SECOND;

	private final Random random;
	private final Map<Ambience, Long> due = new EnumMap<>(Ambience.class);
	private long quietUntil;
	private long musicAt = -1;

	public Director(Random random) {
		this.random = random;
	}

	/** @param around what could be heard now. Loops go on by themselves and do not belong here. */
	public Optional<Ambience> next(long now, Collection<Ambience> around) {
		Ambience chosen = null;
		for (Ambience one : around) {
			// Nobody hears something the moment they come by, but a bell rings when it is time.
			long at = due.computeIfAbsent(one, a -> a == Ambience.BELL ? now : now + SECOND * (2 + random.nextInt(a.shortestPause / 2)));
			if (at <= now && now >= quietUntil && (chosen == null || at < due.get(chosen))) chosen = one;
		}
		if (chosen == null) return Optional.empty();
		due.put(chosen, now + SECOND * (chosen.shortestPause + (long) random.nextInt(chosen.longestPause - chosen.shortestPause + 1)));
		quietUntil = now + BREATH;
		return Optional.of(chosen);
	}

	public boolean isMusicDue(long now) {
		if (musicAt < 0) musicAt = now + FIRST_MUSIC / 2 + random.nextInt(FIRST_MUSIC);
		return now >= musicAt;
	}

	/** Call when music ends, whatever ended it. */
	public void musicEnded(long now) {
		musicAt = now + MUSIC_PAUSE + random.nextInt(MUSIC_PAUSE);
	}
}
