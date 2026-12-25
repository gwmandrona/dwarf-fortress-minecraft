package io.github.gwmandrona.dfworlds.society;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * What townspeople went through while the game was played, saved with the level. Only what differs from the start is
 * here: ties from the export and feelings about recent history are worked out again each time.
 */
final class SocietyData extends SavedData {
	/** One person's days. */
	static final class Life {
		static final Codec<Life> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(Codec.STRING.xmap(Need::valueOf, Need::name), Codec.LONG).optionalFieldOf("met", Map.of()).forGetter(l -> l.met),
			THOUGHT.listOf().optionalFieldOf("thoughts", List.of()).forGetter(l -> l.thoughts),
			Codec.LONG.optionalFieldOf("seen", 0L).forGetter(l -> l.seen)
		).apply(i, Life::new));

		/** The game time at which each need was last met. */
		final Map<Need, Long> met;
		final List<Thought> thoughts;
		/** Up to when the needs were counted. Nobody goes short of anything while no player is there to see it. */
		long seen;

		Life(Map<Need, Long> met, List<Thought> thoughts, long seen) {
			this.met = new EnumMap<>(Need.class);
			this.met.putAll(met);
			this.thoughts = new ArrayList<>(thoughts);
			this.seen = seen;
		}
	}

	private static final Codec<Thought> THOUGHT = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("key").forGetter(Thought::key),
		Codec.STRING.fieldOf("words").forGetter(Thought::words),
		Codec.INT.fieldOf("strength").forGetter(Thought::strength),
		Codec.LONG.fieldOf("until").forGetter(Thought::until)
	).apply(i, Thought::new));

	private static final Codec<Regard> REGARD = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("score").forGetter(Regard::score),
		Codec.LONG.optionalFieldOf("talked", -1L).forGetter(Regard::talkedOn),
		Codec.LONG.optionalFieldOf("gift", -1L).forGetter(Regard::giftOn),
		Codec.BOOL.optionalFieldOf("told_ties", false).forGetter(Regard::toldTies),
		Codec.BOOL.optionalFieldOf("told_taste", false).forGetter(Regard::toldTaste),
		Codec.STRING.listOf().optionalFieldOf("memories", List.of()).forGetter(Regard::memories)
	).apply(i, Regard::new));

	static final Codec<SocietyData> CODEC = RecordCodecBuilder.create(i -> i.group(
		byId(Life.CODEC).optionalFieldOf("lives", Map.of()).forGetter(d -> d.lives),
		Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("bonds", Map.of()).forGetter(d -> d.bonds),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, byId(REGARD)).optionalFieldOf("regards", Map.of()).forGetter(d -> d.regards)
	).apply(i, SocietyData::new));

	static final SavedDataType<SocietyData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "society"), SocietyData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, Life> lives;
	/** What happened between two people, added to what they were to each other before. */
	private final Map<String, Integer> bonds;
	private final Map<UUID, Map<Integer, Regard>> regards;
	private final Map<String, Long> metOn = new HashMap<>();

	SocietyData() {
		this(Map.of(), Map.of(), Map.of());
	}

	private SocietyData(Map<Integer, Life> lives, Map<String, Integer> bonds, Map<UUID, Map<Integer, Regard>> regards) {
		this.lives = new HashMap<>(lives);
		this.bonds = new HashMap<>(bonds);
		this.regards = new HashMap<>();
		regards.forEach((player, known) -> this.regards.put(player, new LinkedHashMap<>(known)));
	}

	private static <T> Codec<Map<Integer, T>> byId(Codec<T> value) {
		return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), value);
	}

	static SocietyData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Someone's days up to now. Needs do not grow in the time since they were last {@link #watch watched}. */
	Life life(int figure, long now) {
		Life life = lives.computeIfAbsent(figure, id -> {
			// People are in the middle of their lives when a player first meets them, each at another point.
			Map<Need, Long> met = new EnumMap<>(Need.class);
			for (Need need : Need.values()) met.put(need, now - need.ticksTo(Math.floorMod(id * 31 + need.ordinal() * 37, Need.PRESSING)));
			return new Life(met, List.of(), now);
		});
		long away = now - life.seen;
		if (away != 0) {
			life.met.replaceAll((need, at) -> at + away);
			life.seen = now;
			setDirty();
		}
		life.thoughts.removeIf(t -> t.until() < now);
		return life;
	}

	/** Lets this many ticks count towards what someone needs. */
	void watch(int figure, long now, int ticks) {
		life(figure, now).met.replaceAll((need, at) -> at - ticks);
		setDirty();
	}

	int change(int a, int b) { return bonds.getOrDefault(key(a, b), 0); }

	/** True for the first meeting of these two on this day. Not saved, which costs at most one more meeting. */
	boolean meetToday(int a, int b, long day) {
		Long before = metOn.put(key(a, b), day);
		return before == null || before != day;
	}

	void setChange(int a, int b, int change) {
		bonds.put(key(a, b), change);
		setDirty();
	}

	private static String key(int a, int b) { return Math.min(a, b) + "-" + Math.max(a, b); }

	/** Everyone this player has met, in the order they met. */
	Map<Integer, Regard> regards(UUID player) { return regards.getOrDefault(player, Map.of()); }

	void setRegard(UUID player, int figure, Regard regard) {
		regards.computeIfAbsent(player, k -> new LinkedHashMap<>()).put(figure, regard);
		setDirty();
	}

	void forget(UUID player) {
		if (regards.remove(player) != null) {
			setDirty();
		}
	}
}
