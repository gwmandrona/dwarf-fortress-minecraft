package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.HashSet;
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

/** What players found and did in dungeons. */
final class DelvingData extends SavedData {
	/** One dungeon. */
	static final class State {
		private static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.listOf().optionalFieldOf("done", List.of()).forGetter(s -> List.copyOf(s.done)),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("raiders", List.of()).forGetter(s -> List.copyOf(s.raiders)),
			Codec.BOOL.optionalFieldOf("solved", false).forGetter(s -> s.solved),
			Codec.BOOL.optionalFieldOf("slain", false).forGetter(s -> s.slain),
			Codec.BOOL.optionalFieldOf("opened", false).forGetter(s -> s.opened),
			Codec.INT.optionalFieldOf("lord", -1).forGetter(s -> s.lord),
			Codec.INT.optionalFieldOf("again", 0).forGetter(s -> s.again),
			Codec.STRING.optionalFieldOf("by", "").forGetter(s -> s.by),
			Codec.INT.optionalFieldOf("year", -1).forGetter(s -> s.year)
		).apply(i, State::new));

		/** Places, as numbers, where the game has put what belongs there. */
		final Set<Long> done;
		/** Players who were inside while somebody still kept watch. */
		final Set<UUID> raiders;
		/** The gate of the riddle is open. */
		boolean solved;
		/** The master is dead who does not live in history. */
		boolean slain;
		/** The hoard has been filled, and can be taken. */
		boolean opened;
		/** The figure who lived here when a player last came, or -1. */
		int lord;
		/** How often somebody new moved in after it was opened. */
		int again;
		/** Who put an end to it, and when. */
		String by;
		int year;

		private State() { this(List.of(), List.of(), false, false, false, -1, 0, "", -1); }

		private State(List<Long> done, List<UUID> raiders, boolean solved, boolean slain, boolean opened, int lord, int again, String by, int year) {
			this.done = new HashSet<>(done);
			this.raiders = new HashSet<>(raiders);
			this.solved = solved;
			this.slain = slain;
			this.opened = opened;
			this.lord = lord;
			this.again = again;
			this.by = by;
			this.year = year;
		}
	}

	private static final Codec<DelvingData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), State.CODEC).optionalFieldOf("dungeons", Map.of()).forGetter(d -> d.states)
	).apply(i, DelvingData::new));

	static final SavedDataType<DelvingData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "dungeons"), DelvingData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, State> states;

	private DelvingData() { this(Map.of()); }

	private DelvingData(Map<Integer, State> states) { this.states = new HashMap<>(states); }

	static DelvingData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	State of(int site) { return states.computeIfAbsent(site, id -> new State()); }

	/** For tests that use the same place again. */
	void forget(int site) {
		states.remove(site);
		setDirty();
	}
}
