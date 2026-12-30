package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.settings.Strength;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * When a cursed land shows what it can do. It follows from the time alone, so everybody in a land sees the same, nothing has to
 * be saved, and those who live nearby can tell what is coming.
 */
public final class Forecast {
	/** In each stretch of this many ticks there is one spell, or none. */
	public static final int STRETCH = 12_000;
	/** Ticks between the first signs and the spell itself. */
	public static final int WARNING = 600;
	private static final int RAIN = 3000, CLOUDS = 4000, RISING = 3000;
	private static final double ODDS = 0.6;

	/**
	 * @param start game time at which it begins. The signs come {@link #WARNING} ticks before.
	 * @param wind  where clouds come from, as an angle
	 */
	public record Spell(int region, Blight.Kind kind, long start, long end, double wind) {
		public boolean isOn(long now) { return now >= start && now < end; }
		public boolean isNear(long now) { return now >= start - WARNING && now < start; }
	}

	private Forecast() {}

	/** The spell of the stretch that this moment is in, whether it is over or yet to come. */
	public static Optional<Spell> of(Blight blight, long now, Strength strength) {
		List<Blight.Kind> kinds = blight.kinds();
		long stretch = Math.floorDiv(now, (long) STRETCH);
		long spread = (stretch * 31 + blight.region()) * 0x9E3779B97F4A7C15L;
		Random dice = new Random(spread ^ spread >>> 32);
		double luck = dice.nextDouble();
		Blight.Kind kind = kinds.get(dice.nextInt(kinds.size()));
		double when = dice.nextDouble(), wind = dice.nextDouble() * Math.PI * 2;
		if (luck >= strength.odds(ODDS)) return Optional.empty();
		int length = switch (kind) {
			case RAIN -> RAIN;
			case CLOUD -> CLOUDS;
			case RISING -> RISING;
		};
		long start = stretch * STRETCH + WARNING + (long) (when * (STRETCH - WARNING - length));
		return Optional.of(new Spell(blight.region(), kind, start, start + length, wind));
	}

	/** What goes on right now, or comes next within two hours of play. */
	public static Optional<Spell> next(Blight blight, long now, Strength strength) {
		for (int i = 0; i < 12; i++) {
			Optional<Spell> spell = of(blight, now + (long) i * STRETCH, strength).filter(s -> s.end() > now);
			if (spell.isPresent()) return spell;
		}
		return Optional.empty();
	}
}
