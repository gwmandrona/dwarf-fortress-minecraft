package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.scar.Remembrance;
import io.github.gwmandrona.dfworlds.scar.Scar;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import io.github.gwmandrona.dfworlds.scar.Scars;
import io.github.gwmandrona.dfworlds.ui.Territory;
import io.github.gwmandrona.dfworlds.building.Yard;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** One exported world as the story code sees it: its history, and where everything stands in blocks. Safe to share between threads. */
public final class StoryLevel {
	/** How far past the last building a town still counts as the town. */
	private static final int OUTSKIRTS = 12;
	/** From the bell of a place that a player founded to its edge. */
	static final int FOUNDED_RADIUS = 48;
	private static final int LONGEST_STAIR = 48;
	/** Room kept above a street, so that branches hang over it and not into it. */
	private static final int STREET_HEIGHT = 4;
	/** The widest trunks are two blocks, and lean a little. */
	private static final int TRUNK = 2;

	/**
	 * A town plan at its place in the world. {@code hallY} is the floor of its underground halls and {@code gateY} the
	 * floor of the gate above them. Neither means anything for a town on the surface. {@code wayDown} leads on to the caverns.
	 */
	public record PlacedSite(Site site, TownPlan plan, int centerX, int centerZ, int hallY, int gateY,
			Optional<DeepStair> wayDown) {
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
		/** From steps in the building itself, whose door is in the south, however it is turned. */
		public BlockPos at(int dx, int dy, int dz) {
			return new BlockPos(x + plot.turnX(dx, dz), floorY + dy, z + plot.turnZ(dx, dz));
		}

		/** A block as it has to be turned to stand in this building. */
		BlockState turn(BlockState state) { return state.rotate(rotation()); }

		Rotation rotation() {
			return switch (plot.facing()) {
				case NORTH -> Rotation.CLOCKWISE_180;
				case WEST -> Rotation.CLOCKWISE_90;
				case EAST -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};
		}

		/** True within its walls, from its floor to its highest ceiling. */
		public boolean contains(double atX, double atY, double atZ) {
			return Math.abs(atX - x - 0.5) <= plot.reachX() + 0.5 && Math.abs(atZ - z - 0.5) <= plot.reachZ() + 0.5 && atY >= floorY && atY <= floorY + plot.height();
		}
	}

	/**
	 * How a town changed since the export, as far as it can be seen there.
	 *
	 * @param houses   finished ones, which are not in the {@link TownPlan}
	 * @param deserted the {@link #key} of each house that nobody lives in
	 * @param wall     how many rings of plots its wall goes around, or 0 if it has none
	 * @param owned    the key of each house that belongs to a player
	 */
	public record Growth(List<TownPlan.Plot> houses, Set<Integer> deserted, int wall, Set<Integer> owned) {
		static final Growth NONE = new Growth(List.of(), Set.of(), 0, Set.of());
	}

	/** How far roofs, chimneys and branches reach over the edge of a plot. */
	static final int EAVES = 3;
	/** Villages up to this number keep houses of the first kind. */
	private volatile int firstVillages = -1, straightVillages = -1;

	private final StoryLevel built;
	/** The same without {@link #growth}. */
	private final StoryLevel plain;
	private final Map<Integer, Growth> growth;
	private final Map<Integer, List<TownPlan.Open>> yards = new ConcurrentHashMap<>();
	private static final int YARD_HEIGHT = 8;
	private final DfWorld world;
	private final SurfaceHeight ground;
	private final SurfaceHeight dry;
	private final DeepStair.CavernFloor cavern;
	private final History history;
	private final Residents residents;
	private final QuestMaker questMaker;
	private final Map<String, Quest> quests = new HashMap<>();
	private final List<PlacedSite> places = new ArrayList<>();
	private final Map<Long, List<PlacedPlot>> plotsByChunk = new HashMap<>();
	private final Map<Long, List<PlacedSite>> hallsByChunk = new HashMap<>();
	private final Map<Long, List<PlacedSite>> streetsByChunk = new HashMap<>();
	private final Map<Integer, List<PlacedPlot>> plotsBySite = new HashMap<>();
	/** Worked out when first asked for. */
	private Territory territory;
	/** Where battles and beasts left their marks, those before the export first. */
	private final List<Scar> scars;
	private final Map<Long, List<Scar>> scarsByChunk;
	/** By the id of the scar. Shared by all that came from the same export. */
	private final Map<Integer, Battleground> grounds;
	private Remembrance remembrance;
	/** What lies below lairs, tombs and the like. Shared by all that came from the same export. */
	private final DungeonMap dungeons;

