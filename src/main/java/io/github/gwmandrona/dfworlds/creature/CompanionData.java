package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who travels with whom in one level, by historical figure. Known even while the companion's chunk is not loaded. */
final class CompanionData extends SavedData {
	private static final Codec<Integer> FIGURE = Codec.STRING.xmap(Integer::valueOf, String::valueOf);
	private static final Codec<Map<Integer, UUID>> LEADERS = Codec.unboundedMap(FIGURE, UUIDUtil.STRING_CODEC);
	private static final Codec<CompanionData> CODEC = Codec.withAlternative(
		RecordCodecBuilder.create(instance -> instance.group(
			LEADERS.fieldOf("leaders").forGetter(data -> data.leaders),
			Codec.unboundedMap(FIGURE, BlockPos.CODEC).optionalFieldOf("seen", Map.of()).forGetter(data -> data.seen)
		).apply(instance, CompanionData::new)),
		// Saves from before the party page hold only the leaders.
		LEADERS.xmap(leaders -> new CompanionData(leaders, Map.of()), data -> data.leaders));
	private static final SavedDataType<CompanionData> TYPE =
		new SavedDataType<>(CreatureData.id("companions"), CompanionData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, UUID> leaders;
	/** Where each companion was when it was last loaded, or told to wait. */
	private final Map<Integer, BlockPos> seen;

	private CompanionData() {
		this(Map.of(), Map.of());
	}

	private CompanionData(Map<Integer, UUID> leaders, Map<Integer, BlockPos> seen) {
		this.leaders = new HashMap<>(leaders);
		this.seen = new HashMap<>(seen);
	}

	static CompanionData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	boolean has(int figureId) {
		return leaders.containsKey(figureId);
	}

	int partySize(UUID leader) {
		return (int) leaders.values().stream().filter(leader::equals).count();
	}

	/** The figures who travel with this player, in the same order every time. */
	List<Integer> partyOf(UUID leader) {
		return leaders.entrySet().stream().filter(each -> each.getValue().equals(leader)).map(Map.Entry::getKey).sorted().toList();
	}

	BlockPos lastSeen(int figureId) {
		return seen.get(figureId);
	}

	void see(int figureId, BlockPos pos) {
		if (leaders.containsKey(figureId) && !pos.equals(seen.put(figureId, pos))) {
			setDirty();
		}
	}

	void add(int figureId, UUID leader) {
		leaders.put(figureId, leader);
		setDirty();
	}

	void remove(int figureId) {
		seen.remove(figureId);
		if (leaders.remove(figureId) != null) {
			setDirty();
		}
	}
}
