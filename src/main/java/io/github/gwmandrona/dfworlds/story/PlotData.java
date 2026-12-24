package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The trail that players follow now. The plots themselves are part of history. Saved with the level. */
final class PlotData extends SavedData {
	static final Codec<PlotData> CODEC = RecordCodecBuilder.create(i -> i.group(
		PlotCase.CODEC.optionalFieldOf("case").forGetter(PlotData::now),
		Codec.INT.optionalFieldOf("wait", -1).forGetter(PlotData::crimeWait),
		Codec.INT.listOf().optionalFieldOf("paid", List.of()).forGetter(d -> List.copyOf(d.paid))
	).apply(i, PlotData::new));

	static final SavedDataType<PlotData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "plots"), PlotData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private PlotCase now;
	/** Ticks near towns until the next crime for a player to look into, or -1 if there never was one. */
	private int wait;
	/** Villains whose bribe a player has taken. They do not offer another. */
	private final Set<Integer> paid;

	PlotData() {
		this(Optional.empty(), -1, List.of());
	}

	private PlotData(Optional<PlotCase> now, int wait, List<Integer> paid) {
		this.now = now.orElse(null);
		this.wait = wait;
		this.paid = new HashSet<>(paid);
	}

	static PlotData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	Optional<PlotCase> now() { return Optional.ofNullable(now); }

	void set(PlotCase next) {
		if (next == now) return;
		now = next;
		setDirty();
	}

	int crimeWait() { return wait; }

	void setCrimeWait(int ticks) {
		wait = ticks;
		setDirty();
	}

	boolean hasPaid(int villain) { return paid.contains(villain); }

	void pay(int villain) {
		paid.add(villain);
		setDirty();
	}
}
