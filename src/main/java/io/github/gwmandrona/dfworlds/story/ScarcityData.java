package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.market.Ware;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What players promised to towns in need, and what can be seen of the need in their streets. */
final class ScarcityData extends SavedData {
	/**
	 * @param season seasons since the export when the player gave their word
	 * @param owed   emeralds that wait for them because the road is free, or 0 while there is something to do
	 */
	record Pledge(UUID player, int site, Ware ware, int season, int owed) {
		static final Codec<Pledge> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Pledge::player),
			Codec.INT.fieldOf("site").forGetter(Pledge::site),
			Codec.STRING.xmap(Ware::valueOf, Ware::name).fieldOf("ware").forGetter(Pledge::ware),
			Codec.INT.fieldOf("season").forGetter(Pledge::season),
			Codec.INT.optionalFieldOf("owed", 0).forGetter(Pledge::owed)
		).apply(i, Pledge::new));
	}

	/**
	 * @param look    what {@link Stalls} put into the square, or an empty string
	 * @param emptied by barrel, the slots whose goods were taken out, as bits
	 */
	record Street(String look, Map<BlockPos, Integer> emptied) {
		static final Codec<Street> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("look").forGetter(Street::look),
			Codec.unboundedMap(Codec.STRING.xmap(s -> BlockPos.of(Long.parseLong(s)), p -> String.valueOf(p.asLong())), Codec.INT)
				.optionalFieldOf("emptied", Map.of()).forGetter(Street::emptied)
		).apply(i, Street::new));

		static final Street USUAL = new Street("", Map.of());
	}

	private static final Codec<ScarcityData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Pledge.CODEC.listOf().optionalFieldOf("pledges", List.of()).forGetter(d -> d.pledges),
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Street.CODEC).optionalFieldOf("streets", Map.of()).forGetter(d -> d.streets)
	).apply(i, ScarcityData::new));

	static final SavedDataType<ScarcityData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "scarcity"), ScarcityData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Pledge> pledges;
	private final Map<Integer, Street> streets;

	ScarcityData() { this(List.of(), Map.of()); }

	private ScarcityData(List<Pledge> pledges, Map<Integer, Street> streets) {
		this.pledges = new ArrayList<>(pledges);
		this.streets = new HashMap<>(streets);
	}

	static ScarcityData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	List<Pledge> pledges() { return List.copyOf(pledges); }

	/** One for each player and town. */
	void put(Pledge pledge) {
		pledges.removeIf(p -> p.player().equals(pledge.player()) && p.site() == pledge.site());
		pledges.add(pledge);
		setDirty();
	}

	void remove(Pledge pledge) {
		if (pledges.remove(pledge)) setDirty();
	}

	/** Whoever comes after them gave nobody their word. */
	void forget(UUID player) {
		if (pledges.removeIf(p -> p.player().equals(player))) setDirty();
	}

	Street street(int site) { return streets.getOrDefault(site, Street.USUAL); }

	void show(int site, Street street) {
		if (street.equals(Street.USUAL)) streets.remove(site);
		else streets.put(site, street);
		setDirty();
	}
}
