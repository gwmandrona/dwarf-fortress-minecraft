package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** How far each town of a level has been built out, and which of its houses stand empty. */
final class GrowthData extends SavedData {
	/** Instead of the number of steps done: it stands, or the ground was not free. */
	static final int DONE = -1, REFUSED = -2;

	/** Call {@link #setDirty} after changing anything here. */
	static final class Town {
		static final Codec<Town> CODEC = RecordCodecBuilder.create(i -> i.group(
			byNumber(Codec.INT).optionalFieldOf("houses", Map.of()).forGetter(t -> t.houses),
			byNumber(Codec.INT).optionalFieldOf("wall", Map.of()).forGetter(t -> t.wall),
			Codec.INT.optionalFieldOf("rings", 0).forGetter(t -> t.rings),
			Codec.BOOL.optionalFieldOf("fallen", false).forGetter(t -> t.fallen),
			byNumber(Codec.STRING.xmap(SiteFate.Kind::valueOf, SiteFate.Kind::name)).optionalFieldOf("deserted", Map.of()).forGetter(t -> t.deserted),
			Codec.LONG.optionalFieldOf("time", 0L).forGetter(t -> t.time),
			Codec.BOOL.optionalFieldOf("camp", false).forGetter(t -> t.camp)
		).apply(i, Town::new));

		/** Steps done, by the number of the lot in {@link Expansion#lots}. */
		final Map<Integer, Integer> houses;
		/** The same for each stretch of the wall. */
		final Map<Integer, Integer> wall;
		/** Rings of plots inside the wall, or 0 if there is none. */
		int rings;
		/** True if the wall fell with the town. */
		boolean fallen;
		/** The look of every house without people, by {@link StoryLevel#key}. */
		final Map<Integer, SiteFate.Kind> deserted;
		/** The game time when someone last saw it. */
		long time;
		/** True once the tents of a new village stand. */
		boolean camp;

		Town() { this(Map.of(), Map.of(), 0, false, Map.of(), 0, false); }

		private Town(Map<Integer, Integer> houses, Map<Integer, Integer> wall, int rings, boolean fallen, Map<Integer, SiteFate.Kind> deserted, long time, boolean camp) {
			this.houses = new TreeMap<>(houses);
			this.wall = new TreeMap<>(wall);
			this.rings = rings;
			this.fallen = fallen;
			this.deserted = new HashMap<>(deserted);
			this.time = time;
			this.camp = camp;
		}
	}

	private static final Codec<GrowthData> CODEC = byNumber(Town.CODEC).optionalFieldOf("towns", Map.of()).codec().xmap(GrowthData::new, d -> d.towns);

	static final SavedDataType<GrowthData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "growth"), GrowthData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, Town> towns;

	GrowthData() { this(Map.of()); }

	private GrowthData(Map<Integer, Town> towns) { this.towns = new HashMap<>(towns); }

	private static <T> Codec<Map<Integer, T>> byNumber(Codec<T> value) {
		return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), value);
	}

	static GrowthData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	Map<Integer, Town> towns() { return towns; }

	Town town(int site) { return towns.computeIfAbsent(site, id -> new Town()); }
}
