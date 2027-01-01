package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.terrain.BiomeTraits.Climate;
import io.github.gwmandrona.dfworlds.terrain.BiomeTraits.Kind;
import io.github.gwmandrona.dfworlds.terrain.Column.Feature;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;

/**
 * The whole landscape as a pure function of position: any column can be asked for in any order, from any thread, and
 * always gives the same answer. The export has one value per world tile; everything finer is generated here.
 */
public final class DfTerrain implements SurfaceHeight {
	/** Lowest block, inclusive. */
	public static final int MIN_Y = -256;
	/** Height limit, exclusive. */
	public static final int MAX_Y = 320;
	/** Y of the topmost ocean water block. */
	public static final int SEA_LEVEL = 62;
	private static final int HIGHEST_GROUND = 300;
	private static final double THIN_AIR = 205;
	/** How land was made before mountains had cliffs and biomes had shapes of their own. Saves that began with it keep it. */
	public static final int FIRST_LAND = 0;
	/** How new worlds are made. Raise it when the shape of land changes, and keep the older ways working. */
	public static final int NEWEST_LAND = 1;
	/** Side of the area, in blocks, whose columns are remembered. A power of two. */
	private static final int MEMORY = 256;

	private final TerrainInput in;
	private final WorldScale scale;
	private final int blocksPerTile;
	private final Hydrology water;
	private final PathNetwork rivers;
	private final PathNetwork roads;
	private final Climate[] climate;
	private final Underground underground;
	private final StrangePlants plants;
	private final Noise warpX;
	private final Noise warpY;
	private final Noise coast;
	private final Noise bumps;
	private final Noise ridges;
	/** Per tile: 1 for mountains down to about 0.1 for plains. */
	private final double[] roughness;
	private final List<Pad> pads = new ArrayList<>();
	/** Per tile, the lava surface of its volcano. */
	private final int[] craterLava;
	/** Null for {@link #FIRST_LAND}. */
	private final Relief relief;
	private final Ponds ponds;
	private final Boulders boulders;
	private final Caves caves;
	/** Columns that were asked for lately. Threads may overwrite each other's, which costs time but nothing else. */
	private final Spot[] memory = new Spot[MEMORY * MEMORY];

	/** A column, and with it what {@link Cover} needs to know about the place. The mix is null in first land. */
	record Spot(int x, int z, Column column, double[] mix, double snowLine, double wild, double fire, int roof, boolean sea) {
	}

	public DfTerrain(DfWorld world, long seed) {
		this(world, seed, true);
	}

	/** @param realRock whether to use the rock layers in the export, if it has them */
	public DfTerrain(DfWorld world, long seed, boolean realRock) {
		this(world, seed, realRock, NEWEST_LAND);
	}

	/** @param land which way of making land to follow, {@link #NEWEST_LAND} for new worlds */
	public DfTerrain(DfWorld world, long seed, boolean realRock, int land) {
		this(input(world, realRock), WorldScale.of(world), seed, land, List.copyOf(world.sites()));
	}

	private static TerrainInput input(DfWorld world, boolean realRock) {
		TerrainInput in = TerrainInput.from(world);
		if (!realRock) {
			in.rock = null;
		}
		return in;
	}

	DfTerrain(TerrainInput in, WorldScale scale, long seed) {
		this(in, scale, seed, NEWEST_LAND, List.of());
	}

	private DfTerrain(TerrainInput in, WorldScale scale, long seed, int land, List<Site> sites) {
		if (in.width == 0 || in.height == 0) {
			throw new IllegalArgumentException("The export has no world_map.csv, which the terrain needs");
		}
		this.in = in;
		this.scale = scale;
		blocksPerTile = scale.blocksPerTile();
		relief = land == FIRST_LAND ? null : new Relief(in, scale, sites, seed + 20);
		if (relief != null) {
			boolean[] taken = new boolean[in.biome.length];
			for (Site site : sites) {
				WorldScale.Area area = scale.areaOf(site);
				for (int y = clampTile(scale.tileY(area.minZ() - 30), in.height); y <= clampTile(scale.tileY(area.maxZ() + 30), in.height); y++) {
					for (int x = clampTile(scale.tileX(area.minX() - 30), in.width); x <= clampTile(scale.tileX(area.maxX() + 30), in.width); x++) taken[in.index(x, y)] = true;
				}
			}
			Brooks.add(in, tile -> taken[tile] || in.roadDirs[tile] != 0, seed + 30);
		}
		water = new Hydrology(in);
		rivers = PathNetwork.rivers(in, water, seed + 1, blocksPerTile);
		roads = PathNetwork.roads(in, seed + 2, blocksPerTile);
		climate = climates(in);
		warpX = new Noise(seed + 3);
		warpY = new Noise(seed + 4);
		coast = new Noise(seed + 5);
		bumps = new Noise(seed + 6);
		ridges = new Noise(seed + 7);
		roughness = new double[in.biome.length];
		for (int i = 0; i < roughness.length; i++) {
			roughness[i] = switch (BiomeTraits.kind(in.biomeAt(i))) {
				case MOUNTAIN -> 1;
				case WETLAND, OCEAN, LAKE -> 0.06;
				case FOREST -> 0.28;
				case DESERT, ICE -> 0.2;
				case PLAIN -> in.biomeAt(i) == Biome.SHRUBLAND_TEMPERATE || in.biomeAt(i) == Biome.SHRUBLAND_TROPICAL
					? 0.4 : 0.15;
			};
		}
		for (Site site : in.builtSites) {
			WorldScale.Area area = scale.areaOf(site);
			double u = scale.tileX((area.minX() + area.maxX()) / 2);
			double v = scale.tileY((area.minZ() + area.maxZ()) / 2);
			pads.add(new Pad(area, Math.max(SEA_LEVEL + 3, smoothGround(bentX(u, v) - 0.5, bentY(u, v) - 0.5))));
		}
		ponds = relief == null ? null : new Ponds(seed + 31, this::dryHeight, this::pondChance);
		boulders = relief == null ? null : new Boulders(seed + 32);
		underground = new Underground(in, scale, seed + 8, relief);
		caves = relief == null ? null : new Caves(seed + 40, (x, z) -> {
			int[] way = underground.passageNear(0, x, z, this::column);
			return way != null && Math.hypot(way[0] - x, way[1] - z) < 90;
		});
		plants = new StrangePlants(in, seed + 9);
		craterLava = new int[in.biome.length];
		fillCraters();
	}

