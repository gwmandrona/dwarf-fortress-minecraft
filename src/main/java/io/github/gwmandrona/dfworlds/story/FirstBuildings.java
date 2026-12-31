package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Remembers which places of a saved game keep the simple buildings that the mod made at first. Those are the ones that had
 * land around them when the game was first opened with a mod that builds in another way. Half of a town in each way would
 * leave broken houses, so each place is all of one kind. The answer is written into the save before any new land is made.
 */
final class FirstBuildings {
	private static final String FILE = "dfworlds_first_buildings.properties", SITES = "sites", HALLLESS = "without_trading_halls", SHALLOW = "without_dungeons", STRAIGHT = "with_straight_streets", VILLAGES = "villages", STRAIGHT_VILLAGES = "villages_with_straight_streets", OLDER = "older";
	private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.mca");
	private static final int CHUNKS = 1024, SIDE = 32;
	/** Blocks from the middle of a place. Halls in the rock and the tunnels below them reach further. */
	private static final int NEAR = 104, NEAR_HALLS = 152, NEAR_DUNGEONS = DungeonMap.REACH + 16;
	/** Winding streets make a town wider, and its harbor, the dungeons around it and the roads to it depend on that. So nothing of them may have been seen. */
	private static final int NEAR_STREETS = 480;

	private final Path file, regions;
	private Properties saved;

	private FirstBuildings(Path file, Path regions) {
		this.file = file;
		this.regions = regions;
	}

	/** For the game that is about to start. */
	static FirstBuildings of(MinecraftServer server) {
		Path root = server.getWorldPath(LevelResource.ROOT);
		return new FirstBuildings(server.getWorldPath(LevelResource.DATA).resolve(FILE), DimensionType.getStorageFolder(Level.OVERWORLD, root).resolve("region"));
	}

	/** Only for tests. */
	static FirstBuildings at(Path file, Path regions) { return new FirstBuildings(file, regions); }

	/** The places that keep their first buildings. */
	synchronized Set<Integer> sites(DfWorld world) {
		load(world);
		return numbers(SITES);
	}

	/** The places that were seen before there were trading halls. Nothing in them moves to make room for one. */
	synchronized Set<Integer> withoutHalls(DfWorld world) {
		load(world);
		return numbers(HALLLESS);
	}

	/** The places that were seen before there were dungeons. Nobody finds a stair where there was none. */
	synchronized Set<Integer> withoutDungeons(DfWorld world) {
		load(world);
		return numbers(SHALLOW);
	}

	/** The places that were seen while all streets were straight. */
	synchronized Set<Integer> withStraightStreets(DfWorld world) {
		load(world);
		return numbers(STRAIGHT);
	}

	private Set<Integer> numbers(String key) { return Stream.of(saved.getProperty(key, "").split(",")).filter(s -> !s.isBlank()).map(Integer::valueOf).collect(Collectors.toUnmodifiableSet()); }

	/** Villages that settlers founded before keep theirs too. Gives the highest number of those. */
	synchronized int villages(int highest) {
		if (saved == null || !Boolean.parseBoolean(saved.getProperty(OLDER))) return -1;
		if (saved.getProperty(VILLAGES) == null) {
			saved.setProperty(VILLAGES, Integer.toString(highest));
			save();
		}
		return Integer.parseInt(saved.getProperty(VILLAGES));
	}

	/** The same for villages that were founded while all streets were straight. */
	synchronized int straightVillages(int highest) {
		if (saved == null) return -1;
		if (saved.getProperty(STRAIGHT_VILLAGES) == null) {
			saved.setProperty(STRAIGHT_VILLAGES, Integer.toString(highest));
			save();
		}
		return Integer.parseInt(saved.getProperty(STRAIGHT_VILLAGES));
	}

