package io.github.gwmandrona.dfworlds.sound;

import java.util.List;
import java.util.Optional;

/**
 * What a player could hear where they are. The server knows this, and tells the client whenever it changes.
 *
 * @param spots things that are heard from one place
 * @param foes  who fights near the player, if anyone does
 */
public record Surroundings(Kind kind, List<Spot> spots, Optional<Band> foes) {
	public static final Surroundings NOTHING = new Surroundings(Kind.NONE, List.of(), Optional.empty());

	public enum Kind {
		/** Not in a world that came from Dwarf Fortress. */
		NONE,
		WILDS,
		TOWN,
		/** In a town below the ground. */
		HALLS,
		/** Below the ground anywhere else. */
		CAVERNS,
		UNDERWORLD
	}

	public record Spot(Ambience what, int x, int y, int z) {
	}

	/** The people whose songs and horns are heard. */
	public record Band(String race, int civilization) {
		public Tradition tradition() {
			return Tradition.of(race, civilization);
		}
	}

	public Surroundings {
		spots = List.copyOf(spots);
	}

	/** The music that goes with this place. */
	public Optional<Score> music(boolean night) {
		return Optional.ofNullable(switch (kind) {
			case NONE -> null;
			case WILDS, TOWN -> night ? Score.EVENING : Score.WANDERING;
			case HALLS -> Score.HALLS;
			case CAVERNS -> Score.CAVERNS;
			case UNDERWORLD -> Score.UNDERWORLD;
		});
	}

	/** What comes from no place in particular. */
	public List<Ambience> everywhere() {
		return switch (kind) {
			case CAVERNS -> List.of(Ambience.DRIPS, Ambience.DEEP_WIND);
			case UNDERWORLD -> List.of(Ambience.DEEP_WIND, Ambience.RUMBLE);
			default -> List.of();
		};
	}
}