	/** Mountains have no climate of their own in DF's biome list, so they take it from the nearest other land. */
	private static Climate[] climates(TerrainInput in) {
		Climate[] result = new Climate[in.biome.length];
		for (int i = 0; i < result.length; i++) {
			Biome biome = in.biomeAt(i);
			if (BiomeTraits.kind(biome) != Kind.MOUNTAIN) {
				result[i] = BiomeTraits.climate(biome);
				continue;
			}
			int x0 = i % in.width;
			int y0 = i / in.width;
			int best = Integer.MAX_VALUE;
			result[i] = Climate.TEMPERATE;
			for (int y = Math.max(0, y0 - 12); y <= Math.min(in.height - 1, y0 + 12); y++) {
				for (int x = Math.max(0, x0 - 12); x <= Math.min(in.width - 1, x0 + 12); x++) {
					Biome other = in.biomeAt(in.index(x, y));
					int distance = (x - x0) * (x - x0) + (y - y0) * (y - y0);
					if (BiomeTraits.kind(other) != Kind.MOUNTAIN && distance < best) {
						best = distance;
						result[i] = BiomeTraits.climate(other);
					}
				}
			}
		}
		return result;
	}

	public WorldScale scale() {
		return scale;
	}

	@Override
	public int at(int blockX, int blockZ) {
		return column(blockX, blockZ).groundY();
	}

	/** Tile borders are bent by up to about a fifth of a tile so that they do not look like a grid. */
	private double bentX(double u, double v) {
		return u + 0.2 * warpX.at(u / 1.6, v / 1.6);
	}

	private double bentY(double u, double v) {
		return v + 0.2 * warpY.at(u / 1.6, v / 1.6);
	}

	/** The block where a world tile's centre ended up after its borders were bent, as {x, z}. */
	public int[] centreOf(Coord tile) {
		double u = tile.x() + 0.5;
		double v = tile.y() + 0.5;
		for (int i = 0; i < 20; i++) {
			double du = tile.x() + 0.5 - bentX(u, v);
			double dv = tile.y() + 0.5 - bentY(u, v);
			u += du;
			v += dv;
		}
		return new int[] {
			(int) Math.round((u - scale.tileX(0)) * blocksPerTile),
			(int) Math.round((v - scale.tileY(0)) * blocksPerTile)};
	}

	/** A dry spot for new players: beside a town that still has an owner, or else the land nearest the middle of the map. */
	public int[] startingPoint(DfWorld world) {
		for (String type : new String[] {"town", "hamlet", "hillocks", "forest retreat", "fortress"}) {
			for (Site site : world.sites()) {
				if (!site.type().equals(type) || site.ownerId() < 0) {
					continue;
				}
				WorldScale.Area area = scale.areaOf(site);
				int middleX = (area.minX() + area.maxX()) / 2;
				int middleZ = (area.minZ() + area.maxZ()) / 2;
				int[][] sides = {{area.minX() - 12, middleZ}, {area.maxX() + 12, middleZ}, {middleX, area.minZ() - 12}, {middleX, area.maxZ() + 12}};
				for (int[] side : sides) {
					Feature feature = column(side[0], side[1]).feature();
					if (feature == Feature.LAND || feature == Feature.ROAD) {
						return side;
					}
				}
			}
		}
		int[] best = {0, 0};
		double nearest = Double.MAX_VALUE;
		for (int i = 0; i < in.biome.length; i++) {
			double distance = Math.hypot(i % in.width - in.width / 2, i / in.width - in.height / 2);
			Kind kind = BiomeTraits.kind(in.biomeAt(i));
			if (distance < nearest && kind != Kind.OCEAN && kind != Kind.LAKE && kind != Kind.MOUNTAIN) {
				nearest = distance;
				best = centreOf(new Coord(i % in.width, i / in.width));
			}
		}
		return best;
	}

	/** One line on what the export says about a place, for debugging and the curious. */
	public String describe(DfWorld world, int blockX, int blockZ) {
		Column column = column(blockX, blockZ);
		WorldTile tile = world.tile(column.tileX(), column.tileY());
		return "%s at world tile %d, %d: %s, elevation %d, savagery %d, evilness %d%s".formatted(
			world.englishName().isEmpty() ? world.name() : world.englishName(), tile.x(), tile.y(),
			tile.biome().name().toLowerCase(Locale.ROOT).replace('_', ' '), tile.elevation(), tile.savagery(), tile.evilness(),
			column.feature() == Feature.LAND ? "" : ", " + column.feature().name().toLowerCase(Locale.ROOT));
	}

	/** The surface at a block column. */
	public Column column(int blockX, int blockZ) {
		return spot(blockX, blockZ).column;
	}

	Spot spot(int blockX, int blockZ) {
		int place = (blockZ & MEMORY - 1) * MEMORY + (blockX & MEMORY - 1);
		Spot known = memory[place];
		if (known == null || known.x != blockX || known.z != blockZ) {
			known = make(blockX, blockZ, true);
			memory[place] = known;
		}
		return known;
	}

