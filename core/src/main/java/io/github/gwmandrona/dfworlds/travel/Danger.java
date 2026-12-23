package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.ui.Territory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** What lurks along a route: wild animals, the dead of evil lands, bandits near their camps, and patrols of hostile peoples. */
public final class Danger {
	/** All chances are for one world tile of the way. */
	private static final double WILDS = 0.008;
	private static final double SAVAGE = 0.03;
	private static final double EVIL = 0.035;
	private static final double HOSTILE_LAND = 0.035;
	private static final double NEAR_CAMP = 0.06;
	/** How many world tiles from their camp bandits lie in wait. */
	private static final double CAMP_REACH = 2.5;
	/** On a road there are others about. */
	private static final double ON_ROAD = 0.5;

	/** How the whole way looks, in words. */
	public enum Level { SAFE, SOME, HIGH, GRAVE }

	private final WorldLookup lookup;
	private final Territory territory;
	private final IntPredicate hostile;
	private final List<Site> camps;

	/** @param hostile whether a civilization, by its entity id, would attack the traveler */
	public Danger(History history, Territory territory, IntPredicate hostile) {
		lookup = new WorldLookup(history.world());
		this.territory = territory;
		this.hostile = hostile;
		camps = history.world().sites().stream()
			.filter(site -> Outlaws.isCamp(site) && SiteFate.of(history, site).kind() == SiteFate.Kind.STANDING).toList();
	}

	/** What may happen on the way to each stop. The first list, for the start, is empty, and so are those on water. */
	public List<List<Peril>> along(Route route) {
		return route.stops().stream().map(this::before).toList();
	}

	private List<Peril> before(Route.Stop stop) {
		List<Peril> perils = new ArrayList<>();
		if (stop.length() == 0 || stop.afloat()) return perils;
		WorldTile tile = lookup.tileAt(stop.x(), stop.z());
		double tiles = stop.length() / WorldScale.DEFAULT_BLOCKS_PER_TILE * (tile.road() ? ON_ROAD : 1);
		perils.add(new Peril(Peril.Kind.ANIMALS, -1, -1, tiles * (tile.isSavage() ? SAVAGE : WILDS)));
		if (tile.isEvil()) perils.add(new Peril(Peril.Kind.UNDEAD, -1, -1, tiles * EVIL));
		Entity holder = territory.holderAt(stop.x(), stop.z()).orElse(null);
		if (holder != null && hostile.test(holder.id())) {
			perils.add(new Peril(Peril.Kind.PATROL, holder.id(), -1, tiles * HOSTILE_LAND));
		}
		for (Site camp : camps) {
			if (lookup.distanceTo(camp, stop.x(), stop.z()) < CAMP_REACH * WorldScale.DEFAULT_BLOCKS_PER_TILE) {
				perils.add(new Peril(Peril.Kind.BANDITS, camp.ownerId(), camp.id(), tiles * NEAR_CAMP));
			}
		}
		return perils;
	}

	/** How likely it is that anything happens at all. */
	public static double total(List<List<Peril>> along) {
		return 1 - along.stream().flatMap(List::stream).mapToDouble(peril -> 1 - peril.chance()).reduce(1, (a, b) -> a * b);
	}

	public static Level levelOf(double total) {
		return total < 0.08 ? Level.SAFE : total < 0.25 ? Level.SOME : total < 0.5 ? Level.HIGH : Level.GRAVE;
	}
}