	/**
	 * @param ground the highest solid block, which can be under water
	 * @param dry    the highest block of ground or water
	 * @param cavern the floor of the first cavern, where there is one
	 */
	public StoryLevel(DfWorld world, SurfaceHeight ground, SurfaceHeight dry, DeepStair.CavernFloor cavern) { this(world, ground, dry, cavern, Set.of()); }

	/** @param first the sites that players saw before buildings had looks. They stay as they are. */
	public StoryLevel(DfWorld world, SurfaceHeight ground, SurfaceHeight dry, DeepStair.CavernFloor cavern, Set<Integer> first) { this(world, ground, dry, cavern, first, first, first, first); }

	/**
	 * @param first     the sites that players saw before buildings had looks. They stay as they are.
	 * @param hallless  those that players saw before there were trading halls
	 * @param shallow   those that players saw before there were dungeons
	 * @param straight  those that players saw while all streets were straight
	 */
	public StoryLevel(DfWorld world, SurfaceHeight ground, SurfaceHeight dry, DeepStair.CavernFloor cavern, Set<Integer> first, Set<Integer> hallless, Set<Integer> shallow, Set<Integer> straight) {
		built = this;
		plain = this;
		growth = Map.of();
		this.cavern = cavern;
		this.world = world;
		this.ground = ground;
		this.dry = dry;
		history = new History(world);
		residents = new Residents(history);
		WorldScale scale = WorldScale.of(world);
		for (Site site : world.sites()) {
			WorldScale.Area area = scale.areaOf(site);
			PlacedSite place = place(site, (area.minX() + area.maxX() + 1) / 2, (area.minZ() + area.maxZ() + 1) / 2, first.contains(site.id()), !hallless.contains(site.id()), !straight.contains(site.id()));
			places.add(place);
			if (place.plan().underground()) {
				forChunks(place.centerX(), place.centerZ(), place.plan().radius(), place.plan().radius(),
					chunk -> addHalls(chunk, place));
				place.wayDown().ifPresent(way -> {
					// From the edge of the halls to the far side of the platform.
					int reachZ = way.length() / 2 + 8, z = place.centerZ() + way.side() * (place.plan().radius() + reachZ - 4);
					forChunks(place.centerX() + way.x(), z, 8, reachZ, chunk -> addHalls(chunk, place));
				});
			}
			place.plan().plots().forEach(plot -> index(place, plot));
			int streets = Streets.reach(place.plan());
			forChunks(place.centerX(), place.centerZ(), streets, streets, chunk -> streetsByChunk.computeIfAbsent(chunk, k -> new ArrayList<>()).add(place));
		}
		dungeons = new DungeonMap(this, shallow);
		questMaker = new QuestMaker(history, residents, site -> dungeons.of(site).isPresent());
		questMaker.open(List.of()).forEach(q -> quests.put(q.key(), q));
		grounds = new ConcurrentHashMap<>();
		scars = Scars.exported(history, outskirts(), ground, dry);
		scarsByChunk = byChunk(scars);
	}

	/** Where the towns of the export are, which is where nothing else may lie. */
	private List<Scars.Town> outskirts() { return built.places.stream().map(p -> new Scars.Town(p.site().id(), p.centerX(), p.centerZ(), p.plan().radius())).toList(); }

	private static Map<Long, List<Scar>> byChunk(List<Scar> scars) {
		Map<Long, List<Scar>> all = new HashMap<>();
		for (Scar scar : scars) forChunks(scar.x(), scar.z(), Scar.LENGTH + 1, Scar.LENGTH + 1, chunk -> all.computeIfAbsent(chunk, k -> new ArrayList<>()).add(scar));
		return all;
	}

	private static List<Scar> all(List<Scar> before, List<Scar> later) {
		List<Scar> all = new ArrayList<>(before);
		all.addAll(later);
		return List.copyOf(all);
	}

