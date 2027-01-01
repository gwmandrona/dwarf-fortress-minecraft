package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Rock, three cavern layers, the magma sea and the ways down between them. */
final class Underground {
	static final int CRATER_RADIUS = 12;
	static final int LAYERS = 3;
	private static final int[] CENTRE = {8, -66, -140};
	private static final String[] CAVE_BIOME = {
		"minecraft:lush_caves", "minecraft:dripstone_caves", "minecraft:dripstone_caves"};
	private static final int MAGMA_SEA_TOP = -206;
	static final int MAGMA_SEA_FLOOR = -244;
	/** One winding passage at most per square of this size, for each pair of levels. */
	private static final int PASSAGE_CELL = 320;
	private static final double PASSAGE_BEND = 9;
	private static final double PASSAGE_WIDTH = 2.6;
	private static final int PASSAGE_PITCH = 16;
	private static final int MUSHROOM_CELL = 11;

	private final TerrainInput in;
	private final WorldScale scale;
	private final Geology geology;
	private final Noise chambers;
	private final Noise tunnels;
	private final Noise shape;
	private final Noise magma;
	private final Noise places;
	private final CavernGrowth growth;
	private final ConcurrentHashMap<Long, Optional<Passage>> passages = new ConcurrentHashMap<>();

	/** @param relief null for the rock of the first land */
	Underground(TerrainInput in, WorldScale scale, long seed, Relief relief) {
		this.in = in;
		this.scale = scale;
		geology = new Geology(in, scale, seed, relief);
		chambers = new Noise(seed + 201);
		tunnels = new Noise(seed + 202);
		shape = new Noise(seed + 203);
		magma = new Noise(seed + 204);
		places = new Noise(seed + 205);
		growth = new CavernGrowth(seed + 206);
	}

	/** Open space of one cavern layer in one column: solid at floor and below, solid at ceiling and above. */
	record Cavern(int floor, int ceiling) {
		boolean open() {
			return ceiling - floor > 3;
		}
	}

	/** Looks up the surface at any block column. */
	interface ColumnSource {
		Column column(int blockX, int blockZ);
	}

	private record Passage(int x, int z, int top, int bottom) {
	}

	static int waterLevel(int layer) {
		return CENTRE[layer] - 10;
	}

	Cavern cavern(int layer, int x, int z, int groundY) {
		int offset = layer * 1000;
		double presence = presence(layer, x, z);
		if (presence <= 0) {
			return new Cavern(CENTRE[layer], CENTRE[layer]);
		}
		double chamber = 20 * Noise.smooth(chambers.fbm(x / 110.0 + offset, z / 110.0, 3), -0.12, 0.45);
		double tunnel = 4.5 * Noise.smooth(0.09 - Math.abs(tunnels.fbm(x / 140.0 + offset, z / 140.0, 2)), 0, 0.05);
		double half = Math.max(chamber, tunnel) * presence;
		// Pillars that pinch the cavern shut.
		half *= 1 - Noise.smooth(shape.at(x / 13.0 + offset, z / 13.0), 0.55, 0.8);
		double middle = CENTRE[layer] + 7 * shape.at(x / 80.0 + offset, z / 80.0);
		double teeth = Math.max(0, shape.at(x / 4.0, z / 4.0 + offset)) * half * 0.35;
		int floor = (int) Math.floor(middle - half * 0.8 + teeth * 0.4);
		int ceiling = (int) Math.ceil(middle + half * 1.2 - teeth);
		return new Cavern(floor, Math.min(ceiling, groundY - 10));
	}

	/** All layers of one column. */
	Cavern[] caverns(int x, int z, int groundY) {
		Cavern[] caverns = new Cavern[LAYERS];
		for (int layer = 0; layer < LAYERS; layer++) caverns[layer] = cavern(layer, x, z, groundY);
		return caverns;
	}

	/** 1 inside the exported extent of the layer, fading to 0 across its edge. */
	private double presence(int layer, int x, int z) {
		boolean[] tiles = in.cavern[layer];
		if (tiles == null) {
			return 1;
		}
		double u = scale.tileX(x) - 0.5;
		double v = scale.tileY(z) - 0.5;
		int x0 = (int) Math.floor(u);
		int z0 = (int) Math.floor(v);
		double sum = 0;
		for (int k = 0; k < 4; k++) {
			int tx = x0 + (k & 1);
			int tz = z0 + (k >> 1);
			double w = ((k & 1) == 0 ? 1 - (u - x0) : u - x0) * ((k >> 1) == 0 ? 1 - (v - z0) : v - z0);
			if (in.inside(tx, tz) && tiles[in.index(tx, tz)]) {
				sum += w;
			}
		}
		return Noise.smooth(sum, 0.35, 0.65);
	}

