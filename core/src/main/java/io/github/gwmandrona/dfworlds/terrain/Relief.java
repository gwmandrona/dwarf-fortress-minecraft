package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.ArrayList;
import java.util.List;

/**
 * The shape of the ground between the exported tiles. Every kind of land has its own: ranges with ridges, gullies and
 * cliffs, dunes, tablelands, downs, bogs. What a tile is like is known for its middle only, and everything in between is
 * a blend, so that one kind of land turns into the next. How mountains look follows from their rock.
 */
final class Relief {
	/** What a range is made of, which also decides its shape. */
	enum Massif {
		/** Pale walls above green benches. */
		LIMESTONE(0.85, 0.5),
		/** Broad steps, almost tablelands. */
		SANDSTONE(1, 0.15),
		/** Long, sharp and dark, with deep gullies. */
		SLATE(0.35, 0.8),
		/** Horns and needles. */
		GRANITE(0.15, 1),
		/** Black flows on top of each other. */
		LAVA(0.6, 0.35);

		final double terrace;
		final double sharp;

		Massif(double terrace, double sharp) {
			this.terrace = terrace;
			this.sharp = sharp;
		}
	}

	/** How much of each thing there is at one place, from 0 to 1. */
	static final int MOUNT = 0, DUNE = 1, MESA = 2, HILLS = 3, SWELL = 4, WOODS = 5, BOG = 6, ICE = 7, HEAT = 8, WET = 9, SAVAGE = 10, EVIL = 11, TERRACE = 12, SHARP = 13, KARST = 14, FIRE = 15;
	private static final int KINDS = 16;
	/** Layers of rock are this thick, and hard ones make cliffs. */
	static final int BED = 20;
	/** The part of each layer, from below, that is soft. */
	static final double SOFT = 0.7;
	/** Rock provinces are about this many tiles across. */
	private static final double PROVINCE = 5;
	/** Land keeps its old gentle shape this close to a place that people or beasts live in, and is all wild beyond the second. */
	private static final int NEAR = 10, FAR = 84;

	private final TerrainInput in;
	private final WorldScale scale;
	private final Noise shape;
	private final Noise bend;
	private final Noise detail;
	private final Noise provinces;
	/** For each tile, one value for each of the kinds above. */
	private final double[] mix;
	/** For each tile, the places near enough to matter, or null. */
	private final List<WorldScale.Area>[] places;
	private final double windX, windZ;

	@SuppressWarnings("unchecked")
	Relief(TerrainInput in, WorldScale scale, List<Site> sites, long seed) {
		this.in = in;
		this.scale = scale;
		shape = new Noise(seed);
		bend = new Noise(seed + 1);
		detail = new Noise(seed + 2);
		provinces = new Noise(seed + 3);
		double wind = shape.random(0, 0, 9) * Math.PI;
		windX = Math.cos(wind);
		windZ = Math.sin(wind);
		mix = new double[in.biome.length * KINDS];
		fillMix();
		places = new List[in.biome.length];
		for (Site site : sites) {
			WorldScale.Area area = scale.areaOf(site);
			int x = (area.minX() + area.maxX()) / 2, z = (area.minZ() + area.maxZ()) / 2;
			if (in.builtSites.contains(site)) {
				// The streets of a town, and the land for sale around it, can reach beyond its bounds.
				int reach = TerrainInput.WIDEST_TOWN;
				area = new WorldScale.Area(Math.min(area.minX(), x - reach), Math.min(area.minZ(), z - reach), Math.max(area.maxX(), x + reach), Math.max(area.maxZ(), z + reach));
			} else {
				// Dens and gates are small, however much land belongs to them.
				area = new WorldScale.Area(Math.max(area.minX(), x - 60), Math.max(area.minZ(), z - 60), Math.min(area.maxX(), x + 60), Math.min(area.maxZ(), z + 60));
			}
			for (int tileY = tile(scale.tileY(area.minZ() - FAR), in.height); tileY <= tile(scale.tileY(area.maxZ() + FAR), in.height); tileY++) {
				for (int tileX = tile(scale.tileX(area.minX() - FAR), in.width); tileX <= tile(scale.tileX(area.maxX() + FAR), in.width); tileX++) {
					int i = in.index(tileX, tileY);
					if (places[i] == null) places[i] = new ArrayList<>();
					places[i].add(area);
				}
			}
		}
	}