	/** The same places after some of history went by. The towns keep the layout they were built with. */
	private StoryLevel(StoryLevel built, History history, Map<String, Quest> promised) {
		this.built = built;
		plain = this;
		growth = Map.of();
		this.history = history;
		world = history.world();
		cavern = built.cavern;
		ground = built.ground;
		dry = built.dry;
		residents = new Residents(history);
		dungeons = built.dungeons;
		questMaker = new QuestMaker(history, residents, site -> dungeons.of(site).isPresent());
		quests.putAll(promised);
		questMaker.open(List.of()).forEach(q -> quests.put(q.key(), q));
		plotsByChunk.putAll(built.plotsByChunk);
		hallsByChunk.putAll(built.hallsByChunk);
		streetsByChunk.putAll(built.streetsByChunk);
		for (PlacedSite old : built.places) {
			Site site = world.site(old.site().id());
			TownPlan plan = new TownPlan(site.id(), SiteFate.of(history, site), old.plan().plots(), old.plan().underground(), old.plan().radius(), old.plan().ways());
			PlacedSite place = new PlacedSite(site, plan, old.centerX(), old.centerZ(), old.hallY(), old.gateY(), old.wayDown());
			places.add(place);
			plotsBySite.put(site.id(), built.plotsOf(site.id()).stream().map(p -> new PlacedPlot(place, p.plot(), p.x(), p.floorY(), p.z())).toList());
		}
		for (Site site : world.sites()) {
			if (built.world.site(site.id()) != null) continue;
			PlacedSite place = site.fields().has(Events.PLAYER) ? founded(history, site) : village(history, site);
			places.add(place);
			if (!place.plan().plots().isEmpty()) plotsBySite.put(site.id(), place.plan().plots().stream().map(p -> onSurface(place, p)).toList());
		}
		grounds = built.grounds;
		List<HistoricalEvent> since = world.events().stream().filter(e -> built.world.event(e.id()) == null).toList();
		scars = since.isEmpty() ? built.scars : all(built.scars, Scars.since(history, since, built.scars, outskirts(), ground, dry));
		scarsByChunk = byChunk(scars);
	}

	/** The same with what was built or given up since. */
	private StoryLevel(StoryLevel plain, Map<Integer, Growth> growth) {
		this.plain = plain;
		this.growth = growth;
		built = plain.built;
		history = plain.history;
		world = plain.world;
		cavern = plain.cavern;
		ground = plain.ground;
		dry = plain.dry;
		residents = plain.residents;
		questMaker = plain.questMaker;
		dungeons = plain.dungeons;
		quests.putAll(plain.quests);
		plotsByChunk.putAll(plain.plotsByChunk);
		hallsByChunk.putAll(plain.hallsByChunk);
		streetsByChunk.putAll(plain.streetsByChunk);
		plotsBySite.putAll(plain.plotsBySite);
		grounds = plain.grounds;
		scars = plain.scars;
		scarsByChunk = plain.scarsByChunk;
		for (PlacedSite old : plain.places) {
			Growth grown = growth.getOrDefault(old.site().id(), Growth.NONE);
			// Halls reach further than the houses above them.
			int radius = old.plan().underground() ? old.plan().radius() : Math.max(old.plan().radius(), Math.max(grown.wall() == 0 ? 0 : TownWall.reach(grown.wall()),
				grown.houses().stream().mapToInt(p -> Math.max(Math.abs(p.x()) + p.reachX(), Math.abs(p.z()) + p.reachZ())).max().orElse(0)));
			PlacedSite place = radius == old.plan().radius() ? old : new PlacedSite(old.site(), new TownPlan(old.plan().siteId(), old.plan().fate(), old.plan().plots(),
				old.plan().underground(), radius, old.plan().ways()), old.centerX(), old.centerZ(), old.hallY(), old.gateY(), old.wayDown());
			places.add(place);
			if (place == old && grown.houses().isEmpty()) continue;
			List<PlacedPlot> plots = new ArrayList<>(plain.plotsOf(old.site().id()).stream().map(p -> new PlacedPlot(place, p.plot(), p.x(), p.floorY(), p.z())).toList());
			for (TownPlan.Plot house : grown.houses()) {
				PlacedPlot placed = onSurface(place, house);
				plots.add(placed);
				forChunks(placed.x(), placed.z(), reach(house.reachX()), reach(house.reachZ()), chunk -> {
					List<PlacedPlot> here = new ArrayList<>(plotsByChunk.getOrDefault(chunk, List.of()));
					here.add(placed);
					plotsByChunk.put(chunk, here);
				});
			}
			plotsBySite.put(old.site().id(), List.copyOf(plots));
		}
	}