	private Spot make(int blockX, int blockZ, boolean ponded) {
		double rawU = scale.tileX(blockX);
		double rawV = scale.tileY(blockZ);
		double u = bentX(rawU, rawV);
		double v = bentY(rawU, rawV);
		// Extra raggedness for shorelines and biome borders only, so rivers stay smooth.
		double su = u + 0.12 * coast.fbm(rawU * 2.2, rawV * 2.2, 4);
		double sv = v + 0.12 * coast.fbm(rawU * 2.2 + 400, rawV * 2.2, 4);
		// Biome borders matter less to the map's shape than coasts do, so they wander further.
		int tileX = clampTile(su + 0.5 * coast.fbm(rawU * 1.1 + 800, rawV * 1.1, 4), in.width);
		int tileY = clampTile(sv + 0.5 * coast.fbm(rawU * 1.1 + 1200, rawV * 1.1, 4), in.height);
		int tile = in.index(tileX, tileY);

		// Bilinear weights of the four tile centres around this column.
		double cu = su - 0.5;
		double cv = sv - 0.5;
		int x0 = (int) Math.floor(cu);
		int y0 = (int) Math.floor(cv);
		double fx = cu - x0;
		double fy = cv - y0;
		double ocean = 0;
		double lake = 0;
		double rough = 0;
		int lakeLevel = Integer.MIN_VALUE;
		double lakeBest = 0;
		int land = -1;
		double landBest = 0;
		int sea = -1;
		double seaBest = 0;
		for (int k = 0; k < 4; k++) {
			int x = x0 + (k & 1);
			int y = y0 + (k >> 1);
			double w = ((k & 1) == 0 ? 1 - fx : fx) * ((k >> 1) == 0 ? 1 - fy : fy);
			if (!in.inside(x, y)) {
				// The world ends in open sea.
				ocean += w;
				continue;
			}
			int i = in.index(x, y);
			rough += w * roughness[i];
			if (in.isOcean(i)) {
				ocean += w;
				if (w > seaBest) {
					seaBest = w;
					sea = i;
				}
				continue;
			}
			if (w > landBest) {
				landBest = w;
				land = i;
			}
			if (in.isLake(i)) {
				// Rounder than the plain weight, so that a lake of one tile is not a diamond.
				double sx = Noise.smooth((k & 1) == 0 ? 1 - fx : fx, 0, 1);
				double sy = Noise.smooth((k >> 1) == 0 ? 1 - fy : fy, 0, 1);
				lake += sx * sy;
				if (w > lakeBest) {
					lakeBest = w;
					lakeLevel = water.lakeLevel[i];
				}
			}
		}

		double base = smoothGround(u - 0.5, v - 0.5);
		double[] mix = relief == null ? null : relief.mixAt(su, sv);
		if (ocean > 0.5) {
			double depth = Noise.smooth(ocean, 0.5, 0.95);
			double floor = Math.min(base, SEA_LEVEL - 4) + 3 * bumps.fbm(blockX / 60.0, blockZ / 60.0, 3);
			if (mix != null) {
				// Banks, reefs and drop-offs.
				floor = Math.min(SEA_LEVEL - 4, floor + 11 * bumps.fbm(blockX / 150.0, blockZ / 150.0 + 70, 3) + 6 * Noise.smooth(ridges.ridge(blockX / 90.0, blockZ / 90.0, 2), 0.6, 0.85));
			}
			int ground = (int) Math.floor(Math.min(SEA_LEVEL - 1, Noise.lerp(depth, SEA_LEVEL - 1, floor)));
			Climate c = climate[sea >= 0 ? sea : tile];
			return new Spot(blockX, blockZ, new Column(ground, SEA_LEVEL, tileX, tileY, in.biomeAt(tile),
				mix == null ? BiomeMapper.ocean(c, SEA_LEVEL - ground) : BiomeMapper.sea(mix[Relief.HEAT], SEA_LEVEL - ground), Feature.OCEAN), mix, 0, 1, Double.POSITIVE_INFINITY, ocean > 0.62 ? ground - 1 : 34, ocean > 0.62);
		}

		// On land from here. Use a land tile's biome even where the coast bulges into an ocean tile.
		if (in.isOcean(tile) && land >= 0) {
			tile = land;
		}
		double mountain = Noise.smooth(rough, 0.35, 1);
		Calm calm = calm(blockX, blockZ);
		base = Noise.lerp(0.7 * calm.strength, base, calm.height);
		// Volcanoes keep a clean cone, so the rim is even and the lava stands near its top.
		double fire = craterDistance(u, v);
		double detail = (1 - 0.9 * calm.strength) * Noise.smooth(fire, blocksPerTile * 0.05, blocksPerTile * 0.4);
		double height = base + detail * (rough * 16 * bumps.fbm(blockX / 170.0, blockZ / 170.0, 4)
			+ 2 * bumps.at(blockX / 45.0, blockZ / 45.0)
			+ mountain * 46 * (ridges.ridge(blockX / 210.0, blockZ / 210.0, 4) - 0.45));
		PathNetwork.Hit road = roads.nearest(u, v);
		double wild = 0;
		if (mix != null) {
			// Near homes and along roads the ground stays as gentle as it was.
			wild = relief.wildness(blockX, blockZ) * Noise.smooth(road.distance, 4, 46);
			if (road.distance < 46 && calm.strength == 0) {
				height = Noise.lerp(Noise.smooth(road.distance, 4, 46), base + detail * rough * 9 * bumps.fbm(blockX / 170.0, blockZ / 170.0, 2), height);
			}
			if (wild > 0) {
				double still = Noise.smooth(fire, blocksPerTile * 0.06, blocksPerTile * 0.42);
				height = Noise.lerp(wild, height, still < 1 ? Noise.lerp(still, base, relief.raise(blockX, blockZ, base, mix)) : relief.raise(blockX, blockZ, base, mix));
			}
		}
		height = addPeaks(u, v, blockX, blockZ, height);
		if (mix != null && height > THIN_AIR) {
			// Summits near the limit get closer to each other instead of being cut off flat.
			height = THIN_AIR + (HIGHEST_GROUND - THIN_AIR) * (1 - Math.exp((THIN_AIR - height) / (HIGHEST_GROUND - THIN_AIR) / 1.25));
		}
		double inland = Noise.smooth(0.5 - ocean, 0, 0.3);
		if (mix != null) {
			// Some coasts are cliffs.
			double sheer = Noise.smooth(coast.fbm(blockX / 420.0, blockZ / 420.0 + 300, 2), -0.05, 0.12) * wild;
			inland = Noise.lerp(sheer, inland, Noise.smooth(0.5 - ocean, 0.035, 0.075));
		}
		height = SEA_LEVEL + 1 + Math.max(0, height - SEA_LEVEL - 1) * inland;

		Feature feature = Feature.LAND;
		int waterY = Column.DRY;
		if (lake > 0.5) {
			double depth = Noise.smooth(lake, 0.5, 0.9);
			height = lakeLevel - 1 - 9 * depth - 2 * depth * (1 + bumps.at(blockX / 30.0, blockZ / 30.0));
			waterY = lakeLevel;
			feature = Feature.LAKE;
		} else if (lake > 0.1) {
			height = Noise.lerp(Noise.smooth(lake, 0.1, 0.42), Math.max(height, lakeLevel + 1), lakeLevel + 1);
		}

		PathNetwork.Hit river = rivers.nearest(
			u + 0.05 * coast.at(rawU * 3 + 70, rawV * 3), v + 0.05 * coast.at(rawU * 3, rawV * 3 + 70), mix == null ? 2 : 5);
		if (feature != Feature.LAKE && river.found()) {
			// Near the coast a river comes down to the sea before it gets there.
			double tide = SEA_LEVEL + 200 * Noise.smooth(0.5 - ocean, 0.04, 0.4);
			if (lake > 0.1) {
				// The same at a lake.
				tide = Math.min(tide, lakeLevel + 200 * Noise.smooth(0.5 - lake, 0.04, 0.4));
			}
			int level = (int) Math.floor(Math.min(river.level, tide));
			if (mix != null) {
				level = fallTo(level);
			}
			double beyond = river.distance - river.halfWidth;
			if (beyond <= 0) {
				double across = 1 - river.distance / river.halfWidth;
				height = level - 1 - Math.min(4, river.halfWidth * 0.6) * Math.sqrt(across);
				if (mix != null && level > 90) {
					height -= 1;
				}
				waterY = level;
				feature = Feature.RIVER;
			} else {
				// Valley sides: at least level + 1 beside the water, easing into the hills around it.
				double valley = Noise.clamp(12 + Math.abs(height - level) * 1.8, 12, blocksPerTile * 0.35);
				double t = Noise.smooth(beyond, 2, valley);
				double bank = Math.floor(Math.min(river.bankLevel, tide));
				if (mix != null && bank > 0) {
					// The water one block further can stand a whole fall higher.
					bank = Math.max(fallTo((int) bank), beyond < 3 && tide > SEA_LEVEL + 12 ? fallTo((int) Math.min(river.bankLevel, tide + 5)) : 0);
				}
				height = Math.max(Noise.lerp(t, level + 1.01, height), bank + 1);
				if (mix != null && lake > 0.35) {
					height = Math.max(height, lakeLevel + 1.01);
				}
			}
		}

		if (feature == Feature.LAND && fire <= Underground.CRATER_RADIUS) {
			return new Spot(blockX, blockZ, new Column(craterLava[in.index((int) Math.floor(u), (int) Math.floor(v))], Column.DRY, tileX, tileY, in.biomeAt(tile), "minecraft:stony_peaks", Feature.CRATER), mix, 300, 1, fire, MIN_Y, false);
		}
		// Caves stay below whatever holds water, and away from what people built.
		int roof = mix == null || fire < Underground.CRATER_RADIUS + 9 ? MIN_Y : wild > 0 ? MAX_Y : relief.wildness(blockX, blockZ) > 0 ? (int) height - 14 : -19;
		if (ocean > 0.3) roof = Math.min(roof, 34);
		if (lake > 0.05) roof = Math.min(roof, lakeLevel - 20);
		if (feature != Feature.LAKE && river.found() && river.distance - river.halfWidth < 12) roof = Math.min(roof, waterY != Column.DRY ? waterY - 11 : (int) height - 16);
		boolean oasis = false;
		if (mix != null && ponded && wild == 1 && feature == Feature.LAND && river.distance - river.halfWidth > 9) {
			Ponds.Pond pond = ponds.at(blockX, blockZ);
			double shore = pond == null ? 9 : ponds.shore(pond, blockX, blockZ);
			oasis = shore < 3 && mix[Relief.DUNE] > 0.6;
			if (pond != null) roof = Math.min(roof, pond.level() - 12);
			if (shore < 0) {
				height = pond.level() - 1 - pond.depth() * Math.sqrt(-shore);
				waterY = pond.level();
				feature = Feature.POND;
			} else if (shore < 1) {
				height = Math.max(pond.level() + 1.01, Noise.lerp(shore, Math.min(height, pond.level() + 2), height));
			}
		}

		int ground = (int) Math.floor(Math.min(height, HIGHEST_GROUND));
		boolean onRoad = road.distance <= 2;
		if (onRoad && feature == Feature.RIVER) {
			feature = Feature.BRIDGE;
		} else if (onRoad && feature == Feature.LAND) {
			feature = Feature.ROAD;
		} else if (feature == Feature.LAND && ocean > 0.38 && ground <= SEA_LEVEL + 3) {
			feature = Feature.BEACH;
		}

		Biome dfBiome = in.biomeAt(tile);
		if (mix != null) {
			double snowLine = Relief.snowLine(mix[Relief.HEAT]);
			boolean high = mix[Relief.MOUNT] > 0.5 || ground > 122 && mix[Relief.MOUNT] > 0.15 || BiomeTraits.kind(dfBiome) == Kind.MOUNTAIN;
			double variety = relief.variety(blockX, blockZ);
			// Trees keep each other company in open land, above all along the rivers.
			boolean grove = wild > 0.5 && !high && relief.groves(blockX, blockZ) + (river.found() && river.distance - river.halfWidth < 10 ? 0.4 : 0) > 0.42;
			String biome = switch (feature) {
				case BEACH -> mix[Relief.HEAT] < 0.2 ? "minecraft:snowy_beach" : wild > 0.5 && (high || variety < -0.45) ? "minecraft:stony_shore" : "minecraft:beach";
				case RIVER, LAKE, BRIDGE -> mix[Relief.HEAT] < 0.2 || ground > snowLine - 25 ? "minecraft:frozen_river" : "minecraft:river";
				default -> fire < blocksPerTile * 0.3 ? "minecraft:stony_peaks" : isLonely(tile) ? "minecraft:mushroom_fields" : oasis ? "minecraft:sparse_jungle"
					: high ? BiomeMapper.slope(ground, snowLine, mix, variety, in.evilness[tile]) 
					: grove ? BiomeMapper.grove(dfBiome, in.evilness[tile], in.savagery[tile], variety, ground - base) : BiomeMapper.varied(dfBiome, in.evilness[tile], in.savagery[tile], variety, ground - base);
			};
			return new Spot(blockX, blockZ, new Column(ground, waterY, tileX, tileY, dfBiome, biome, feature), mix, snowLine, wild, fire, roof, false);
		}
		String biome = switch (feature) {
			case BEACH -> BiomeMapper.beach(climate[tile]);
			case RIVER, LAKE, BRIDGE -> BiomeMapper.river(climate[tile]);
			// Bare dark rock rather than snow or grass, so a volcano stands out.
			default -> craterDistance(u, v) < blocksPerTile * 0.3 ? "minecraft:stony_peaks" : ground > 112 && rough > 0.45 || BiomeTraits.kind(dfBiome) == Kind.MOUNTAIN
				? BiomeMapper.mountain(ground, climate[tile], in.evilness[tile], in.savagery[tile])
				: BiomeMapper.land(dfBiome, in.evilness[tile], in.savagery[tile]);
		};
		return new Spot(blockX, blockZ, new Column(ground, waterY, tileX, tileY, dfBiome, biome, feature), null, 0, 0, fire, MIN_Y, false);
	}