	static List<Site> sitesOf(DfWorld world) {
		return List.copyOf(world.sites());
	}

	private static int tile(double position, int size) {
		return Math.clamp((int) Math.floor(position), 0, size - 1);
	}

	/** Warmth and rain as they usually are where a biome grows, each from 0 to 1. The export only names the biome. */
	static double[] climateOf(Biome biome) {
		return switch (biome) {
			case GLACIER, OCEAN_ARCTIC -> new double[] {0.02, 0.5};
			case TUNDRA -> new double[] {0.14, 0.35};
			case FOREST_TAIGA -> new double[] {0.25, 0.6};
			case FOREST_TEMPERATE_CONIFER -> new double[] {0.4, 0.65};
			case FOREST_TEMPERATE_BROADLEAF -> new double[] {0.54, 0.7};
			case GRASSLAND_TEMPERATE -> new double[] {0.52, 0.45};
			case SAVANNA_TEMPERATE -> new double[] {0.56, 0.35};
			case SHRUBLAND_TEMPERATE -> new double[] {0.48, 0.5};
			case DESERT_ROCK -> new double[] {0.72, 0.1};
			case DESERT_BADLAND -> new double[] {0.76, 0.16};
			case DESERT_SAND -> new double[] {0.88, 0.05};
			case SWAMP_MANGROVE -> new double[] {0.85, 0.9};
			case FOREST_TROPICAL_MOIST_BROADLEAF -> new double[] {0.86, 0.95};
			case FOREST_TROPICAL_DRY_BROADLEAF -> new double[] {0.84, 0.7};
			case GRASSLAND_TROPICAL, SAVANNA_TROPICAL, SHRUBLAND_TROPICAL -> new double[] {0.82, 0.35};
			default -> switch (BiomeTraits.climate(biome)) {
				case COLD -> new double[] {0.12, 0.5};
				case TEMPERATE -> new double[] {0.5, 0.6};
				case TROPICAL -> new double[] {0.84, 0.75};
			};
		};
	}

	/** The rock province that a point belongs to. Borders are bent. */
	int province(int blockX, int blockZ) {
		double u = blockX / (scale.blocksPerTile() * PROVINCE) + 0.12 * bend.fbm(blockX / 210.0 + 9, blockZ / 210.0, 5);
		double v = blockZ / (scale.blocksPerTile() * PROVINCE) + 0.12 * bend.fbm(blockX / 210.0, blockZ / 210.0 + 9, 5);
		int cellX = (int) Math.floor(u);
		int cellZ = (int) Math.floor(v);
		int province = 0;
		double best = Double.MAX_VALUE;
		for (int z = cellZ - 1; z <= cellZ + 1; z++) {
			for (int x = cellX - 1; x <= cellX + 1; x++) {
				double dx = x + provinces.random(x, z, 1) - u;
				double dz = z + provinces.random(x, z, 2) - v;
				if (dx * dx + dz * dz < best) {
					best = dx * dx + dz * dz;
					province = (int) provinces.hash(x, z, 3);
				}
			}
		}
		return province;
	}

	Massif massif(int province, int tile) {
		if (in.volcanism[tile] >= 40 || in.peak[tile] == 2) {
			return Massif.LAVA;
		}
		double roll = Noise.unit(Noise.mix(province));
		return roll < 0.3 ? Massif.LIMESTONE : roll < 0.48 ? Massif.SANDSTONE : roll < 0.7 ? Massif.SLATE : roll < 0.92 ? Massif.GRANITE : Massif.LAVA;
	}

