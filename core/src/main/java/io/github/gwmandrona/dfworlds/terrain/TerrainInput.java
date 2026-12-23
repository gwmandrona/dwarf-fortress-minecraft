package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.River;
import io.github.gwmandrona.dfworlds.model.RockLayers;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.UndergroundRegion;
import io.github.gwmandrona.dfworlds.model.WorldConstruction;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** The part of a DF export that shapes terrain. Arrays are indexed {@code y * width + x}. */
public final class TerrainInput {
	private static final Set<String> NATURAL_SITES = Set.of("cave", "lair", "camp", "mountain halls");
	public static final int LAKE = 1;
	public static final int RIVER = 2;
	public static final int ROAD = 4;
	public static final int NORTH = 1;
	public static final int SOUTH = 2;
	public static final int WEST = 4;
	public static final int EAST = 8;

	public final int width;
	public final int height;
	public final int[] biome;
	public final int[] evilness;
	public final int[] savagery;
	public final int[] elevation;
	public final int[] flags;
	public final int[] volcanism;
	/** 0 none, 1 peak, 2 volcano. */
	public final int[] peak;
	public final int[] riverDirs;
	/** How much water a river carries through the tile, as the game counts it. 0 if the export did not say. */
	public final int[] riverFlow;
	/** Road directions, same bits as riverDirs. */
	public final int[] roadDirs;
	/** Which tiles have cavern layer 1, 2, 3. A null entry means the export did not say, so it is everywhere. */
	public final boolean[][] cavern = new boolean[3][];

	/** The exported rock, or null to make some up. */
	RockLayers rock;

	/** Built-up places, which get gentler ground. */
	final List<Site> builtSites = new ArrayList<>();

	public TerrainInput(int width, int height) {
		this.width = width;
		this.height = height;
		int n = width * height;
		biome = new int[n];
		evilness = new int[n];
		savagery = new int[n];
		elevation = new int[n];
		flags = new int[n];
		volcanism = new int[n];
		peak = new int[n];
		riverDirs = new int[n];
		riverFlow = new int[n];
		roadDirs = new int[n];
	}

	public static TerrainInput from(DfWorld world) {
		TerrainInput in = new TerrainInput(world.width(), world.height());
		in.rock = world.geology().orElse(null);
		for (int i = 0; i < in.biome.length; i++) {
			WorldTile tile = world.tiles().get(i);
			in.biome[i] = tile.biome().ordinal();
			in.evilness[i] = tile.evilness();
			in.savagery[i] = tile.savagery();
			in.elevation[i] = tile.elevation();
			in.flags[i] = (tile.lake() ? LAKE : 0) | (tile.river() ? RIVER : 0) | (tile.road() ? ROAD : 0);
			in.volcanism[i] = tile.volcanism();
			in.peak[i] = tile.peak().ordinal();
			in.riverDirs[i] = tile.riverDirs();
		}
		for (River river : world.rivers()) {
			for (River.Point point : river.path()) {
				if (in.inside(point.x(), point.y())) {
					int i = in.index(point.x(), point.y());
					in.riverFlow[i] = Math.max(in.riverFlow[i], point.flow());
				}
			}
		}
		boolean anyRoad = false;
		for (WorldConstruction construction : world.constructions()) {
			if (construction.type().equals("road") || construction.type().equals("bridge")) {
				in.addRoad(construction.tiles().stream().map(c -> new int[] {c.x(), c.y()}).toList());
				anyRoad = true;
			}
		}
		if (!anyRoad) {
			in.joinFlaggedRoads();
		}
		for (Site site : world.sites()) {
			if (!NATURAL_SITES.contains(site.type())) {
				in.builtSites.add(site);
			}
		}
		for (UndergroundRegion region : world.undergroundRegions()) {
			if (region.type().equals("cavern") && region.depth() >= 1 && region.depth() <= 3) {
				int layer = region.depth() - 1;
				if (in.cavern[layer] == null) {
					in.cavern[layer] = new boolean[in.biome.length];
				}
				for (Coord c : region.tiles()) {
					if (in.inside(c.x(), c.y())) {
						in.cavern[layer][in.index(c.x(), c.y())] = true;
					}
				}
			}
		}
		return in;
	}

	public boolean inside(int x, int y) {
		return x >= 0 && y >= 0 && x < width && y < height;
	}

	public int index(int x, int y) {
		return y * width + x;
	}

