package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What there is to remember about festivals: what was put into the squares, and what each player has done there. */
final class FestivalData extends SavedData {
	/** @param before true for what was there before the festival, and false for what the festival put there */
	record Placed(BlockPos pos, BlockState state, boolean before) {
		static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Placed::pos),
			BlockState.CODEC.fieldOf("state").forGetter(Placed::state),
			Codec.BOOL.optionalFieldOf("before", false).forGetter(Placed::before)
		).apply(i, Placed::new));
	}

	/** @param key which festival a square is decked out for, as {@link io.github.gwmandrona.dfworlds.season.Festival#key} gives it */
	record Fair(String key, List<Placed> blocks) {
		static final Codec<Fair> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("key").forGetter(Fair::key),
			Placed.CODEC.listOf().fieldOf("blocks").forGetter(Fair::blocks)
		).apply(i, Fair::new));
	}

	private static final Codec<FestivalData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Fair.CODEC).optionalFieldOf("fairs", Map.of()).forGetter(d -> d.fairs),
		Codec.STRING.listOf().optionalFieldOf("done", List.of()).forGetter(d -> List.copyOf(d.done)),
		Codec.INT.optionalFieldOf("called", -1).forGetter(d -> d.called),
		Codec.LONG.optionalFieldOf("called_until", 0L).forGetter(d -> d.calledUntil)
	).apply(i, FestivalData::new));

	static final SavedDataType<FestivalData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "festivals"), FestivalData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, Fair> fairs;
	private final Set<String> done;
	/** A town that celebrates out of turn, because somebody asked for it with a command, and until which game time. */
	private int called;
	private long calledUntil;

	FestivalData() { this(Map.of(), List.of(), -1, 0); }

	private FestivalData(Map<Integer, Fair> fairs, List<String> done, int called, long calledUntil) {
		this.fairs = new HashMap<>(fairs);
		this.done = new HashSet<>(done);
		this.called = called;
		this.calledUntil = calledUntil;
	}

	static FestivalData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	/** Null if the square looks as usual. */
	Fair fair(int site) { return fairs.get(site); }

	void put(int site, Fair fair) {
		if (fair == null) fairs.remove(site);
		else fairs.put(site, new Fair(fair.key(), new ArrayList<>(fair.blocks())));
		setDirty();
	}

	boolean isCalled(int site, long now) { return called == site && now < calledUntil; }

	void call(int site, long until) {
		called = site;
		calledUntil = until;
		setDirty();
	}

	/** Notes that a player has done this at a festival. False if they had before. */
	boolean first(UUID player, String key, String what) {
		if (!done.add(player + "/" + key + "/" + what)) return false;
		setDirty();
		return true;
	}

	boolean has(UUID player, String key, String what) { return done.contains(player + "/" + key + "/" + what); }

	/** Festivals of earlier years do not come back. */
	void forgetBefore(int year) {
		if (done.removeIf(d -> Integer.parseInt(d.split("/")[1].split(":")[1]) < year - 1)) setDirty();
	}
}