	/** Where a river stands. In the lowlands it sinks block by block, and in the hills it gathers in pools and falls from one to the next. */
	static int fallTo(int level) {
		int over = level - SEA_LEVEL;
		return over < 16 ? level : over < 40 ? SEA_LEVEL + 16 + (over - 16) / 3 * 3 : SEA_LEVEL + 40 + (over - 40) / 7 * 7;
	}

	/** A few of the smallest islands belong to mushrooms. */
	private boolean isLonely(int tile) {
		int x0 = tile % in.width;
		int y0 = tile / in.width;
		if (climate[tile] == Climate.COLD || (Noise.mix(tile * 31L + in.width) & 1) == 0) {
			return false;
		}
		for (int y = y0 - 2; y <= y0 + 2; y++) {
			for (int x = x0 - 2; x <= x0 + 2; x++) {
				if (in.inside(x, y) && !in.isOcean(in.index(x, y)) && Math.abs(x - x0) + Math.abs(y - y0) > 1) return false;
			}
		}
		for (Site site : in.builtSites) {
			if (Math.abs(site.coord().x() - x0) + Math.abs(site.coord().y() - y0) < 2) return false;
		}
		return true;
	}

	/** What {@link Ponds} may dig in, or NaN. */
	private double dryHeight(int blockX, int blockZ) {
		Spot spot = make(blockX, blockZ, false);
		return spot.column.feature() == Feature.LAND && spot.wild == 1 && spot.fire > blocksPerTile * 0.45 ? spot.column.groundY() : Double.NaN;
	}

