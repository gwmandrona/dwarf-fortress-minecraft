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

/** Which old battlefields players have come to, and which of the dead they took home. */
final class ScarData extends SavedData {
	/**
	 * What one player knows.
	 *
	 * @param known  scars that are on their map, or were
	 * @param sought the dead whom they promised to bring home, with whoever asked
	 * @param marks  the map marker for each of those
	 */
	record Search(Set<Integer> known, Map<Integer, Integer> sought, Map<Integer, Integer> marks) {
		static final Codec<Search> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.listOf().<Set<Integer>>xmap(HashSet::new, List::copyOf).optionalFieldOf("known", Set.of()).forGetter(Search::known),
			Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("sought", Map.of()).forGetter(Search::sought),
			Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("marks", Map.of()).forGetter(Search::marks)
		).apply(i, Search::new));

		Search {
			known = new HashSet<>(known);
			sought = new LinkedHashMap<>(sought);
			marks = new HashMap<>(marks);
		}
	}

	private static final Codec<Integer> NUMBER = Codec.STRING.xmap(Integer::valueOf, String::valueOf);

	private static final Codec<ScarData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(NUMBER, Codec.BOOL).optionalFieldOf("settled", Map.of()).forGetter(d -> d.settled),
		Codec.INT.listOf().optionalFieldOf("lifted", List.of()).forGetter(d -> List.copyOf(d.lifted)),
		Codec.INT.listOf().optionalFieldOf("home", List.of()).forGetter(d -> List.copyOf(d.home)),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Search.CODEC).optionalFieldOf("players", Map.of()).forGetter(d -> d.players)
	).apply(i, ScarData::new));

	static final SavedDataType<ScarData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "scars"), ScarData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Scars that somebody came near, and if there was room for them. */
	private final Map<Integer, Boolean> settled;
	private final Set<Integer> lifted, home;
	private final Map<UUID, Search> players;

	private ScarData() { this(Map.of(), List.of(), List.of(), Map.of()); }

	private ScarData(Map<Integer, Boolean> settled, List<Integer> lifted, List<Integer> home, Map<UUID, Search> players) {
		this.settled = new HashMap<>(settled);
		this.lifted = new HashSet<>(lifted);
		this.home = new HashSet<>(home);
		this.players = new HashMap<>(players);
	}

	static ScarData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	boolean isSettled(int scar) { return settled.containsKey(scar); }

	/** True unless somebody looked and there was no room for it. */
	boolean isThere(int scar) { return settled.getOrDefault(scar, true); }

	void settle(int scar, boolean there) {
		settled.put(scar, there);
		setDirty();
	}

	/** Whose bones were taken from where they lay. */
	boolean isLifted(int figure) { return lifted.contains(figure); }

	void lift(int figure) {
		lifted.add(figure);
		setDirty();
	}

	/** Who was brought home, or laid to rest because nobody waits for them. */
	boolean isHome(int figure) { return home.contains(figure); }

	/** Whoever still looked for them no longer has to. */
	void bringHome(int figure) {
		home.add(figure);
		setDirty();
	}

	Search of(UUID player) { return players.computeIfAbsent(player, id -> new Search(Set.of(), Map.of(), Map.of())); }

	void forget(UUID player) {
		players.remove(player);
		setDirty();
	}
}
