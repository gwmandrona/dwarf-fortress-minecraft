package io.github.gwmandrona.dfworlds.caravan;

import io.github.gwmandrona.dfworlds.creature.Allegiance;
import io.github.gwmandrona.dfworlds.creature.CivRelations;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** Who sends caravans to whom, as the world is now. */
public final class Commerce {
	/** The longest way between two trading partners, in world tiles. */
	public static final int REACH = 12;
	/** Goblins take what they want, and nobody buys from kobolds. */
	private static final Set<String> THIEVES = Set.of("GOBLIN", "KOBOLD");

	public record Trip(Site from, Site to) {
	}

	private final History history;
	private final CivRelations relations;
	/** Every place that trades, and the civilization that holds it. */
	private final Map<Integer, Entity> holders = new TreeMap<>();

	public Commerce(History history) {
		this.history = history;
		WorldLookup lookup = new WorldLookup(history.world());
		relations = new CivRelations(history.world(), lookup);
		for (Site site : history.world().sites()) {
			Entity holder = lookup.civilizationOf(site);
			if (holder == null || THIEVES.contains(holder.race().toUpperCase(Locale.ROOT)) || Outlaws.isCamp(site) || Outlaws.isRefuge(site)
				|| SiteFate.of(history, site).kind() != SiteFate.Kind.STANDING) continue;
			holders.put(site.id(), holder);
		}
	}

	/** The civilization that a caravan from this place belongs to. Empty if it sends none. */
	public Optional<Entity> holderOf(int site) { return Optional.ofNullable(holders.get(site)); }

	/** True if a caravan from one place is welcome in the other. Ruins, thieves and enemies get none. */
	public boolean mayTrade(int from, int to) {
		Entity a = holders.get(from), b = holders.get(to);
		return from != to && a != null && b != null && relations.between(a.id(), b.id()) != Allegiance.Relation.WAR;
	}

	/** True if people of the one civilization would attack a caravan of the other. */
	public boolean isHostile(int caravan, int other) {
		Entity holder = history.entity(other).orElse(null);
		return caravan != other && holder != null && (THIEVES.contains(holder.race().toUpperCase(Locale.ROOT)) || relations.between(caravan, other) == Allegiance.Relation.WAR);
	}

	/** Places at most this many world tiles away that trade with anyone. */
	public List<Site> around(int tileX, int tileY, int reach) {
		return holders.keySet().stream().map(id -> history.site(id).orElseThrow())
			.filter(s -> Math.max(Math.abs(s.coord().x() - tileX), Math.abs(s.coord().y() - tileY)) <= reach).toList();
	}

	/** A caravan for this place, from a partner nearby. The nearer the partner, the likelier. */
	public Optional<Trip> to(int market, Random random) {
		return pick(market, random).map(from -> new Trip(from, history.site(market).orElseThrow()));
	}

	/** The same the other way round. */
	public Optional<Trip> from(int home, Random random) {
		return pick(home, random).map(to -> new Trip(history.site(home).orElseThrow(), to));
	}

	private Optional<Site> pick(int site, Random random) {
		Site here = history.site(site).orElse(null);
		if (here == null) return Optional.empty();
		List<Site> partners = new ArrayList<>();
		for (Site other : around(here.coord().x(), here.coord().y(), REACH)) {
			if (!mayTrade(site, other.id())) continue;
			int tiles = Math.max(Math.abs(other.coord().x() - here.coord().x()), Math.abs(other.coord().y() - here.coord().y()));
			for (int i = 0; i <= (REACH - tiles) / 3; i++) partners.add(other);
		}
		return partners.isEmpty() ? Optional.empty() : Optional.of(partners.get(random.nextInt(partners.size())));
	}
}
