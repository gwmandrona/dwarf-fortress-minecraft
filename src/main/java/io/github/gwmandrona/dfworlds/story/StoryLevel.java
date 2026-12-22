package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** One exported world as the story code sees it: its history, and where everything stands in blocks. Safe to share between threads. */
public final class StoryLevel {
	/** How far past the last building a town still counts as the town. */
	private static final int OUTSKIRTS = 12;

	/** A town plan at its place in the world. */
	public record PlacedSite(Site site, TownPlan plan, int centerX, int centerZ) {
		public boolean contains(int x, int z) {
			return distance(x, z) <= plan.radius() + OUTSKIRTS;
		}

		/** Blocks from the centre, along the longer axis. */
		public int distance(int x, int z) {
			return Math.max(Math.abs(x - centerX), Math.abs(z - centerZ));
		}
	}

	/** A building at its place in the world. {@code floorY} is its ground floor. */
	public record PlacedPlot(PlacedSite place, TownPlan.Plot plot, int x, int floorY, int z) {
		public BlockPos at(int dx, int dy, int dz) {
			return new BlockPos(x + dx, floorY + dy, z + dz);
		}
	}

	private final DfWorld world;
	private final SurfaceHeight ground;
	private final int seaLevel;
	private final History history;
	private final Residents residents;
	private final QuestMaker questMaker;
	private final Map<String, Quest> quests = new HashMap<>();
	private final List<PlacedSite> places = new ArrayList<>();
	private final Map<Long, List<PlacedPlot>> plotsByChunk = new HashMap<>();
	private final Map<Integer, List<PlacedPlot>> plotsBySite = new HashMap<>();

	public StoryLevel(DfWorld world, SurfaceHeight ground, int seaLevel) {
		this.world = world;
		this.ground = ground;
		this.seaLevel = seaLevel;
		history = new History(world);
		residents = new Residents(history);
		questMaker = new QuestMaker(history, residents);
		questMaker.open(List.of()).forEach(q -> quests.put(q.key(), q));
		WorldScale scale = WorldScale.of(world);
		for (Site site : world.sites()) {
			WorldScale.Area area = scale.areaOf(site);
			PlacedSite place = new PlacedSite(site, TownPlan.of(history, residents, site),
				(area.minX() + area.maxX() + 1) / 2, (area.minZ() + area.maxZ() + 1) / 2);
			places.add(place);
			place.plan().plots().forEach(plot -> index(place, plot));
		}
	}

	private void index(PlacedSite place, TownPlan.Plot plot) {
		int x = place.centerX() + plot.x(), z = place.centerZ() + plot.z();
		// Buildings on the shore stand on piers rather than under water.
		PlacedPlot placed = new PlacedPlot(place, plot, x, Math.max(ground.at(x, z), seaLevel), z);
		plotsBySite.computeIfAbsent(place.site().id(), k -> new ArrayList<>()).add(placed);
		int halfWidth = plot.width() / 2, halfDepth = plot.depth() / 2;
		for (int cx = x - halfWidth >> 4; cx <= x + halfWidth >> 4; cx++) {
			for (int cz = z - halfDepth >> 4; cz <= z + halfDepth >> 4; cz++) {
				plotsByChunk.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new ArrayList<>()).add(placed);
			}
		}
	}

	public DfWorld world() { return world; }
	public SurfaceHeight ground() { return ground; }
	public History history() { return history; }
	public Residents residents() { return residents; }
	public QuestMaker questMaker() { return questMaker; }
	public List<PlacedSite> places() { return places; }

	/** Any quest this world has ever offered, so accepted ones can be looked up after they close. */
	public Optional<Quest> quest(String key) { return Optional.ofNullable(quests.get(key)); }

	public List<PlacedPlot> plotsIn(ChunkPos chunk) { return plotsByChunk.getOrDefault(chunk.pack(), List.of()); }
	public List<PlacedPlot> plotsOf(int siteId) { return plotsBySite.getOrDefault(siteId, List.of()); }

	public Optional<PlacedSite> placeAt(int x, int z) {
		return places.stream().filter(p -> p.contains(x, z)).findFirst();
	}

	public Optional<PlacedSite> place(int siteId) {
		return places.stream().filter(p -> p.site().id() == siteId).findFirst();
	}

	/** Each Minecraft day is one Dwarf Fortress day, and its year has 336 of them. */
	public int year(long gameTime) {
		return world.currentYear() + (int) (gameTime / 24_000 / 336);
	}
}
