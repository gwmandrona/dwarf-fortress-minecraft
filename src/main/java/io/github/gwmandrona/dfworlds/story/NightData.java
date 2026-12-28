package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who promised to look for whom, who is owed thanks, and which towns a troll came to lately. Saved with the level. */
final class NightData extends SavedData {
	/**
	 * What one player has to do with those who were carried off.
	 *
	 * @param sought  whom they promised to bring home, with whoever asked
	 * @param rescued whom they freed, and whose family has not thanked them yet, with true if they had promised it
	 * @param marks   the map marker for each of those they look for
	 */
	record Search(Map<Integer, Integer> sought, Map<Integer, Boolean> rescued, Map<Integer, Integer> marks) {
		static final Codec<Search> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("sought", Map.of()).forGetter(Search::sought),
			Codec.unboundedMap(NUMBER, Codec.BOOL).optionalFieldOf("rescued", Map.of()).forGetter(Search::rescued),
			Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("marks", Map.of()).forGetter(Search::marks)
		).apply(i, Search::new));

		Search {
			sought = new LinkedHashMap<>(sought);
			rescued = new LinkedHashMap<>(rescued);
			marks = new HashMap<>(marks);
		}
	}

	private static final Codec<Integer> NUMBER = Codec.STRING.xmap(Integer::valueOf, String::valueOf);

	private static final Codec<NightData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(NUMBER, Codec.LONG).optionalFieldOf("struck", Map.of()).forGetter(d -> d.struck),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Search.CODEC).optionalFieldOf("players", Map.of()).forGetter(d -> d.players)
	).apply(i, NightData::new));

	static final SavedDataType<NightData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "night"), NightData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** By town, the game time at which a troll came last. */
	private final Map<Integer, Long> struck;
	private final Map<UUID, Search> players;

	NightData() { this(Map.of(), Map.of()); }

	private NightData(Map<Integer, Long> struck, Map<UUID, Search> players) {
		this.struck = new HashMap<>(struck);
		this.players = new HashMap<>(players);
	}

	static NightData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	/** Ticks since a troll came to this town, or a very long time. */
	long since(int town, long now) { return struck.containsKey(town) ? now - struck.get(town) : Long.MAX_VALUE; }

	void strike(int town, long now) {
		struck.put(town, now);
		setDirty();
	}

	Search of(UUID player) { return players.computeIfAbsent(player, id -> new Search(Map.of(), Map.of(), Map.of())); }

	/** Everyone that some player looks for. */
	Set<Integer> sought() {
		Set<Integer> all = new HashSet<>();
		players.values().forEach(search -> all.addAll(search.sought().keySet()));
		return all;
	}

	void forget(UUID player) {
		players.remove(player);
		setDirty();
	}
}