	/** The layer whose open space is at this height, or -1 in rock and elsewhere. */
	int layerAt(int x, int y, int z, int groundY) {
		for (int layer = 0; layer < LAYERS; layer++) {
			if (Math.abs(y - CENTRE[layer]) <= 32) {
				Cavern cavern = cavern(layer, x, z, groundY);
				return cavern.open() && y > cavern.floor && y < cavern.ceiling ? layer : -1;
			}
		}
		return -1;
	}

	String biomeAt(int x, int y, int z, Column column) {
		for (int layer = 0; layer < LAYERS; layer++) {
			if (Math.abs(y - CENTRE[layer]) <= 32) {
				Cavern cavern = cavern(layer, x, z, column.groundY());
				return cavern.open() && y >= cavern.floor - 4 && y <= cavern.ceiling + 4 ? CAVE_BIOME[layer] : null;
			}
		}
		return null;
	}

	/** @param grown false for the caverns as they were before {@link CavernGrowth} */
	Geology.Rocks fill(int x, int z, Column column, int tile, double craterDistance, boolean grown, Block[] out, ColumnSource surface) {
		int ground = column.groundY();
		Geology.Rocks rocks = geology.rocks(x, z, tile, ground);
		for (int y = DfTerrain.MIN_Y; y <= ground; y++) {
			Block block;
			if (y < DfTerrain.MIN_Y + 1 + (places.hash(x, y, z) & 3)) {
				block = Block.BEDROCK;
			} else if (y < MAGMA_SEA_FLOOR) {
				block = Block.MAGMA;
			} else {
				block = geology.veinOr(rocks, x, y, z, geology.rockAt(rocks, y));
			}
			out[y - DfTerrain.MIN_Y] = block;
		}
		magmaSea(x, z, out);

		Cavern[] caverns = new Cavern[LAYERS];
		for (int layer = 0; layer < LAYERS; layer++) {
			caverns[layer] = cavern(layer, x, z, ground);
			carve(layer, caverns[layer], out);
			giantMushroom(layer, x, z, ground, caverns[layer], grown, out);
			if (grown && caverns[layer].open() && caverns[layer].floor() >= waterLevel(layer)) {
				growth.plant(layer, x, z, caverns[layer], out);
			}
		}
		adamantine(x, z, caverns[2], out);
		for (int link = 0; link < LAYERS; link++) {
			passages(link, x, z, ground, caverns, out, surface);
		}
		if (column.feature() == Column.Feature.CRATER) {
			volcano(x, z, ground, craterDistance, out);
		}
		return rocks;
	}

	/** What stands in older land where {@link #fill} now puts one of the mod's own ores. Null for every other block. */
	Block before(Geology.Rocks rocks, int y, Block now) {
		return now == Block.ADAMANTINE ? Block.OLD_ADAMANTINE : geology.before(rocks, y, now);
	}

	/** What stands in land from before the mod had zinc and the other newer ores. */
	Block beforeLateOre(Geology.Rocks rocks, int x, int y, int z) {
		return geology.veinOr(rocks, x, y, z, geology.rockAt(rocks, y), true);
	}

	/** The plain rock at any height of a column, also above its ground. */
	Block rockAt(Geology.Rocks rocks, int y) {
		return geology.rockAt(rocks, y);
	}

	Geology.Rocks rocks(int x, int z, int tile, int ground) {
		return geology.rocks(x, z, tile, ground);
	}

	private void magmaSea(int x, int z, Block[] out) {
		double open = magma.fbm(x / 120.0, z / 120.0, 3);
		int roof = MAGMA_SEA_TOP + (int) (12 * Noise.smooth(open, -0.3, 0.1));
		int floor = MAGMA_SEA_TOP - (int) ((MAGMA_SEA_TOP - MAGMA_SEA_FLOOR) * Noise.smooth(open, -0.3, 0.05));
		for (int y = floor + 1; y < roof; y++) {
			set(out, y, y <= MAGMA_SEA_TOP ? Block.LAVA : Block.AIR);
		}
	}

	private static void carve(int layer, Cavern cavern, Block[] out) {
		if (!cavern.open()) {
			return;
		}
		int water = waterLevel(layer);
		for (int y = cavern.floor + 1; y < cavern.ceiling; y++) {
			set(out, y, y <= water ? Block.WATER : Block.AIR);
		}
		if (cavern.floor >= water) {
			set(out, cavern.floor, layer == 0 ? Block.MOSS : layer == 1 ? Block.MYCELIUM : Block.CRIMSON_NYLIUM);
			set(out, cavern.floor - 1, layer == 2 ? Block.TUFF : Block.DIRT);
		} else {
			set(out, cavern.floor, layer == 2 ? Block.GRAVEL : Block.CLAY);
		}
	}