	private void fillMix() {
		int n = in.biome.length;
		double[] heat = new double[n];
		double[] wet = new double[n];
		for (int i = 0; i < n; i++) {
			double all = 0;
			// Mountains and water say nothing about the climate, so it comes from the land around them.
			for (int reach = 1; reach <= 12 && all == 0; reach *= 2) {
				for (int y = Math.max(0, i / in.width - reach); y <= Math.min(in.height - 1, i / in.width + reach); y++) {
					for (int x = Math.max(0, i % in.width - reach); x <= Math.min(in.width - 1, i % in.width + reach); x++) {
						int j = in.index(x, y);
						BiomeTraits.Kind kind = BiomeTraits.kind(in.biomeAt(j));
						if (kind == BiomeTraits.Kind.MOUNTAIN || kind == BiomeTraits.Kind.LAKE || kind == BiomeTraits.Kind.OCEAN && !in.isOcean(i)) continue;
						double weight = (j == i ? 3 : 1) / (1.0 + square(x - i % in.width) + square(y - i / in.width));
						double[] climate = climateOf(in.biomeAt(j));
						heat[i] += weight * climate[0];
						wet[i] += weight * climate[1];
						all += weight;
					}
				}
			}
			heat[i] = all == 0 ? 0.5 : heat[i] / all;
			wet[i] = all == 0 ? 0.5 : wet[i] / all;
		}
		for (int i = 0; i < n; i++) {
			Biome biome = in.biomeAt(i);
			int[] middle = {scale.blockX(i % in.width) + scale.blocksPerTile() / 2, scale.blockZ(i / in.width) + scale.blocksPerTile() / 2};
			Massif massif = massif(province(middle[0], middle[1]), i);
			double savage = Noise.smooth(in.savagery[i], 20, 80);
			set(i, HEAT, heat[i]);
			set(i, WET, wet[i]);
			set(i, SAVAGE, savage);
			set(i, EVIL, Noise.smooth(in.evilness[i], 55, 75));
			set(i, TERRACE, massif.terrace);
			set(i, SHARP, Noise.clamp(massif.sharp + 0.35 * (savage - 0.4), 0, 1));
			set(i, FIRE, Noise.smooth(in.volcanism[i], 15, 60));
			switch (biome) {
				case MOUNTAIN -> {
					set(i, MOUNT, 1);
					set(i, KARST, heat[i] > 0.72 && wet[i] > 0.55 && massif == Massif.LIMESTONE ? 1 : 0);
				}
				case GLACIER -> set(i, ICE, 1);
				case TUNDRA -> {
					set(i, ICE, 0.45);
					set(i, SWELL, 1.2);
					set(i, HILLS, 0.35);
				}
				case DESERT_SAND -> set(i, DUNE, 1);
				case DESERT_BADLAND -> set(i, MESA, 1);
				case DESERT_ROCK -> {
					set(i, MESA, 0.75);
					set(i, HILLS, 0.3);
				}
				case SHRUBLAND_TEMPERATE, SHRUBLAND_TROPICAL -> set(i, HILLS, 1);
				case SAVANNA_TROPICAL -> {
					set(i, SWELL, 1);
					set(i, MESA, 0.3);
				}
				case FOREST_TROPICAL_MOIST_BROADLEAF -> {
					set(i, WOODS, 1);
					set(i, KARST, savage > 0.7 || provinces.random(i, 0, 4) < 0.25 ? 0.8 : 0);
				}
				default -> {
					switch (BiomeTraits.kind(biome)) {
						case WETLAND -> set(i, BOG, 1);
						case FOREST -> set(i, WOODS, 1);
						case OCEAN, LAKE -> { }
						default -> set(i, SWELL, 1);
					}
				}
			}
		}
	}

	private static double square(double value) {
		return value * value;
	}

	private void set(int tile, int kind, double value) {
		mix[tile * KINDS + kind] = value;
	}

	/** What the land is like at a place given in tiles, where tile 3 covers 3 to 4. */
	double[] mixAt(double u, double v) {
		double cu = u - 0.5;
		double cv = v - 0.5;
		int x0 = (int) Math.floor(cu);
		int y0 = (int) Math.floor(cv);
		double fx = cu - x0;
		double fy = cv - y0;
		int a = KINDS * in.index(Math.clamp(x0, 0, in.width - 1), Math.clamp(y0, 0, in.height - 1));
		int b = KINDS * in.index(Math.clamp(x0 + 1, 0, in.width - 1), Math.clamp(y0, 0, in.height - 1));
		int c = KINDS * in.index(Math.clamp(x0, 0, in.width - 1), Math.clamp(y0 + 1, 0, in.height - 1));
		int d = KINDS * in.index(Math.clamp(x0 + 1, 0, in.width - 1), Math.clamp(y0 + 1, 0, in.height - 1));
		double wa = (1 - fx) * (1 - fy);
		double wb = fx * (1 - fy);
		double wc = (1 - fx) * fy;
		double wd = fx * fy;
		double[] out = new double[KINDS];
		for (int k = 0; k < KINDS; k++) {
			out[k] = wa * mix[a + k] + wb * mix[b + k] + wc * mix[c + k] + wd * mix[d + k];
		}
		out[MOUNT] = Noise.smooth(out[MOUNT], 0.12, 0.8);
		return out;
	}