	/** This world with its towns as they have grown. */
	StoryLevel with(Map<Integer, Growth> growth) { return growth.isEmpty() ? plain : new StoryLevel(plain, Map.copyOf(growth)); }

	Growth growthOf(int site) { return growth.getOrDefault(site, Growth.NONE); }

	/** True for a house that nobody lives in any more. */
	public boolean isDeserted(PlacedPlot placed) { return growthOf(placed.place().site().id()).deserted().contains(key(placed)); }

	/** True for a house that a player bought. Nobody else lives there, and what history does to the town leaves it alone. */
	public boolean isOwned(PlacedPlot placed) { return growthOf(placed.place().site().id()).owned().contains(key(placed)); }

	/** The next gateway on the way, or the end of it if no town wall lies between. */
	Vec3 throughGate(Vec3 from, Vec3 to) {
		for (Map.Entry<Integer, Growth> grown : growth.entrySet()) {
			PlacedSite place = grown.getValue().wall() == 0 ? null : place(grown.getKey()).orElse(null);
			if (place == null) continue;
			int[] gate = TownWall.detour(grown.getValue().wall(), Mth.floor(from.x) - place.centerX(), Mth.floor(from.z) - place.centerZ(),
				Mth.floor(to.x) - place.centerX(), Mth.floor(to.z) - place.centerZ());
			if (gate != null) return new Vec3(place.centerX() + gate[0] + 0.5, dry.at(place.centerX() + gate[0], place.centerZ() + gate[1]) + 1, place.centerZ() + gate[1] + 0.5);
		}
		return to;
	}

	/** Tells the buildings of one site apart, also after the game was saved. */
	static int key(PlacedPlot placed) {
		TownPlan.Plot plot = placed.plot();
		return (plot.x() + 512) * 2048 + (plot.z() + 512) * 2 + (isCarved(placed) ? 1 : 0);
	}

	/** A building on the ground, also if the site is under it. */
	PlacedPlot onSurface(PlacedSite place, TownPlan.Plot plot) {
		int x = place.centerX() + plot.x(), z = place.centerZ() + plot.z();
		return new PlacedPlot(place, plot, x, floor(plot, x, z), z);
	}

	private static int reach(int half) { return half + Math.max(Doorsteps.REACH, EAVES) + 1; }