	private double[] pondChance(int blockX, int blockZ) {
		double[] mix = relief.mixAt(scale.tileX(blockX), scale.tileY(blockZ));
		double chance = 0.95 * mix[Relief.BOG] + 0.4 * mix[Relief.MOUNT] + 0.16 * mix[Relief.WOODS] + 0.16 * mix[Relief.SWELL] + 0.5 * mix[Relief.ICE] + 0.2 * mix[Relief.HILLS] + 0.08 * mix[Relief.DUNE];
		return new double[] {chance * (0.4 + mix[Relief.WET]), 3 + 9 * mix[Relief.MOUNT] + 2 * mix[Relief.HILLS] + 3 * mix[Relief.DUNE], 13 + 5 * mix[Relief.BOG]};
	}

	/** How far the land here is from anybody's home or road, from 0 to 1. Always 0 in {@link #FIRST_LAND}. */
	public double wildness(int blockX, int blockZ) {
		return spot(blockX, blockZ).wild;
	}

	/** True on the ground of a place that somebody lives in or built, and right beside it. */
	public boolean isSettled(int blockX, int blockZ) {
		return relief != null && relief.wildness(blockX, blockZ) == 0;
	}

	/** True if this land follows {@link #FIRST_LAND}. */
	public boolean isFirstLand() {
		return relief == null;
	}

	/** Fills one column from {@link #MIN_Y} up. {@code out[0]} is the lowest block; it needs MAX_Y - MIN_Y entries. */
	public void fill(int blockX, int blockZ, Column column, Block[] out) {
		fill(blockX, blockZ, column, true, out);
	}

	private void fill(int blockX, int blockZ, Column column, boolean grown, Block[] out) {
		Arrays.fill(out, Block.AIR);
		int tile = in.index(column.tileX(), column.tileY());
		double patch = bumps.at(blockX / 9.0, blockZ / 9.0);
		lay(blockX, blockZ, column, tile, grown, patch, out);
		plants.grow(blockX, blockZ, column, patch, this::column, (x, z) -> in.settled(scale, x, z), out);
	}

	/** Everything but what marks good and evil land. */
	private void lay(int blockX, int blockZ, Column column, int tile, boolean grown, double patch, Block[] out) {
		Geology.Rocks rocks = underground.fill(blockX, blockZ, column, tile, relief == null ? craterDistance(blockX, blockZ) : spot(blockX, blockZ).fire, grown, out, this::column);
		if (relief == null) {
			SurfaceRules.paint(column, climate[tile], patch, out);
			return;
		}
		Spot spot = spot(blockX, blockZ);
		Cover.Lie lie = Cover.lieOf(this, column, blockX, blockZ);
		Cover.undercut(relief, spot, lie, out);
		caves.carve(spot, underground.caverns(blockX, blockZ, column.groundY()), out);
		SurfaceRules.paint(column, climate[tile], patch, out);
		IntFunction<Block> rock = y -> underground.rockAt(rocks, y);
		Cover.paint(relief, spot, lie, rock, out);
		boulders.put(this, relief, spot, out, rock);
		if (column.feature() == Feature.RIVER || column.feature() == Feature.BRIDGE) {
			fall(blockX, blockZ, column, out);
		}
	}