	/** Tower-caps and their kin, the cavern trees of Dwarf Fortress. Each stands in its own square of ground. */
	private void giantMushroom(int layer, int x, int z, int ground, Cavern here, boolean grown, Block[] out) {
		if (!here.open()) {
			return;
		}
		int cx = Math.floorDiv(x, MUSHROOM_CELL);
		int cz = Math.floorDiv(z, MUSHROOM_CELL);
		int salt = 400 + layer * 10;
		double roll = places.random(cx, cz, salt);
		double common = layer == 0 ? 0.12 : 0.4;
		if (roll > common && !grown) {
			return;
		}
		int stemX = cx * MUSHROOM_CELL + 3 + (int) (places.random(cx, cz, salt + 1) * (MUSHROOM_CELL - 6));
		int stemZ = cz * MUSHROOM_CELL + 3 + (int) (places.random(cx, cz, salt + 2) * (MUSHROOM_CELL - 6));
		int height = 5 + (int) (places.random(cx, cz, salt + 3) * 6);
		int distance = Math.max(Math.abs(x - stemX), Math.abs(z - stemZ));
		if (distance > 3) {
			return;
		}
		Cavern base = cavern(layer, stemX, stemZ, ground);
		if (!base.open() || base.floor < waterLevel(layer)) {
			return;
		}
		if (roll > common) {
			growth.tree(layer, (roll - common) / (1 - common), x - stemX, z - stemZ, stemX, stemZ, here, base, out);
			return;
		}
		if (base.ceiling - base.floor < height + 3) {
			return;
		}
		Block stem = layer == 2 ? Block.CRIMSON_STEM : Block.MUSHROOM_STEM;
		Block cap = layer == 0 ? Block.RED_CAP : layer == 1 ? Block.BROWN_CAP : Block.WART_CAP;
		int top = base.floor + height;
		if (distance == 0) {
			for (int y = base.floor + 1; y < top; y++) {
				set(out, y, stem);
			}
		}
		boolean corner = Math.abs(x - stemX) == 3 && Math.abs(z - stemZ) == 3;
		if (distance <= 2) {
			fillAir(out, top, here, cap);
		} else if (!corner) {
			fillAir(out, top - 1, here, layer == 2 && (places.hash(x, layer, z) & 7) == 0 ? Block.GLOWING_CAP : cap);
		}
	}

	private static void fillAir(Block[] out, int y, Cavern cavern, Block block) {
		if (y > cavern.floor && y < cavern.ceiling && out[y - DfTerrain.MIN_Y] == Block.AIR) {
			set(out, y, block);
		}
	}

	/** The spire of one square, if it has any. */
	Optional<Spire> spire(int cellX, int cellZ) {
		if (places.random(cellX, cellZ, 11) > 0.5) {
			return Optional.empty();
		}
		int room = Spire.CELL - 16;
		return Optional.of(new Spire(cellX, cellZ, 8 + places.random(cellX, cellZ, 12) * room, 8 + places.random(cellX, cellZ, 13) * room));
	}

	/** Obsidian spires with a little adamantine in them, rising from the magma sea towards the third cavern. */
	private void adamantine(int x, int z, Cavern lowest, Block[] out) {
		Spire spire = spire(Math.floorDiv(x, Spire.CELL), Math.floorDiv(z, Spire.CELL)).orElse(null);
		if (spire == null || !spire.contains(x, z)) {
			return;
		}
		boolean core = spire.distanceSquared(x, z) <= 3;
		int top = Math.min(lowest.floor - 4, Spire.TOP);
		for (int y = MAGMA_SEA_FLOOR; y <= top; y++) {
			set(out, y, core && (places.hash(x, y, z) & 15) == 0 ? Block.ADAMANTINE : Block.OBSIDIAN);
		}
	}

	/** Link 0 joins the surface to the first cavern, link 1 the first to the second, and link 2 the second to the third. */
	private void passages(int link, int x, int z, int ground, Cavern[] caverns, Block[] out,
			ColumnSource surface) {
		Optional<Passage> found = passage(link, Math.floorDiv(x, PASSAGE_CELL), Math.floorDiv(z, PASSAGE_CELL), surface);
		if (found.isEmpty()) {
			return;
		}
		Passage passage = found.get();
		double dx = x - passage.x;
		double dz = z - passage.z;
		double radius = Math.hypot(dx, dz);
		double across = Math.abs(radius - PASSAGE_BEND);
		if (across > PASSAGE_WIDTH) {
			return;
		}
		double turn = Math.atan2(dz, dx) / (2 * Math.PI);
		double headroom = 2.6 * Math.sqrt(1 - across * across / (PASSAGE_WIDTH * PASSAGE_WIDTH)) + 0.6;
		int low = Math.max(passage.bottom, caverns[link].open() ? caverns[link].floor + 1 : passage.bottom);
		int high = Math.min(passage.top, ground);
		for (int y = low; y <= high; y++) {
			double phase = ((double) y / PASSAGE_PITCH - turn) % 1;
			double off = (phase < 0 ? phase + 1 : phase) * PASSAGE_PITCH;
			// A flat path about four blocks high that climbs one turn every PASSAGE_PITCH blocks.
			if (off < headroom + 1.6) {
				set(out, y, Block.AIR);
			}
		}
	}

