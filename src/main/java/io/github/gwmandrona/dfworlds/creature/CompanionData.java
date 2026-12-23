package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who travels with whom in one level, by historical figure. Known even while the companion's chunk is not loaded. */
final class CompanionData extends SavedData {
	private static final Codec<CompanionData> CODEC =
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), UUIDUtil.STRING_CODEC)
			.xmap(CompanionData::new, data -> data.leaders);
	private static final SavedDataType<CompanionData> TYPE =
		new SavedDataType<>(CreatureData.id("companions"), CompanionData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, UUID> leaders;

	private CompanionData() {
		this(Map.of());
	}

	private CompanionData(Map<Integer, UUID> leaders) {
		this.leaders = new HashMap<>(leaders);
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

	void add(int figureId, UUID leader) {
		leaders.put(figureId, leader);
		setDirty();
	}

	void remove(int figureId) {
		if (leaders.remove(figureId) != null) {
			setDirty();
		}
	}
}