	/** Water that comes down here from a pool upstream. */
	private void fall(int blockX, int blockZ, Column column, Block[] out) {
		int from = column.waterY();
		for (int side = 0; side < 4; side++) {
			Column next = column(blockX + (side == 0 ? 1 : side == 1 ? -1 : 0), blockZ + (side == 2 ? 1 : side == 3 ? -1 : 0));
			if (next.feature() == Feature.RIVER || next.feature() == Feature.BRIDGE) from = Math.max(from, next.waterY());
		}
		for (int y = column.waterY() + 1; y <= from; y++) {
			if (out[y - MIN_Y] == Block.AIR) out[y - MIN_Y] = y == from ? Block.WATERFALL_TOP : Block.WATERFALL;
		}
	}

	/** A block that newer land has, and what older land has in its place. */
	public record Change(int x, int y, int z, Block before, Block now) {
	}

	/** Where land that was made before the mod had ores of its own should have them, for one chunk. */
	public List<Change> newOres(int chunkX, int chunkZ) {
		List<Change> ores = new ArrayList<>();
		Block[] blocks = new Block[MAX_Y - MIN_Y];
		for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
			for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
				Column column = column(x, z);
				fill(x, z, column, false, blocks);
				Geology.Rocks rocks = null;
				for (int y = MIN_Y; y <= column.groundY(); y++) {
					Block now = blocks[y - MIN_Y];
					if (now != Block.TIN_ORE && now != Block.DEEP_TIN_ORE && now != Block.ADAMANTINE) {
						continue;
					}
					if (rocks == null) {
						rocks = underground.rocks(x, z, in.index(column.tileX(), column.tileY()), column.groundY());
					}
					ores.add(new Change(x, y, z, underground.before(rocks, y, now), now));
				}
			}
		}
		return ores;
	}

	/** The same for zinc and the other metals that came later than tin. */
	public List<Change> lateOres(int chunkX, int chunkZ) {
		List<Change> ores = new ArrayList<>();
		Block[] blocks = new Block[MAX_Y - MIN_Y];
		for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
			for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
				Column column = column(x, z);
				fill(x, z, column, false, blocks);
				Geology.Rocks rocks = null;
				for (int y = MIN_Y; y <= column.groundY(); y++) {
					Block now = blocks[y - MIN_Y];
					if (!now.isLateOre()) {
						continue;
					}
					if (rocks == null) {
						rocks = underground.rocks(x, z, in.index(column.tileX(), column.tileY()), column.groundY());
					}
					ores.add(new Change(x, y, z, underground.beforeLateOre(rocks, x, y, z), now));
				}
			}
		}
		return ores;
	}

	/** The cavern trees and plants that are missing from land made before there were any, for one chunk. They replace only air. */
	public List<Change> newGrowth(int chunkX, int chunkZ) {
		List<Change> found = new ArrayList<>();
		Block[] before = new Block[MAX_Y - MIN_Y];
		Block[] now = new Block[MAX_Y - MIN_Y];
		for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
			for (int z = chunkZ * 16; z < chunkZ * 16 + 16; z++) {
				Column column = column(x, z);
				fill(x, z, column, false, before);
				fill(x, z, column, true, now);
				for (int y = MIN_Y; y <= column.groundY(); y++) {
					if (now[y - MIN_Y] != before[y - MIN_Y]) {
						found.add(new Change(x, y, z, before[y - MIN_Y], now[y - MIN_Y]));
					}
				}
			}
		}
		return found;
	}

	/** Blocks around a chunk that {@link Redrawn} covers too. */
	public static final int MARGIN = 8;

	/**
	 * One chunk of land that is no longer as exported.
	 *
	 * @param columns those of the chunk and the {@link #MARGIN} around it, row by row from the north-west
	 * @param plants  what marks good and evil land in the chunk, compared to the export
	 */
	public record Redrawn(int chunkX, int chunkZ, Column[] columns, List<Change> plants) {
		public static final int SPAN = 16 + 2 * MARGIN;

		/** Takes any block position in the chunk or its margin. */
		public Column column(int x, int z) {
			return columns[(z - chunkZ * 16 + MARGIN) * SPAN + x - chunkX * 16 + MARGIN];
		}
	}

	/** @param evilness of any world tile, as it is now */
	public Redrawn redraw(int chunkX, int chunkZ, IntBinaryOperator evilness) {
		int west = chunkX * 16, north = chunkZ * 16;
		Column[] columns = new Column[Redrawn.SPAN * Redrawn.SPAN];
		boolean shifted = false;
		for (int i = 0; i < columns.length; i++) {
			Column column = column(west - MARGIN + i % Redrawn.SPAN, north - MARGIN + i / Redrawn.SPAN);
			columns[i] = column;
			shifted |= evilness.applyAsInt(column.tileX(), column.tileY()) != in.evilness[in.index(column.tileX(), column.tileY())];
		}
		Redrawn redrawn = new Redrawn(chunkX, chunkZ, columns, new ArrayList<>());
		for (int i = 0; i < 256 && shifted; i++) {
			int x = west + i % 16, z = north + i / 16;
			comparePlants(x, z, redrawn.column(x, z), evilness, redrawn.plants);
		}
		return redrawn;
	}

	private void comparePlants(int x, int z, Column column, IntBinaryOperator evilness, List<Change> found) {
		Block[] before = new Block[MAX_Y - MIN_Y];
		Arrays.fill(before, Block.AIR);
		int tile = in.index(column.tileX(), column.tileY());
		double patch = bumps.at(x / 9.0, z / 9.0);
		lay(x, z, column, tile, true, patch, before);
		Block[] now = before.clone();
		StrangePlants.Reserved reserved = (atX, atZ) -> in.settled(scale, atX, atZ);
		plants.grow(x, z, column, patch, this::column, reserved, before);
		plants.grow(x, z, column, patch, this::column, reserved, evilness, now);
		for (int y = column.groundY(); y <= highestBlock(column); y++) {
			if (now[y - MIN_Y] != before[y - MIN_Y]) found.add(new Change(x, y, z, before[y - MIN_Y], now[y - MIN_Y]));
		}
	}

	public int exportedEvilness(int tileX, int tileY) {
		return in.evilness[in.index(tileX, tileY)];
	}

	/** The Minecraft biome of a column if its tile were this evil. Only open land shows it. */
	public String biomeIf(int blockX, int blockZ, Column column, int evilness) {
		int tile = in.index(column.tileX(), column.tileY());
		if (relief != null) {
			if (column.feature() != Feature.LAND && column.feature() != Feature.ROAD && column.feature() != Feature.POND) return column.biome();
			Spot spot = spot(blockX, blockZ);
			if (evilness == in.evilness[tile] || spot.fire < blocksPerTile * 0.3 || column.biome().equals("minecraft:mushroom_fields")) return column.biome();
			double variety = relief.variety(blockX, blockZ);
			boolean high = spot.mix[Relief.MOUNT] > 0.5 || column.groundY() > 122 && spot.mix[Relief.MOUNT] > 0.15 || BiomeTraits.kind(column.dfBiome()) == Kind.MOUNTAIN;
			if (high) return BiomeMapper.slope(column.groundY(), spot.snowLine, spot.mix, variety, evilness);
			return BiomeMapper.changed(column.dfBiome(), evilness, BiomeMapper.varied(column.dfBiome(), 50, in.savagery[tile], variety, 0), BiomeMapper.varied(column.dfBiome(), evilness, in.savagery[tile], variety, 0));
		}
		boolean plain = column.biome().equals(BiomeMapper.land(column.dfBiome(), in.evilness[tile], in.savagery[tile]));
		return plain && (column.feature() == Feature.LAND || column.feature() == Feature.ROAD) ? BiomeMapper.changed(column.dfBiome(), evilness, in.savagery[tile]) : column.biome();
	}

	/** Y of the highest block that {@link #fill} can place in this column. */
	public int highestBlock(Column column) {
		return Math.min(MAX_Y - 1, column.surfaceY() + StrangePlants.REACH);
	}

	/** The Minecraft biome at a height, which is a cave biome inside the cavern layers. */
	public String biomeAt(int blockX, int blockY, int blockZ, Column column) {
		String cave = blockY < column.groundY() - 12 ? underground.biomeAt(blockX, blockY, blockZ, column) : null;
		if (cave == null && caves != null && blockY < column.groundY() - 14) {
			cave = caves.biomeAt(blockX, blockY, blockZ, spot(blockX, blockZ));
		}
		return cave == null ? column.biome() : cave;
	}

	/** Decides about hollows that something else wants to dig in one column of this land. */
	public final class Digger {
		private final Caves.Place place;
		private final Underground.Cavern[] caverns;
		private final int ground;

		private Digger(int blockX, int blockZ) {
			Spot spot = spot(blockX, blockZ);
			ground = spot.column.groundY();
			place = caves.place(spot);
			caverns = underground.caverns(blockX, blockZ, ground);
		}

		/** Hollows out one block of a column that {@link DfTerrain#fill} made, if nothing would run out or fall. */
		public void dig(int y, Block[] out) {
			// What the land grew stays on its ground.
			if (y > ground || y > ground - 3 && ground + 1 < MAX_Y && out[ground + 1 - MIN_Y] != Block.AIR && out[ground + 1 - MIN_Y] != Block.SNOW_COVER) return;
			if (Caves.hollow(place, caverns, y, out) && y == ground && ground + 1 < MAX_Y && out[ground + 1 - MIN_Y] == Block.SNOW_COVER) out[ground + 1 - MIN_Y] = Block.AIR;
		}
	}

	/** Not for {@link #FIRST_LAND}, which has no such caves. */
	public Digger digger(int blockX, int blockZ) {
		return new Digger(blockX, blockZ);
	}

	/** The block to stand on in the first cavern layer, or empty where that layer is closed, too low to walk in or under water. */
	public OptionalInt cavernFloor(int blockX, int blockZ) {
		return cavernFloor(0, blockX, blockZ);
	}

	/** The same for any layer. 0 is the one nearest the surface. */
	public OptionalInt cavernFloor(int layer, int blockX, int blockZ) {
		Underground.Cavern cavern = underground.cavern(layer, blockX, blockZ, column(blockX, blockZ).groundY());
		return cavern.open() && cavern.floor() >= Underground.waterLevel(layer) ? OptionalInt.of(cavern.floor()) : OptionalInt.empty();
	}

	/** Which cavern layer a block is in, or -1 if it is in none: 0 is the one nearest the surface. */
	public int cavernLayerAt(int blockX, int blockY, int blockZ) {
		return blockY > SEA_LEVEL ? -1 : underground.layerAt(blockX, blockY, blockZ, column(blockX, blockZ).groundY());
	}

	/** How high a cavern layer is open above its floor in this column, water included. 0 where it is closed. */
	public int cavernHeight(int layer, int blockX, int blockZ) {
		Underground.Cavern cavern = underground.cavern(layer, blockX, blockZ, column(blockX, blockZ).groundY());
		return cavern.open() ? cavern.ceiling() - cavern.floor() - 1 : 0;
	}

	/** The bottom of the lake that fills a cavern layer in this column, or empty where it is dry or closed. */
	public OptionalInt cavernLake(int layer, int blockX, int blockZ) {
		Underground.Cavern cavern = underground.cavern(layer, blockX, blockZ, column(blockX, blockZ).groundY());
		return cavern.open() && cavern.floor() < Underground.waterLevel(layer) - 1 ? OptionalInt.of(cavern.floor()) : OptionalInt.empty();
	}

	/** The nearest passage from a cavern layer down to the next, as x and z, or null. Looks only around this block. */
	public int[] wayDown(int layer, int blockX, int blockZ) {
		return layer >= Underground.LAYERS - 1 ? null : underground.passageNear(layer + 1, blockX, blockZ, this::column);
	}

	/** The spire of deep metal that a column is part of, if any. */
	public Optional<Spire> spireAt(int blockX, int blockZ) {
		return underground.spire(Math.floorDiv(blockX, Spire.CELL), Math.floorDiv(blockZ, Spire.CELL)).filter(spire -> spire.contains(blockX, blockZ));
	}

	/** The nearest spire whose middle is at most this many blocks away. */
	public Optional<Spire> spireNear(int blockX, int blockZ, int reach) {
		Spire best = null;
		double nearest = (double) reach * reach;
		for (int cellZ = Math.floorDiv(blockZ - reach, Spire.CELL); cellZ <= Math.floorDiv(blockZ + reach, Spire.CELL); cellZ++) {
			for (int cellX = Math.floorDiv(blockX - reach, Spire.CELL); cellX <= Math.floorDiv(blockX + reach, Spire.CELL); cellX++) {
				Spire spire = underground.spire(cellX, cellZ).orElse(null);
				if (spire != null && spire.distanceSquared(blockX, blockZ) <= nearest) {
					nearest = spire.distanceSquared(blockX, blockZ);
					best = spire;
				}
			}
		}
		return Optional.ofNullable(best);
	}

	private static int clampTile(double position, int size) {
		return Math.clamp((int) Math.floor(position), 0, size - 1);
	}

	private double groundOf(int x, int y) {
		return water.ground[in.index(Math.clamp(x, 0, in.width - 1), Math.clamp(y, 0, in.height - 1))];
	}

	/** Catmull-Rom through the tile centres, kept inside the range of the nearest four so it never overshoots. */
	private double smoothGround(double cu, double cv) {
		int x = (int) Math.floor(cu);
		int y = (int) Math.floor(cv);
		double fx = cu - x;
		double fy = cv - y;
		double r0 = spline(fx, groundOf(x - 1, y - 1), groundOf(x, y - 1), groundOf(x + 1, y - 1), groundOf(x + 2, y - 1));
		double r1 = spline(fx, groundOf(x - 1, y), groundOf(x, y), groundOf(x + 1, y), groundOf(x + 2, y));
		double r2 = spline(fx, groundOf(x - 1, y + 1), groundOf(x, y + 1), groundOf(x + 1, y + 1), groundOf(x + 2, y + 1));
		double r3 = spline(fx, groundOf(x - 1, y + 2), groundOf(x, y + 2), groundOf(x + 1, y + 2), groundOf(x + 2, y + 2));
		double a = groundOf(x, y);
		double b = groundOf(x + 1, y);
		double c = groundOf(x, y + 1);
		double d = groundOf(x + 1, y + 1);
		return Noise.clamp(spline(fy, r0, r1, r2, r3),
			Math.min(Math.min(a, b), Math.min(c, d)), Math.max(Math.max(a, b), Math.max(c, d)));
	}

	private static double spline(double t, double a, double b, double c, double d) {
		return b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
	}

	private double addPeaks(double u, double v, int blockX, int blockZ, double height) {
		int tx = (int) Math.floor(u);
		int ty = (int) Math.floor(v);
		for (int y = ty - 1; y <= ty + 1; y++) {
			for (int x = tx - 1; x <= tx + 1; x++) {
				if (!in.inside(x, y) || in.peak[in.index(x, y)] == 0) {
					continue;
				}
				double d = Math.hypot(u - x - 0.5, v - y - 0.5) / 0.6;
				if (d < 1) {
					boolean volcano = in.peak[in.index(x, y)] == 2;
					double cone = volcano ? 60 * Math.pow(1 - d, 1.3) : 55 * (1 - d) * (1 - d);
					height += cone * (0.85 + 0.15 * bumps.at(blockX / 25.0, blockZ / 25.0));
				}
			}
		}
		return height;
	}

	/** Blocks to the middle of the volcano on this tile, or infinity if there is none. */
	private double craterDistance(double u, double v) {
		int x = (int) Math.floor(u);
		int y = (int) Math.floor(v);
		if (!in.inside(x, y) || in.peak[in.index(x, y)] != 2) {
			return Double.POSITIVE_INFINITY;
		}
		return Math.hypot(u - x - 0.5, v - y - 0.5) * blocksPerTile;
	}

	private double craterDistance(int blockX, int blockZ) {
		double u = scale.tileX(blockX);
		double v = scale.tileY(blockZ);
		return craterDistance(bentX(u, v), bentY(u, v));
	}

	/** Lava stands just below the lowest point of the rim, so it cannot spill. */
	private void fillCraters() {
		for (int i = 0; i < in.peak.length; i++) {
			if (in.peak[i] != 2) {
				continue;
			}
			int[] centre = centreOf(new Coord(i % in.width, i / in.width));
			int reach = Underground.CRATER_RADIUS * 2;
			int lowest = HIGHEST_GROUND;
			for (int z = centre[1] - reach; z <= centre[1] + reach; z++) {
				for (int x = centre[0] - reach; x <= centre[0] + reach; x++) {
					double d = craterDistance(x, z);
					if (d > Underground.CRATER_RADIUS && d < Underground.CRATER_RADIUS + 3) {
						lowest = Math.min(lowest, column(x, z).groundY());
					}
				}
			}
			craterLava[i] = lowest - 2;
		}
	}

	/** How much a built site calms the ground here, 0 to 1, and the height it settles towards. */
	private record Calm(double strength, double height) {
		static final Calm NONE = new Calm(0, 0);
	}

	private Calm calm(int blockX, int blockZ) {
		Calm best = Calm.NONE;
		for (Pad pad : pads) {
			WorldScale.Area a = pad.area;
			int outside = Math.max(Math.max(a.minX() - blockX, blockX - a.maxX()), Math.max(a.minZ() - blockZ, blockZ - a.maxZ()));
			double strength = 1 - Noise.smooth(outside, 0, 40);
			if (strength > best.strength) {
				best = new Calm(strength, pad.height);
			}
		}
		return best;
	}

	private record Pad(WorldScale.Area area, double height) {
	}
}
