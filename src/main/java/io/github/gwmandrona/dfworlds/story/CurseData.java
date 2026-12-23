package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.curse.WereKind;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The vampire that is hunting now, and the townspeople whom werebeasts have bitten. Saved with the level. */
final class CurseData extends SavedData {
	static final Codec<CurseData> CODEC = RecordCodecBuilder.create(i -> i.group(
		VampireCase.CODEC.optionalFieldOf("vampire").forGetter(CurseData::hunt),
		Codec.INT.optionalFieldOf("vampire_wait", -1).forGetter(d -> d.wait),
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.STRING.xmap(WereKind::valueOf, WereKind::name))
			.optionalFieldOf("bitten", Map.of()).forGetter(d -> d.bitten),
		Codec.LONG.optionalFieldOf("last_moon", -1L).forGetter(d -> d.lastMoon)
	).apply(i, CurseData::new));

	private static final SavedDataType<CurseData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "curses"), CurseData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private VampireCase hunt;
	/** Ticks in towns until the next vampire, or -1 if there has been none yet. */
	private int wait;
	private final Map<Integer, WereKind> bitten;
	private long lastMoon;

	private CurseData() {
		this(Optional.empty(), -1, Map.of(), -1);
	}

	private CurseData(Optional<VampireCase> hunt, int wait, Map<Integer, WereKind> bitten, long lastMoon) {
		this.hunt = hunt.orElse(null);
		this.wait = wait;
		this.bitten = new HashMap<>(bitten);
		this.lastMoon = lastMoon;
	}

	static CurseData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	Optional<VampireCase> hunt() { return Optional.ofNullable(hunt); }

	void setHunt(VampireCase now) {
		hunt = now;
		setDirty();
	}

	int vampireWait() { return wait; }

	void setVampireWait(int ticks) {
		wait = ticks;
		setDirty();
	}

	Map<Integer, WereKind> bitten() { return Map.copyOf(bitten); }

	void bite(int figure, WereKind kind) {
		bitten.put(figure, kind);
		setDirty();
	}

	/** True once for each day, so the moon calls only once a night. */
	boolean markMoon(long day) {
		if (lastMoon == day) return false;
		lastMoon = day;
		setDirty();
		return true;
	}
}
