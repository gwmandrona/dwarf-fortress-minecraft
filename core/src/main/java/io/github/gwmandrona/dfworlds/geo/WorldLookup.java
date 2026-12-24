package io.github.gwmandrona.dfworlds.geo;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** Answers questions about places and civilizations by Minecraft block position. */
public final class WorldLookup {
	/** AT_PEACE means a past war ended. Two civilizations that never fought are UNKNOWN. */
	public enum Relation { AT_WAR, AT_PEACE, UNKNOWN }

	private final DfWorld world;
	private final WorldScale scale;
	private final Map<Coord, Region> regions = new HashMap<>();

	public WorldLookup(DfWorld world) {
		this.world = world;
		this.scale = WorldScale.of(world);
		for (Region region : world.regions()) {
			for (Coord tile : region.tiles()) {
				regions.put(tile, region);
			}
		}
	}

	public WorldScale scale() {
		return scale;
	}

	/** The world tile at the position, which has its evilness and savagery. */
	public WorldTile tileAt(int blockX, int blockZ) {
		Coord coord = scale.tileAt(blockX, blockZ);
		return world.tile(coord.x(), coord.y());
	}

	/** The region at the position, or null off the map. */
	public Region regionAt(int blockX, int blockZ) {
		return regions.get(scale.tileAt(blockX, blockZ));
	}

	/** The site whose edge is nearest, or null if the world has none. */
	public Site nearestSite(int blockX, int blockZ) {
		return world.sites().stream().min(Comparator.comparingDouble(site -> distanceTo(site, blockX, blockZ))).orElse(null);
	}

	/** Blocks to the site's nearest edge, or 0 inside it. */
	public double distanceTo(Site site, int blockX, int blockZ) {
		WorldScale.Area area = scale.areaOf(site);
		int dx = Math.max(0, Math.max(area.minX() - blockX, blockX - area.maxX()));
		int dz = Math.max(0, Math.max(area.minZ() - blockZ, blockZ - area.maxZ()));
		return Math.hypot(dx, dz);
	}

	/** The civilization that holds the site now, or null if nobody does. */
	public Entity civilizationOf(Site site) {
		return civilizationOf(world.entity(site.ownerId()));
	}

	/** The civilization a group belongs to, such as a town's government, or null if it has none. */
	public Entity civilizationOf(Entity group) {
		return civilizationOf(world, group);
	}

	public static Entity civilizationOf(DfWorld world, Entity group) {
		Entity current = group;
		for (int steps = 0; current != null && steps < 8; steps++) {
			if (current.type().equals("civilization")) {
				return current;
			}
			Entity parent = null;
			for (Entity.Link link : current.links()) {
				if (link.type().equals("PARENT")) {
					parent = world.entity(link.targetId());
				}
			}
			current = parent;
		}
		return null;
	}

	public Relation relation(Entity first, Entity second) {
		Relation relation = Relation.UNKNOWN;
		for (EventCollection war : world.eventCollections()) {
			boolean between = war.aggressorId() == first.id() && war.defenderId() == second.id()
				|| war.aggressorId() == second.id() && war.defenderId() == first.id();
			if (between && war.type().equals("war")) {
				if (war.endYear() == -1) {
					return Relation.AT_WAR;
				}
				relation = Relation.AT_PEACE;
			}
		}
		return relation;
	}
}
