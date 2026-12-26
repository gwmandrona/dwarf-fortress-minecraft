package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * The land around every settlement. Dwarf Fortress does not export borders, so land belongs to the settlement that is
 * nearest for its size, up to a few world tiles away. The rest is wilderness.
 */
public final class Territory {
	private static final int FINEST = 192;
	private static final int[] INKS = {0xa3342b, 0x2f5d8c, 0x7a4a8c, 0x2f7a5a, 0xb06a1c, 0x8c3f63, 0x3f7f8a, 0x5a5a5a};

	/** @param x in cells, as is everything here */
	private record Claim(Entity holder, double x, double y, double reach) {
	}

	private final int width;
	private final int height;
	private final WorldScale scale;
	private final double cell;
	private final Map<Integer, Claim> claims = new HashMap<>();
	private final Map<Integer, Integer> inks = new HashMap<>();

	public Territory(History history) {
		DfWorld world = history.world();
		scale = WorldScale.of(world);
		WorldLookup lookup = new WorldLookup(world);
		int perTile = Math.clamp(FINEST / Math.max(world.width(), world.height()), 1, 12);
		width = world.width() * perTile;
		height = world.height() * perTile;
		// Every civilization keeps its color, whatever land it wins or loses.
		world.entities().stream().filter(e -> e.type().equals("civilization")).forEach(e -> inks.put(e.id(), INKS[inks.size() % INKS.length]));
		cell = (double) scale.blocksPerTile() / perTile;
		for (Site site : world.sites()) {
			Entity holder = lookup.civilizationOf(site);
			if (holder == null || Outlaws.isCamp(site) || SiteFate.of(history, site).kind() != SiteFate.Kind.STANDING) continue;
			WorldScale.Area area = scale.areaOf(site);
			double x = ((area.minX() + area.maxX() + 1) / 2.0 - scale.blockX(0)) / cell;
			double y = ((area.minZ() + area.maxZ() + 1) / 2.0 - scale.blockZ(0)) / cell;
			claims.put(site.id(), new Claim(holder, x, y, reach(site) * perTile));
		}
	}

	/** How many world tiles around it a settlement rules. */
	private static double reach(Site site) {
		return switch (site.type().toLowerCase(Locale.ROOT)) {
			case "town", "city", "dark fortress" -> 5;
			case "fortress", "mountain halls", "forest retreat" -> 4;
			default -> 2.5;
		};
	}

	/** Who rules this block, whether or not a player knows them. Empty in the wilderness. */
	public Optional<Entity> holderAt(int blockX, int blockZ) {
		double x = (blockX - scale.blockX(0)) / cell, y = (blockZ - scale.blockZ(0)) / cell;
		return claims.values().stream().filter(claim -> share(claim, x, y) < 1)
			.min(Comparator.comparingDouble(claim -> share(claim, x, y))).map(Claim::holder);
	}

	/** 0 at the settlement and 1 where its reach ends. */
	private static double share(Claim claim, double x, double y) {
		return Math.hypot(x - claim.x(), y - claim.y()) / claim.reach();
	}

	/** One of the colors that stand out on a map. */
	public static int ink(int index) { return INKS[Math.floorMod(index, INKS.length)]; }

	/**
	 * The land of the settlements the player knows. The others are left out from the start, because the bite they take
	 * out of a neighbor's land would show where they are.
	 */
	public Borders knownBy(Set<Integer> known) {
		return drawnBy(known, site -> Optional.of(claims.get(site).holder()).map(holder -> new Borders.Realm(Names.title(holder.name()), inks.get(holder.id()))));
	}

	/** The same land, with whatever is so in each settlement in place of who holds it. Those without anything are left out. */
	public Borders drawnBy(Set<Integer> known, IntFunction<Optional<Borders.Realm>> what) {
		List<Borders.Realm> realms = new ArrayList<>();
		int[] cells = new int[width * height];
		Arrays.fill(cells, -1);
		double[] nearest = new double[cells.length];
		Arrays.fill(nearest, 1);
		for (int id : known.stream().sorted().toList()) {
			Claim claim = claims.get(id);
			Borders.Realm drawn = claim == null ? null : what.apply(id).orElse(null);
			if (drawn == null) continue;
			if (!realms.contains(drawn)) realms.add(drawn);
			int realm = realms.indexOf(drawn);
			for (int y = Math.max(0, (int) (claim.y() - claim.reach())); y < Math.min(height, claim.y() + claim.reach()); y++) {
				for (int x = Math.max(0, (int) (claim.x() - claim.reach())); x < Math.min(width, claim.x() + claim.reach()); x++) {
					double distance = share(claim, x + 0.5, y + 0.5);
					if (distance >= nearest[y * width + x]) continue;
					nearest[y * width + x] = distance;
					cells[y * width + x] = realm;
				}
			}
		}
		return realms.isEmpty() ? Borders.NONE : Borders.of(width, height, realms, cells);
	}
}