	Biome biomeAt(int i) {
		return Biome.byNumber(biome[i]);
	}

	boolean isOcean(int i) {
		return BiomeTraits.kind(biomeAt(i)) == BiomeTraits.Kind.OCEAN;
	}

	boolean isLake(int i) {
		return !isOcean(i) && ((flags[i] & LAKE) != 0 || BiomeTraits.kind(biomeAt(i)) == BiomeTraits.Kind.LAKE);
	}

	/** Adds a road along consecutive tiles, as a legends_plus world_construction lists them. Gaps are skipped. */
	public void addRoad(List<int[]> tiles) {
		for (int i = 1; i < tiles.size(); i++) {
			connect(tiles.get(i - 1), tiles.get(i));
		}
	}

	/** Fallback when only the CSV's road flag is known: join neighbouring road tiles. */
	public void joinFlaggedRoads() {
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				if ((flags[index(x, y)] & ROAD) == 0) {
					continue;
				}
				if (x + 1 < width && (flags[index(x + 1, y)] & ROAD) != 0) {
					connect(new int[] {x, y}, new int[] {x + 1, y});
				}
				if (y + 1 < height && (flags[index(x, y + 1)] & ROAD) != 0) {
					connect(new int[] {x, y}, new int[] {x, y + 1});
				}
			}
		}
	}

	private void connect(int[] a, int[] b) {
		if (!inside(a[0], a[1]) || !inside(b[0], b[1])) {
			return;
		}
		int dx = b[0] - a[0];
		int dy = b[1] - a[1];
		if (Math.abs(dx) == 1 && Math.abs(dy) == 1) {
			// DF paths can step diagonally; go through the corner tile that is not ocean if there is one.
			int[] corner = isOcean(index(b[0], a[1])) ? new int[] {a[0], b[1]} : new int[] {b[0], a[1]};
			connect(a, corner);
			connect(corner, b);
			return;
		}
		int forward = dx == 1 && dy == 0 ? EAST : dx == -1 && dy == 0 ? WEST
				: dy == 1 && dx == 0 ? SOUTH : dy == -1 && dx == 0 ? NORTH : 0;
		if (forward == 0) {
			return;
		}
		roadDirs[index(a[0], a[1])] |= forward;
		roadDirs[index(b[0], b[1])] |= opposite(forward);
	}

	static int opposite(int dir) {
		return switch (dir) {
			case NORTH -> SOUTH;
			case SOUTH -> NORTH;
			case WEST -> EAST;
			case EAST -> WEST;
			default -> 0;
		};
	}

	static int dx(int dir) {
		return dir == EAST ? 1 : dir == WEST ? -1 : 0;
	}

	static int dy(int dir) {
		return dir == SOUTH ? 1 : dir == NORTH ? -1 : 0;
	}

	/** Blocks from the centre of a town with two rings of plots to the far side of its outermost street, and a tree's width more. */
	private static final int SMALLEST_TOWN = 46;

	/** Whether a built site covers the block, so that nothing else should be put there. */
	boolean reserved(WorldScale scale, int blockX, int blockZ) {
		for (Site site : builtSites) {
			WorldScale.Area area = scale.areaOf(site);
			if (blockX >= area.minX() && blockX <= area.maxX() && blockZ >= area.minZ() && blockZ <= area.maxZ()) {
				return true;
			}
		}
		return false;
	}

	/** The same with room for the streets of small sites, whose towns are laid out larger than their bounds. */
	boolean settled(WorldScale scale, int blockX, int blockZ) {
		for (Site site : builtSites) {
			WorldScale.Area area = scale.areaOf(site);
			int x = Math.abs(blockX - (area.minX() + area.maxX() + 1) / 2), z = Math.abs(blockZ - (area.minZ() + area.maxZ() + 1) / 2);
			if (Math.max(x, z) <= SMALLEST_TOWN) return true;
		}
		return reserved(scale, blockX, blockZ);
	}

	/** Neighbour tile indices of the set direction bits; -1 stands for a neighbour off the map. */
	List<int[]> neighbours(int i, int dirs) {
		List<int[]> out = new ArrayList<>(4);
		for (int dir = 1; dir <= 8; dir <<= 1) {
			if ((dirs & dir) != 0) {
				int x = i % width + dx(dir);
				int y = i / width + dy(dir);
				out.add(new int[] {dir, inside(x, y) ? index(x, y) : -1});
			}
		}
		return out;
	}
}