	/** 0 at a place that somebody lives in or built, 1 well away from all of them. */
	double wildness(int blockX, int blockZ) {
		List<WorldScale.Area> near = places[in.index(tile(scale.tileX(blockX), in.width), tile(scale.tileY(blockZ), in.height))];
		if (near == null) {
			return 1;
		}
		int least = Integer.MAX_VALUE;
		for (WorldScale.Area a : near) {
			least = Math.min(least, Math.max(Math.max(a.minX() - blockX, blockX - a.maxX()), Math.max(a.minZ() - blockZ, blockZ - a.maxZ())));
		}
		return Noise.smooth(least, NEAR, FAR);
	}

	/** Height above which snow stays all year. Shaded sides keep it lower than sunny ones, which {@code detail} stands for. */
	static double snowLine(double heat) {
		return heat < 0.3 ? 60 + heat * 250 : 135 + (heat - 0.3) * 215;
	}

	/** How far the layers of rock are folded up here. Both cliffs and the rock itself follow it. */
	double fold(int blockX, int blockZ) {
		return 60 * bend.at(blockX / 760.0, blockZ / 760.0 + 80) + 26 * bend.fbm(blockX / 330.0 + 40, blockZ / 330.0, 2) + 3 * bend.at(blockX / 60.0, blockZ / 60.0 + 40);
	}

	/** From 0 for a layer that wears away like the ones around it to 1 for one that stands out as a wall. */
	double hardness(int blockX, int blockZ, int layer) {
		return Noise.smooth(provinces.at(blockX / 290.0 + 17.3 * layer, blockZ / 290.0 + 5.1 * layer), -0.2, 0.3);
	}

	/** What the shape of the land adds to its smoothed height. */
	double raise(int x, int z, double base, double[] mix) {
		double mount = mix[MOUNT];
		double plain = 1 - mount;
		double height = base;
		if (plain > 0.001) {
			height += plain * lowland(x, z, base, mix);
		}
		if (mount > 0.001) {
			height += mount * range(x, z, base, mix);
			height = cliffs(x, z, height, mount, mix);
		}
		if (mix[KARST] > 0.05) {
			height += towers(x, z, mix[KARST] * (0.55 + 0.45 * plain));
		}
		return height;
	}

	private double ridged(double x, double z, double sharp) {
		double n = 1 - Math.min(1, Math.abs(shape.at(x, z)) * 1.35);
		// Old ranges have round backs, young ones have edges.
		return Noise.lerp(sharp, n * n * (3 - 2 * n), n * n * (0.45 + 0.55 * n));
	}

	private double bulk(double x, double z, double sharp, double deep) {
		double wx = x + 52 * bend.at(x / 280, z / 280) + 13 * bend.at(x / 75, z / 75 + 5);
		double wz = z + 52 * bend.at(x / 280 + 60, z / 280) + 13 * bend.at(x / 75 + 5, z / 75);
		double chain = ridged(wx / 370, wz / 370, sharp);
		double spur = ridged(wx / 165 + 31, wz / 165, sharp);
		double knob = ridged(wx / 78, wz / 78 + 17, sharp);
		return -deep + (deep + 52 + 22 * sharp) * chain + (0.35 + 0.65 * chain) * (42 * (spur - 0.4) + 15 * (knob - 0.4));
	}