	/** The height of most of the ground under a building, so that it is neither buried nor on stilts. */
	private int floor(TownPlan.Plot plot, int x, int z) {
		if (plot.look() == null || plot.use() == TownPlan.Use.GATE || !plot.look().kind().hasWalls()) return dry.at(x, z);
		int[] heights = new int[9];
		int next = 0;
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) heights[next++] = dry.at(x + dx * plot.reachX(), z + dz * plot.reachZ());
		Arrays.sort(heights);
		return heights[4];
	}

	/** Call it before the first {@link #after}. */
	void keepVillages(int last, int straight) {
		firstVillages = last;
		straightVillages = straight;
	}

	/** A village that settlers founded. It begins as a camp. */
	private PlacedSite village(History history, Site site) {
		int x = site.fields().getInt("x"), z = site.fields().getInt("z"), y = dry.at(x, z);
		return new PlacedSite(site, site.id() <= built.firstVillages ? Expansion.village(history, site) : Expansion.dressedVillage(history, site, site.id() > built.straightVillages), x, z, y, y, Optional.empty());
	}

	/** True for what settlers founded since the export, and not a player. */
	boolean isVillage(Site site) { return built.world.site(site.id()) == null && !site.fields().has(Events.PLAYER); }

	/** A place that a player founded. All that stands there is what players built, around the bell in its middle. */
	private static PlacedSite founded(History history, Site site) {
		int bell = site.fields().getInt("y");
		return new PlacedSite(site, new TownPlan(site.id(), SiteFate.of(history, site), List.of(), false, FOUNDED_RADIUS),
			site.fields().getInt("x"), site.fields().getInt("z"), bell, bell, Optional.empty());
	}

	/**
	 * This world as it is after more history. Safe to call from any thread.
	 *
	 * @param promised quests that players know about, which may no longer be on offer
	 */
	public StoryLevel after(History now, Map<String, Quest> promised) {
		return new StoryLevel(built, now, promised);
	}

	/** The world as it was exported, which is how its towns were first built. */
	public StoryLevel built() { return built; }

	private void addHalls(long chunk, PlacedSite place) {
		List<PlacedSite> here = hallsByChunk.computeIfAbsent(chunk, k -> new ArrayList<>());
		if (!here.contains(place)) here.add(place);
	}

	private PlacedSite place(Site site, int x, int z, boolean first, boolean trading, boolean winding) {
		TownPlan plan = first ? TownPlan.first(history, residents, site) : TownPlan.of(history, residents, site, trading, winding);
		int gate = dry.at(x, z);
		if (!plan.underground()) return new PlacedSite(site, plan, x, z, gate, gate, Optional.empty());
		int lowest = gate;
		for (int dx = -plan.radius(); dx <= plan.radius(); dx += 8) {
			for (int dz = -plan.radius(); dz <= plan.radius(); dz += 8) lowest = Math.min(lowest, ground.at(x + dx, z + dz));
		}
		// On a steep mountainside, some rooms may show on the slope. The alternative is a stair nobody wants to climb.
		int hall = Math.max(lowest - Halls.DEPTH - Halls.highest(plan), gate - LONGEST_STAIR);
		return new PlacedSite(site, plan, x, z, hall, gate, DeepStair.find(plan, x, z, hall, ground, cavern));
	}

	private void index(PlacedSite place, TownPlan.Plot plot) {
		int x = place.centerX() + plot.x(), z = place.centerZ() + plot.z();
		boolean spare = plot.use() == TownPlan.Use.HOME && plot.ownerId() < 0;
		if (spare && !carved(place, plot) && dry.at(x, z) > ground.at(x, z)) return;
		// Buildings that history needs stand on piers when they would be in water.
		PlacedPlot placed = new PlacedPlot(place, plot, x, carved(place, plot) ? place.hallY() : floor(plot, x, z), z);
		plotsBySite.computeIfAbsent(place.site().id(), k -> new ArrayList<>()).add(placed);
		if (carved(place, plot)) return;
		forChunks(x, z, reach(plot.reachX()), reach(plot.reachZ()),
			chunk -> plotsByChunk.computeIfAbsent(chunk, k -> new ArrayList<>()).add(placed));
	}

	/** True for the rooms in an exported plan that {@link Halls} makes, which are not built one by one. */
	private static boolean carved(PlacedSite place, TownPlan.Plot plot) {
		return place.plan().underground() && plot.use() != TownPlan.Use.GATE;
	}

	/** The same for a building that has its place, because people of a mountain also build houses in front of it. */
	static boolean isCarved(PlacedPlot placed) {
		return carved(placed.place(), placed.plot()) && placed.floorY() == placed.place().hallY();
	}

	private static void forChunks(int x, int z, int reachX, int reachZ, LongConsumer action) {
		for (int cx = x - reachX >> 4; cx <= x + reachX >> 4; cx++) {
			for (int cz = z - reachZ >> 4; cz <= z + reachZ >> 4; cz++) action.accept(ChunkPos.pack(cx, cz));
		}
	}

	public DfWorld world() { return world; }
	public SurfaceHeight ground() { return ground; }
	public SurfaceHeight dry() { return dry; }
	public History history() { return history; }
	public Residents residents() { return residents; }
	public QuestMaker questMaker() { return questMaker; }
	public List<PlacedSite> places() { return places; }

	/** What lies below a place, if anything does. */
	public Optional<PlacedDungeon> dungeonOf(int site) { return dungeons.of(site); }

	/** From the middle of a place to its edge, also below the ground. */
	int reach(PlacedSite place) { return dungeonOf(place.site().id()).map(d -> Math.max(place.plan().radius(), d.dungeon().reach())).orElse(place.plan().radius()); }

	/** Dungeons that may reach into this chunk. */
	List<PlacedDungeon> dungeonsIn(ChunkPos chunk) { return dungeons.in(chunk.pack()); }

	/** The dungeon that has this block, or a block so near to it. */
	public Optional<PlacedDungeon> dungeonAt(BlockPos pos, double margin) { return dungeons.at(pos, margin); }

	/** The place that somebody is in, on the ground or below it. */
	Optional<PlacedSite> placeAround(BlockPos pos) { return dungeonAt(pos, 0).flatMap(d -> place(d.site())).or(() -> placeAt(pos.getX(), pos.getZ())); }

	/** Where battles and beasts left their marks. */
	List<Scar> scars() { return scars; }

	/** The marks that reach into this chunk. */
	List<Scar> scarsIn(int chunkX, int chunkZ) { return scarsByChunk.getOrDefault(ChunkPos.pack(chunkX, chunkZ), List.of()); }

	/** All that stands there. It looks as it did when the world was exported, or if it is younger, when it came about. */
	Battleground ground(Scar scar) {
		return grounds.computeIfAbsent(scar.id(), id -> {
			boolean later = !built.scars.contains(scar);
			return new Battleground(scar, ScarPlan.of(later ? history : built.history, scar, later ? scar.year() : built.year()), ground, dry);
		});
	}

	/** True where trees never came back after a battle, or would stand on a grave. */
	boolean isClearing(BlockPos pos) {
		for (Scar scar : built.scarsIn(pos.getX() >> 4, pos.getZ() >> 4)) {
			int east = pos.getX() - scar.x(), south = pos.getZ() - scar.z();
			if (Math.hypot(scar.ownX(east, south) / (double) Scar.WIDTH, scar.ownZ(east, south) / (double) Scar.LENGTH) < 0.95) return true;
		}
		return isByScar(pos);
	}

	/** True in and right beside a grave or anything else that a battle left. */
	boolean isByScar(BlockPos pos) {
		for (Scar scar : built.scarsIn(pos.getX() >> 4, pos.getZ() >> 4)) if (built.ground(scar).covers(pos.getX(), pos.getZ())) return true;
		return false;
	}

	/** What people remember. */
	synchronized Remembrance remembrance() {
		if (remembrance == null) remembrance = new Remembrance(history, scars);
		return remembrance;
	}

	/** Who holds which land now. */
	public synchronized Territory territory() {
		if (territory == null) territory = new Territory(history);
		return territory;
	}

	/** Any quest this world has ever offered, so accepted ones can be looked up after they close. */
	public Optional<Quest> quest(String key) { return Optional.ofNullable(quests.get(key)); }

	/** Underground settlements that reach into this chunk. */
	public List<PlacedSite> hallsIn(ChunkPos chunk) { return hallsByChunk.getOrDefault(chunk.pack(), List.of()); }

	/** Buildings above ground that reach into this chunk, doorsteps included. */
	public List<PlacedPlot> plotsIn(ChunkPos chunk) { return plotsByChunk.getOrDefault(chunk.pack(), List.of()); }
	public List<PlacedPlot> plotsOf(int siteId) { return plotsBySite.getOrDefault(siteId, List.of()); }

	/** True inside buildings and halls, from their foundations to their roofs. Lairs are left to the wild. */
	public boolean isBuilt(BlockPos pos) {
		ChunkPos chunk = ChunkPos.containing(pos);
		for (PlacedPlot placed : plotsIn(chunk)) {
			TownPlan.Plot plot = placed.plot();
			int above = pos.getY() - placed.floorY();
			if (plot.look() != null) {
				if (covers(placed, pos.getX(), pos.getZ()) && above >= -1 && above <= plot.height() || drawn(placed, pos)) return true;
				continue;
			}
			if (plot.use() != TownPlan.Use.DEN && above >= -1 && above <= plot.storeys() * Builder.STOREY + Builder.roofHeight(plot)
				&& Math.abs(pos.getX() - placed.x()) <= plot.width() / 2 && Math.abs(pos.getZ() - placed.z()) <= plot.depth() / 2) return true;
		}
		if (yardAt(pos.getX(), pos.getZ()).isPresent()) {
			int above = pos.getY() - dry.at(pos.getX(), pos.getZ());
			if (above >= 0 && above <= YARD_HEIGHT) return true;
		}
		if (dungeonAt(pos, 1).isPresent()) return true;
		for (PlacedSite place : hallsIn(chunk)) {
			if (Halls.contains(place.plan(), place.gateY() - place.hallY(), place.wayDown(),
				pos.getX() - place.centerX(), pos.getY() - place.hallY(), pos.getZ() - place.centerZ())) return true;
		}
		return false;
	}

	private static boolean covers(PlacedPlot placed, int x, int z) { return Math.abs(x - placed.x()) <= placed.plot().reachX() && Math.abs(z - placed.z()) <= placed.plot().reachZ(); }

	/** True for a block of the building itself, also where it reaches over its plot. */
	private static boolean drawn(PlacedPlot placed, BlockPos pos) {
		TownPlan.Plot plot = placed.plot();
		int east = pos.getX() - placed.x(), south = pos.getZ() - placed.z(), above = pos.getY() - placed.floorY();
		return Math.abs(east) <= plot.reachX() + EAVES && Math.abs(south) <= plot.reachZ() + EAVES && above >= -8 && Drawings.whole(plot).get(plot.ownX(east, south), above, plot.ownZ(east, south)) != null;
	}

	/** True if a building in the new style has a block here, also where it reaches over its plot. */
	boolean isDrawn(BlockPos pos) { return plotsIn(ChunkPos.containing(pos)).stream().anyMatch(p -> p.plot().look() != null && drawn(p, pos)); }

	/** Buildings above ground whose plot has this column. */
	public boolean isOnPlot(int x, int z) { return plotsIn(new ChunkPos(x >> 4, z >> 4)).stream().anyMatch(p -> covers(p, x, z)); }

	/** The field or garden that this column is in. */
	Optional<TownPlan.Open> yardAt(int x, int z) {
		for (PlacedSite place : streetsByChunk.getOrDefault(ChunkPos.pack(x >> 4, z >> 4), List.of())) {
			for (TownPlan.Open open : yards(place)) {
				if (Math.abs(x - place.centerX() - open.x()) <= Yard.REACH && Math.abs(z - place.centerZ() - open.z()) <= Yard.REACH) return Optional.of(open);
			}
		}
		return Optional.empty();
	}

	/** Worked out once for each site, from how it was laid out. */
	public List<TownPlan.Open> yards(PlacedSite place) { return built.yards.computeIfAbsent(place.site().id(), id -> place.plan().open()); }

	/** Places whose streets reach into this chunk. */
	List<PlacedSite> streetsIn(ChunkPos chunk) { return streetsByChunk.getOrDefault(chunk.pack(), List.of()); }

	/** True in the space that people need to walk along a street. */
	public boolean isOverStreet(BlockPos pos) {
		if (!isStreet(pos, 0)) return false;
		int above = pos.getY() - dry.at(pos.getX(), pos.getZ());
		return above > 0 && above <= STREET_HEIGHT;
	}

	/** True on the surface where a tree would stand in a street. */
	public boolean isByStreet(BlockPos pos) {
		return (isStreet(pos, TRUNK) || yardAt(pos.getX(), pos.getZ()).isPresent()) && pos.getY() >= dry.at(pos.getX(), pos.getZ());
	}

	boolean isStreet(BlockPos pos, int margin) {
		for (PlacedSite place : streetsByChunk.getOrDefault(ChunkPos.containing(pos).pack(), List.of())) {
			boolean wooded = place.site().type().equalsIgnoreCase("forest retreat");
			if (Streets.covers(place.plan(), wooded, pos.getX() - place.centerX(), pos.getZ() - place.centerZ(), margin)) return true;
		}
		return false;
	}

	public Optional<PlacedSite> placeAt(int x, int z) {
		return places.stream().filter(p -> p.contains(x, z)).findFirst();
	}

	public Optional<PlacedSite> place(int siteId) {
		return places.stream().filter(p -> p.site().id() == siteId).findFirst();
	}

	/** The year it is now. {@link LivingWorld} decides how fast it passes. */
	public int year() { return world.currentYear(); }
}
