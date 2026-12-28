package io.github.gwmandrona.dfworlds.caravan;

import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.travel.Route;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * An attack that waits for a caravan further along its way. Which caravans are attacked is decided when they set out.
 *
 * @param at   blocks from the start of the way
 * @param who  the entity id of the gang or civilization, or -1
 * @param site the camp they come from, or -1
 */
public record Holdup(double at, Peril.Kind kind, int who, int site) {
	/** Goods draw robbers, even where nothing else would happen. Chances are for one world tile of the way. */
	private static final double ROBBERS = 0.02;
	/** Whoever is paid to guard a caravan should not have come for nothing. */
	private static final double ROBBERS_WHEN_GUARDED = 0.09;
	private static final double DANGER_WHEN_GUARDED = 2;
	/** How far from their camp robbers go, in world tiles. */
	private static final double PROWL = 10;
	/** Nobody attacks this close to a town. */
	private static final int OUTSIDE = 96;

	/**
	 * Lets chance decide if anything waits on the rest of the way.
	 *
	 * @param from    blocks that lie behind the caravan
	 * @param perils  what may happen before each stop of the route
	 * @param guarded true if a player walks along
	 */
	public static Optional<Holdup> roll(History history, Route route, List<List<Peril>> perils, double from, boolean guarded, Random random) {
		double begins = 0, length = route.length();
		for (int i = 1; i < route.stops().size(); i++) {
			Route.Stop stop = route.stops().get(i);
			double at = begins + random.nextDouble() * stop.length();
			begins += stop.length();
			if (at < Math.max(from, 0) + OUTSIDE || at > length - OUTSIDE) continue;
			for (Peril peril : perils.get(i)) {
				if (random.nextDouble() < peril.chance() * (guarded ? DANGER_WHEN_GUARDED : 1)) {
					return Optional.of(new Holdup(at, peril.kind(), peril.who(), peril.site()));
				}
			}
			if (random.nextDouble() < stop.length() / WorldScale.DEFAULT_BLOCKS_PER_TILE * (guarded ? ROBBERS_WHEN_GUARDED : ROBBERS)) {
				return Optional.of(robbers(history, at, stop.x(), stop.z()));
			}
		}
		return Optional.empty();
	}

	/** Those of the nearest camp, or some without a name if there is none. */
	public static Holdup robbers(History history, double at, int x, int z) {
		WorldLookup lookup = new WorldLookup(history.world());
		return history.world().sites().stream()
			.filter(s -> Outlaws.isCamp(s) && SiteFate.of(history, s).kind() == SiteFate.Kind.STANDING)
			.filter(s -> lookup.distanceTo(s, x, z) < PROWL * WorldScale.DEFAULT_BLOCKS_PER_TILE)
			.min(Comparator.comparingDouble((Site s) -> lookup.distanceTo(s, x, z)).thenComparingInt(Site::id))
			.map(camp -> new Holdup(at, Peril.Kind.BANDITS, camp.ownerId(), camp.id())).orElse(new Holdup(at, Peril.Kind.BANDITS, -1, -1));
	}

	/** Chance that a caravan is lost when no player is there to see it. */
	public double odds(int guards) {
		double danger = switch (kind) {
			case ANIMALS -> 0.2;
			case UNDEAD -> 0.4;
			case BANDITS -> 0.6;
			case PATROL -> 0.7;
		};
		return Math.max(0.05, danger - 0.1 * guards);
	}

	/** True if the goods end up somewhere instead of rotting by the road. */
	public boolean isRobbery() { return kind == Peril.Kind.BANDITS || kind == Peril.Kind.PATROL; }

	/** What a caravan pays a guard who walks this far with it, in silver. */
	public static int pay(double blocks) {
		return Prices.guard(blocks);
	}
}
