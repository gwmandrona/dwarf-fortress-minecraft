package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Lore;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Where the dungeons of an exported world are. Each is worked out when somebody first needs it. Safe to share between threads. */
final class DungeonMap {
	/** Blocks from the middle of a site that a dungeon may reach. */
	static final int REACH = 112;
	/** Rock that is left between a dungeon and the buildings of another place, and below it. */
	private static final int APART = 6, BOTTOM = 10;

	private final StoryLevel built;
	private final Map<Integer, Optional<PlacedDungeon>> known = new ConcurrentHashMap<>();
	/** Sites that may have one, by each chunk it could reach. */
	private final Map<Long, List<Integer>> near = new HashMap<>();
	private final Set<Integer> without;
	private Lore lore;

	/** @param without sites that players saw before there were dungeons */
	DungeonMap(StoryLevel built, Set<Integer> without) {
		this.built = built;
		this.without = without;
		for (StoryLevel.PlacedSite place : built.places()) {
			if (!mayHaveOne(place)) continue;
			for (int x = place.centerX() - REACH >> 4; x <= place.centerX() + REACH >> 4; x++) {
				for (int z = place.centerZ() - REACH >> 4; z <= place.centerZ() + REACH >> 4; z++) near.merge(ChunkPos.pack(x, z), List.of(place.site().id()), DungeonMap::both);
			}
		}
	}

	private static List<Integer> both(List<Integer> some, List<Integer> more) {
		List<Integer> all = new java.util.ArrayList<>(some);
		all.addAll(more);
		return List.copyOf(all);
	}

	private boolean mayHaveOne(StoryLevel.PlacedSite place) {
		return Dungeon.makeOf(place.site()) != null && place.plan().fate().kind() == SiteFate.Kind.WILD && !without.contains(place.site().id())
			&& place.plan().plots().size() == 1 && place.plan().plots().getFirst().look() != null;
	}

	private synchronized Lore lore() {
		if (lore == null) lore = new Lore(built.history());
		return lore;
	}

	Optional<PlacedDungeon> of(int site) {
		Optional<PlacedDungeon> found = known.get(site);
		if (found != null) return found;
		StoryLevel.PlacedSite place = built.place(site).filter(this::mayHaveOne).orElse(null);
		return place == null ? Optional.empty() : known.computeIfAbsent(site, id -> dig(place));
	}

	private Optional<PlacedDungeon> dig(StoryLevel.PlacedSite place) {
		StoryLevel.PlacedPlot above = built.plotsOf(place.site().id()).getFirst();
		int x = above.x(), y = above.floorY(), z = above.z();
		return Dungeon.of(lore(), place.site(), (dx, dz) -> built.ground().at(x + dx, z + dz) - y, above.plot().width() / 2, DfTerrain.MIN_Y + BOTTOM - y,
			(minX, minZ, maxX, maxZ) -> isClear(place, minX, minZ, maxX, maxZ)).map(dungeon -> new PlacedDungeon(dungeon, above.plot().look(), new BlockPos(x, y, z)));
	}

	/** Two dungeons never cross the line in the middle between them, so neither has to know the other. */
	private boolean isClear(StoryLevel.PlacedSite own, int minX, int minZ, int maxX, int maxZ) {
		if (Math.max(Math.max(-minX, maxX), Math.max(-minZ, maxZ)) > REACH) return false;
		for (StoryLevel.PlacedSite other : built.places()) {
			int east = other.centerX() - own.centerX(), south = other.centerZ() - own.centerZ();
			if (other == own || Math.max(Math.abs(east), Math.abs(south)) > 2 * REACH + other.plan().radius()) continue;
			boolean alongX = Math.abs(east) >= Math.abs(south);
			int away = Math.max(Math.abs(east), Math.abs(south)), room = away - other.plan().radius() - APART;
			if (mayHaveOne(other)) room = Math.min(room, away / 2 - APART);
			if ((alongX ? east > 0 ? maxX : -minX : south > 0 ? maxZ : -minZ) > room) return false;
		}
		return true;
	}

	List<PlacedDungeon> in(long chunk) {
		List<Integer> sites = near.getOrDefault(chunk, List.of());
		return sites.isEmpty() ? List.of() : sites.stream().map(this::of).flatMap(Optional::stream).toList();
	}

	/** The one that has this block, or a block so near to it. */
	Optional<PlacedDungeon> at(BlockPos pos, double margin) {
		for (PlacedDungeon dungeon : in(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4))) if (dungeon.contains(pos, margin)) return Optional.of(dungeon);
		return Optional.empty();
	}
}