	/** Mountains: long chains with spurs, cut by gullies that run downhill and branch on their way. */
	private double range(int x, int z, double base, double[] mix) {
		double sharp = mix[SHARP];
		// The higher a range is, the deeper are the valleys in it.
		double deep = 30 + 0.56 * Noise.clamp(base - 100, 0, 160);
		double height = bulk(x, z, sharp, deep);
		double slopeX = (bulk(x + 6, z, sharp, deep) - height) / 6;
		double slopeZ = (bulk(x, z + 6, sharp, deep) - height) / 6;
		double steep = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ);
		height += (13 + 9 * sharp) * gullies(x, z, slopeX, slopeZ, steep, 1 / 64.0, 3);
		// Crags, where it is steep.
		height += Noise.smooth(steep, 0.35, 1.1) * (2.5 + 3.5 * sharp) * (detail.ridge(x / 24.0, z / 24.0, 2) - 0.4);
		if (mix[EVIL] > 0.3) {
			// Black fangs stand on evil ranges.
			height += mix[EVIL] * fangs(x, z);
		}
		return height + 2.2 * detail.at(x / 21.0, z / 21.0);
	}

	/**
	 * Furrows that run down the given slope, from -1 to 1. Each finer set follows the slopes of the coarser one, which makes
	 * them branch. The idea of stripes in blended cells is Clay John's.
	 */
	private double gullies(double x, double z, double slopeX, double slopeZ, double steep, double frequency, int octaves) {
		double strength = Noise.smooth(steep, 0.06, 0.55);
		if (strength <= 0) {
			return 0;
		}
		double sum = 0;
		double amplitude = 1;
		for (int octave = 0; octave < octaves; octave++) {
			double length = Math.sqrt(slopeX * slopeX + slopeZ * slopeZ) + 1e-6;
			// Along the slope's contour, so that the stripes run downhill.
			double alongX = -slopeZ / length * 1.15;
			double alongZ = slopeX / length * 1.15;
			double px = x * frequency;
			double pz = z * frequency;
			int cellX = (int) Math.floor(px);
			int cellZ = (int) Math.floor(pz);
			double weights = 0;
			double value = 0;
			double turn = 0;
			for (int cz = cellZ - 1; cz <= cellZ + 1; cz++) {
				for (int cx = cellX - 1; cx <= cellX + 1; cx++) {
					long hash = detail.hash(cx, cz, 20 + octave);
					double dx = px - cx - 0.25 - (hash & 1023) / 2046.0;
					double dz = pz - cz - 0.25 - (hash >> 10 & 1023) / 2046.0;
					double near = 1.5 - dx * dx - dz * dz;
					if (near <= 0) continue;
					near = near * near * near;
					double phase = (dx * alongX + dz * alongZ) * 2 * Math.PI;
					value += near * Math.cos(phase);
					turn -= near * Math.sin(phase);
					weights += near;
				}
			}
			value /= weights;
			turn /= weights;
			sum += amplitude * value;
			slopeX += amplitude * 1.3 * turn * alongX;
			slopeZ += amplitude * 1.3 * turn * alongZ;
			amplitude *= 0.48;
			frequency *= 2.1;
		}
		return strength * sum / 1.7;
	}

	/** Soft rock wears into slopes and hard rock stands up in walls. */
	private double cliffs(int x, int z, double height, double mount, double[] mix) {
		double strength = mix[TERRACE] * Noise.smooth(mount, 0.25, 0.8) * Noise.smooth(detail.fbm(x / 190.0, z / 190.0 + 70, 2), -0.42, 0.12);
		if (strength <= 0) {
			return height;
		}
		double bed = (height + fold(x, z)) / BED;
		double layer = Math.floor(bed);
		double part = bed - layer;
		strength *= hardness(x, z, (int) layer);
		double worn = part < SOFT ? part * 0.24 / SOFT : 0.24 + (part - SOFT) * 0.76 / (1 - SOFT);
		return height + strength * (worn - part) * BED;
	}

	private double lowland(int x, int z, double base, double[] mix) {
		double add = 0;
		if (mix[SWELL] > 0) {
			add += mix[SWELL] * (6.5 * shape.fbm(x / 150.0, z / 150.0, 3) + 1.2 * detail.at(x / 34.0, z / 34.0));
		}
		if (mix[WOODS] > 0) {
			// Rolling ground with hollows that water once ran through.
			double hollow = 1 - Noise.smooth(Math.abs(bend.at(x / 125.0, z / 125.0 + 33)), 0.02, 0.17);
			add += mix[WOODS] * (13 * shape.fbm(x / 135.0, z / 135.0 + 11, 3) + 1.5 * detail.at(x / 27.0, z / 27.0) - 7 * hollow * Noise.smooth(base, 68, 82));
		}
		if (mix[HILLS] > 0) {
			double top = ridged(x / 210.0 + 0.2 * bend.at(x / 90.0, z / 90.0), z / 210.0, 0.3);
			add += mix[HILLS] * (34 * (top - 0.4) + 9 * shape.fbm(x / 62.0, z / 62.0, 3) + 5 * Noise.smooth(top, 0.6, 0.9) * detail.ridge(x / 17.0, z / 17.0, 2));
		}
		if (mix[BOG] > 0) {
			add += mix[BOG] * 1.1 * detail.at(x / 19.0, z / 19.0);
		}
		if (mix[DUNE] > 0) {
			add += mix[DUNE] * dunes(x, z);
		}
		if (mix[MESA] > 0) {
			add += tables(x, z, base, mix[MESA]);
		}
		if (mix[ICE] > 0) {
			double crack = 1 - Noise.smooth(Math.abs(bend.at(x / 74.0, z / 74.0 + 21)), 0.012, 0.045);
			add += mix[ICE] * (15 * (detail.ridge(x / 88.0, z / 88.0, 3) - 0.4) + seracs(x, z) * Noise.smooth(mix[ICE], 0.5, 0.9) - 15 * crack * Noise.smooth(mix[ICE], 0.5, 0.9) * Noise.smooth(shape.at(x / 120.0, z / 120.0), -0.1, 0.3));
		}
		return add;
	}

	/** How much of a desert here is a sea of dunes, from 0 to 1. The rest is stony, with what the wind left of old rock. */
	double erg(int x, int z) {
		return Noise.smooth(shape.fbm(x / 270.0, z / 270.0, 2), -0.3, 0.1);
	}

	/** Long crests across the wind, gentle on one side and steep on the other, and worn ridges of rock along it between them. */
	private double dunes(int x, int z) {
		double erg = erg(x, z);
		double down = x * windX + z * windZ, across = x * windZ - z * windX;
		double along = down / 66 + 1.25 * bend.at(x / 130.0, z / 130.0) + 0.3 * bend.at(x / 44.0, z / 44.0);
		double part = along - Math.floor(along);
		double crest = part < 0.72 ? Noise.smooth(part, -0.2, 0.78) : 1 - (part - 0.72) / 0.28;
		crest = Math.max(0, crest);
		double tall = 0.8 + 0.9 * detail.at(across / 95 + Math.floor(along) * 7.3, along * 0.2);
		double dune = 23 * crest * Noise.clamp(tall, 0.15, 1.5) - 3;
		double worn = erg > 0.6 ? 0 : 1 - erg / 0.6;
		if (worn > 0) {
			double fin = detail.fbm(down / 120 + 30, across / 30 + 0.5 * bend.at(x / 50.0, z / 50.0), 2);
			worn *= 6 * Noise.smooth(fin, 0.12, 0.2) + 5 * Noise.smooth(fin, 0.26, 0.32) + 5 * Noise.smooth(fin, 0.38, 0.43);
		}
		return erg * dune + worn + 4 * shape.at(x / 190.0, z / 190.0 + 50);
	}

	/** Tablelands with sheer edges, lone buttes before them, and canyons through them. */
	private double tables(int x, int z, double base, double much) {
		double wx = x + 9 * bend.at(x / 30.0, z / 30.0) + 2.5 * detail.at(x / 8.0, z / 8.0);
		double wz = z + 9 * bend.at(x / 30.0 + 8, z / 30.0) + 2.5 * detail.at(x / 8.0 + 8, z / 8.0);
		double land = shape.fbm(wx / 185, wz / 185 + 90, 2) + 0.2 * shape.at(wx / 44, wz / 44) + 0.45 * (much - 1);
		double up = 15 * Noise.smooth(land, 0, 0.06) + 13 * Noise.smooth(land, 0.15, 0.2) + 13 * Noise.smooth(land, 0.29, 0.33);
		double canyon = 1 - Noise.smooth(Math.abs(bend.at(wx / 230, wz / 230 + 12)), 0.02, 0.055);
		return Math.min(1, much * 1.4) * (up - canyon * much * Noise.clamp(base + up - 67, 0, 30)) + much * 2.5 * detail.fbm(x / 40.0, z / 40.0, 2);
	}

	/** Steep green towers of limestone, as they stand in wet and warm lands. */
	private double towers(int x, int z, double much) {
		int size = 46;
		double wx = x + 4 * detail.at(x / 13.0, z / 13.0);
		double wz = z + 4 * detail.at(x / 13.0 + 9, z / 13.0);
		int cellX = (int) Math.floor(wx / size);
		int cellZ = (int) Math.floor(wz / size);
		double best = 0;
		for (int cz = cellZ - 1; cz <= cellZ + 1; cz++) {
			for (int cx = cellX - 1; cx <= cellX + 1; cx++) {
				if (provinces.random(cx, cz, 30) > 0.62) continue;
				double dx = wx - (cx + 0.2 + 0.6 * provinces.random(cx, cz, 31)) * size;
				double dz = wz - (cz + 0.2 + 0.6 * provinces.random(cx, cz, 32)) * size;
				double wide = 9 + 9 * provinces.random(cx, cz, 33);
				double near = Math.sqrt(dx * dx + dz * dz) / wide;
				if (near >= 1.3) continue;
				double tall = 20 + 34 * provinces.random(cx, cz, 34);
				best = Math.max(best, tall * (1 - Noise.smooth(near, 0.62, 1.3)) - 4 * near * near);
			}
		}
		return much * best;
	}

	/** Fields of leaning blocks of ice, where a glacier breaks up. */
	private double seracs(int x, int z) {
		double field = Noise.smooth(shape.fbm(x / 130.0 + 40, z / 130.0, 2), 0.08, 0.3);
		return field <= 0 ? 0 : field * 0.55 * fangs(x * 3 / 2, z * 3 / 2);
	}

	private double fangs(int x, int z) {
		int size = 34;
		int cellX = Math.floorDiv(x, size);
		int cellZ = Math.floorDiv(z, size);
		double best = 0;
		for (int cz = cellZ - 1; cz <= cellZ + 1; cz++) {
			for (int cx = cellX - 1; cx <= cellX + 1; cx++) {
				if (provinces.random(cx, cz, 40) > 0.45) continue;
				double dx = x - (cx + 0.15 + 0.7 * provinces.random(cx, cz, 41)) * size;
				double dz = z - (cz + 0.15 + 0.7 * provinces.random(cx, cz, 42)) * size;
				double near = Math.sqrt(dx * dx + dz * dz) / (5 + 5 * provinces.random(cx, cz, 43));
				if (near < 1) best = Math.max(best, (16 + 24 * provinces.random(cx, cz, 44)) * (1 - near) * (1.4 - 0.4 * near));
			}
		}
		return best;
	}

	/** Solid noise, for hollows below overhangs. */
	double hollow(int x, int y, int z) {
		return detail.at3(x / 11.0, y / 7.0, z / 11.0) + 0.35 * detail.at3(x / 4.5, y / 3.5, z / 4.5 + 30);
	}

	/** Solid noise for patches in walls, from -1 to 1. */
	double blotch(int x, int y, int z) {
		return 0.8 * provinces.at3(x / 7.0, y / 4.0, z / 7.0) + 0.3 * provinces.at3(x / 2.3, y / 1.7, z / 2.3 + 50);
	}

	/** Slow noise that decides which of several kinds of growth a place has, about from -1 to 1. */
	double variety(int x, int z) {
		return 1.5 * bend.fbm(x / 170.0, z / 170.0 + 120, 3);
	}

	/** High where a few trees stand together in open land. */
	double groves(int x, int z) {
		return 1.5 * detail.fbm(x / 62.0 + 20, z / 62.0 + 90, 2);
	}

	/** The same but finer, for patches of ground. */
	double patches(int x, int z) {
		return 1.4 * detail.fbm(x / 23.0 + 50, z / 23.0, 3);
	}

	double speckle(int x, int z) {
		return detail.random(x, z, 60);
	}
}