	private void load(DfWorld world) {
		if (saved != null) return;
		Properties found = new Properties();
		try {
			if (Files.exists(file)) {
				try (var in = Files.newInputStream(file)) {
					found.load(in);
				}
				if (found.getProperty(HALLLESS) == null || found.getProperty(SHALLOW) == null || found.getProperty(STRAIGHT) == null) {
					// The first start with trading halls, with dungeons, or with streets that wind.
					Set<Long> chunks = chunks(regions);
					if (found.getProperty(HALLLESS) == null) found.setProperty(HALLLESS, seen(world, chunks, false));
					if (found.getProperty(SHALLOW) == null) found.setProperty(SHALLOW, seen(world, chunks, true));
					found.setProperty(STRAIGHT, straight(world, chunks));
					saved = found;
					save();
				}
				saved = found;
				return;
			}
			Set<Long> chunks = chunks(regions);
			String seen = seen(world, chunks, false);
			found.setProperty(SITES, seen);
			found.setProperty(HALLLESS, seen);
			found.setProperty(STRAIGHT, straight(world, chunks));
			found.setProperty(SHALLOW, seen(world, chunks, true));
			found.setProperty(OLDER, Boolean.toString(!chunks.isEmpty()));
			saved = found;
			save();
			if (!chunks.isEmpty()) DfWorldsMod.LOGGER.info("This save is older than the new buildings. These of its places were seen before and keep the buildings they have: {}", seen);
		} catch (IOException e) {
			// To go on would mean to guess, and a wrong guess breaks towns for good.
			throw new UncheckedIOException("Could not find out which towns of this save were built before", e);
		}
	}

	/** The numbers of all places with land around them, or only of those that may have a dungeon. */
	private static String seen(DfWorld world, Set<Long> chunks, boolean dungeons) {
		WorldScale scale = WorldScale.of(world);
		return world.sites().stream().filter(site -> (!dungeons || Dungeon.makeOf(site) != null) && isNear(scale, site, chunks, dungeons ? NEAR_DUNGEONS : TownPlan.isUnderground(site) ? NEAR_HALLS : NEAR)).map(Site::id).sorted().map(String::valueOf).collect(Collectors.joining(","));
	}

	private static String straight(DfWorld world, Set<Long> chunks) {
		WorldScale scale = WorldScale.of(world);
		return world.sites().stream().filter(site -> isNear(scale, site, chunks, NEAR_STREETS)).map(Site::id).sorted().map(String::valueOf).collect(Collectors.joining(","));
	}

	private void save() {
		try {
			Files.createDirectories(file.getParent());
			try (var out = Files.newOutputStream(file)) {
				saved.store(out, "Places that keep the first kind of buildings. Do not delete this file.");
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Could not save which towns were built before", e);
		}
	}

	private static boolean isNear(WorldScale scale, Site site, Set<Long> chunks, int near) {
		if (chunks.isEmpty()) return false;
		WorldScale.Area area = scale.areaOf(site);
		int x = (area.minX() + area.maxX() + 1) / 2, z = (area.minZ() + area.maxZ() + 1) / 2;
		for (int cx = x - near >> 4; cx <= x + near >> 4; cx++) for (int cz = z - near >> 4; cz <= z + near >> 4; cz++) if (chunks.contains(pack(cx, cz))) return true;
		return false;
	}

	private static long pack(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

	/** Every chunk that was ever saved. A region file begins with the place of each, which is 0 for those that are not there. */
	static Set<Long> chunks(Path regions) throws IOException {
		Set<Long> chunks = new HashSet<>();
		if (!Files.isDirectory(regions)) return chunks;
		try (Stream<Path> files = Files.list(regions)) {
			for (Path region : files.toList()) {
				Matcher name = REGION.matcher(region.getFileName().toString());
				if (!name.matches() || Files.size(region) < CHUNKS * 4L) continue;
				int rx = Integer.parseInt(name.group(1)), rz = Integer.parseInt(name.group(2));
				try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(region)))) {
					for (int i = 0; i < CHUNKS; i++) if (in.readInt() != 0) chunks.add(pack(rx * SIDE + i % SIDE, rz * SIDE + i / SIDE));
				}
			}
		}
		return chunks;
	}
}
