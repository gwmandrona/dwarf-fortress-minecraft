package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What is in the coffers of players who hold land or a throne, by the name of their character. Everything else about them is in the history. */
final class ReignData extends SavedData {
	private static final Codec<ReignData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("coffers", Map.of()).forGetter(d -> d.coffers)
	).apply(i, ReignData::new));
	static final SavedDataType<ReignData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "reigns"), ReignData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<String, Integer> coffers;

	ReignData() { this(Map.of()); }

	private ReignData(Map<String, Integer> coffers) { this.coffers = new HashMap<>(coffers); }

	static ReignData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	int coffers(String hero) { return coffers.getOrDefault(hero, 0); }

	void add(String hero, int emeralds) {
		coffers.merge(hero, emeralds, Integer::sum);
		coffers.values().removeIf(left -> left <= 0);
		setDirty();
	}

	void forget(String hero) {
		coffers.remove(hero);
		setDirty();
	}
}