	private Optional<Passage> passage(int link, int cx, int cz, ColumnSource surface) {
		long key = ((long) cx << 34) ^ ((long) (cz & 0xffffffffL) << 2) ^ link;
		Optional<Passage> found = passages.get(key);
		if (found == null) {
			// Not computeIfAbsent: placing a passage asks for other columns, and the answer is the same whoever finds it.
			found = Optional.ofNullable(place(link, cx, cz, surface));
			passages.put(key, found);
		}
		return found;
	}

	/** The nearest passage of a link in the squares around a block, as x and z, or null. */
	int[] passageNear(int link, int x, int z, ColumnSource surface) {
		int[] best = null;
		for (int cz = Math.floorDiv(z, PASSAGE_CELL) - 1; cz <= Math.floorDiv(z, PASSAGE_CELL) + 1; cz++) {
			for (int cx = Math.floorDiv(x, PASSAGE_CELL) - 1; cx <= Math.floorDiv(x, PASSAGE_CELL) + 1; cx++) {
				Passage passage = passage(link, cx, cz, surface).orElse(null);
				if (passage != null && (best == null || Math.hypot(passage.x - x, passage.z - z) < Math.hypot(best[0] - x, best[1] - z))) {
					best = new int[] {passage.x, passage.z};
				}
			}
		}
		return best;
	}

	private Passage place(int link, int cx, int cz, ColumnSource surface) {
		int margin = (int) (PASSAGE_BEND + PASSAGE_WIDTH) + 2;
		for (int attempt = 0; attempt < 12; attempt++) {
			int salt = 20 + link * 100 + attempt * 2;
			int x = cx * PASSAGE_CELL + margin + (int) (places.random(cx, cz, salt) * (PASSAGE_CELL - 2 * margin));
			int z = cz * PASSAGE_CELL + margin + (int) (places.random(cx, cz, salt + 1) * (PASSAGE_CELL - 2 * margin));
			Passage passage = tryAt(link, x, z, surface);
			if (passage != null) {
				return passage;
			}
		}
		return null;
	}

	private Passage tryAt(int link, int x, int z, ColumnSource surface) {
		int top = Integer.MIN_VALUE;
		int lowestTop = Integer.MAX_VALUE;
		int openBelow = 0;
		for (int k = 0; k < 8; k++) {
			double angle = k * Math.PI / 4;
			int px = x + (int) Math.round(PASSAGE_BEND * Math.cos(angle));
			int pz = z + (int) Math.round(PASSAGE_BEND * Math.sin(angle));
			Column column = surface.column(px, pz);
			if (link == 0) {
				if (column.feature() != Column.Feature.LAND || in.reserved(scale, px, pz)) {
					return null;
				}
				top = Math.max(top, column.groundY());
				lowestTop = Math.min(lowestTop, column.groundY());
				// On a slope the windings would break out of the hillside again and again.
				if (top - lowestTop > 5) {
					return null;
				}
			} else {
				Cavern above = cavern(link - 1, px, pz, column.groundY());
				// It must start on dry cavern floor, or the cavern's lake would drain down it.
				if (!above.open() || above.floor <= waterLevel(link - 1)) {
					return null;
				}
				top = Math.max(top, above.floor);
			}
			Cavern below = cavern(link, px, pz, column.groundY());
			if (below.open() && below.floor >= waterLevel(link)) {
				openBelow++;
			}
		}
		return openBelow < 3 ? null : new Passage(x, z, top, waterLevel(link) + 1);
	}

	private void volcano(int x, int z, int ground, double distance, Block[] out) {
		for (int y = ground - 9; y <= ground; y++) {
			set(out, y, Block.LAVA);
		}
		double wobble = 5 + shape.at(x / 9.0, z / 9.0);
		if (distance <= wobble) {
			for (int y = MAGMA_SEA_TOP; y < ground - 9; y++) {
				set(out, y, Block.LAVA);
			}
		} else {
			for (int y = MAGMA_SEA_TOP + 14; y < ground - 9; y++) {
				set(out, y, y % 7 == 0 ? Block.OBSIDIAN : Block.BASALT);
			}
		}
	}

	private static void set(Block[] out, int y, Block block) {
		if (y > DfTerrain.MIN_Y + 3 && y < DfTerrain.MAX_Y) {
			out[y - DfTerrain.MIN_Y] = block;
		}
	}
}
