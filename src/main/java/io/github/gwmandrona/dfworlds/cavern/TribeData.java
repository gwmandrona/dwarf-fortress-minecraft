package io.github.gwmandrona.dfworlds.cavern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What became of each tribe that a player came near, saved with the level. Call {@link #setDirty()} after changing any of it. */
final class TribeData extends SavedData {
	/** What a tribe and one player are to each other. */
	static final class Tie {
		private static final Codec<Tie> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("trust").forGetter(t -> t.trust),
			Codec.BOOL.optionalFieldOf("met", false).forGetter(t -> t.met),
			Codec.BOOL.optionalFieldOf("quarrel", false).forGetter(t -> t.quarrel),
			Codec.LONG.optionalFieldOf("gift_day", -1L).forGetter(t -> t.giftDay),
			Codec.INT.optionalFieldOf("gifts", 0).forGetter(t -> t.gifts),
			Codec.LONG.optionalFieldOf("trade_day", -1L).forGetter(t -> t.tradeDay)
		).apply(i, Tie::new));

		int trust;
		/** True once the player has found their camp. */
		boolean met;
		/** True once the player has harmed them. */
		boolean quarrel;
		long giftDay;
		int gifts;
		long tradeDay;
		/** Game time until which they fight the player, whatever they think otherwise. Not saved. */
		long angryUntil;
		long hitAt = Long.MIN_VALUE / 2;

		Tie(int trust) {
			this(trust, false, false, -1, 0, -1);
		}

		private Tie(int trust, boolean met, boolean quarrel, long giftDay, int gifts, long tradeDay) {
			this.trust = trust;
			this.met = met;
			this.quarrel = quarrel;
			this.giftDay = giftDay;
			this.gifts = gifts;
			this.tradeDay = tradeDay;
		}
	}

	/** The beast that a tribe wants gone. */
	static final class Hunt {
		private static final Codec<Hunt> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("hunter").forGetter(h -> h.hunter),
			BlockPos.CODEC.fieldOf("lair").forGetter(h -> h.lair),
			Codec.BOOL.optionalFieldOf("awake", false).forGetter(h -> h.awake),
			Codec.BOOL.optionalFieldOf("done", false).forGetter(h -> h.done),
			Codec.BOOL.optionalFieldOf("paid", false).forGetter(h -> h.paid)
		).apply(i, Hunt::new));

		final UUID hunter;
		final BlockPos lair;
		boolean awake;
		boolean done;
		boolean paid;

		Hunt(UUID hunter, BlockPos lair) {
			this(hunter, lair, false, false, false);
		}

		private Hunt(UUID hunter, BlockPos lair, boolean awake, boolean done, boolean paid) {
			this.hunter = hunter;
			this.lair = lair;
			this.awake = awake;
			this.done = done;
			this.paid = paid;
		}
	}

	static final class Fate {
		private static final Codec<Fate> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("camp").forGetter(f -> f.camp),
			Codec.INT.fieldOf("alive").forGetter(f -> f.alive),
			Codec.LONG.optionalFieldOf("born", 0L).forGetter(f -> f.born),
			Codec.LONG.optionalFieldOf("stock_day", -1L).forGetter(f -> f.stockDay),
			Codec.INT.listOf().optionalFieldOf("sold", List.of()).forGetter(f -> f.sold),
			Hunt.CODEC.optionalFieldOf("hunt").forGetter(f -> Optional.ofNullable(f.hunt)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Tie.CODEC).optionalFieldOf("ties", Map.of()).forGetter(f -> f.ties)
		).apply(i, (camp, alive, born, stockDay, sold, hunt, ties) -> new Fate(camp, alive, born, stockDay, sold, hunt.orElse(null), ties)));

		/** False if something was in the way when they wanted to settle, so they never did. */
		final boolean camp;
		int alive;
		/** Game time when the last one joined. */
		long born;
		/** The day on which {@link #sold} counts. */
		long stockDay;
		/** How often each of their deals was made that day. */
		List<Integer> sold;
		Hunt hunt;
		final Map<UUID, Tie> ties;

		Fate(boolean camp, int alive, long born) {
			this(camp, alive, born, -1, List.of(), null, Map.of());
		}

		private Fate(boolean camp, int alive, long born, long stockDay, List<Integer> sold, Hunt hunt, Map<UUID, Tie> ties) {
			this.camp = camp;
			this.alive = alive;
			this.born = born;
			this.stockDay = stockDay;
			this.sold = new ArrayList<>(sold);
			this.hunt = hunt;
			this.ties = new HashMap<>(ties);
		}
	}

	private static final Codec<TribeData> CODEC = Codec.unboundedMap(Codec.STRING, Fate.CODEC).xmap(TribeData::new, data -> data.fates);

	private static final SavedDataType<TribeData> TYPE = new SavedDataType<>(CavernPlants.id("cavern_tribes"), () -> new TribeData(Map.of()), CODEC,
		DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** By {@link Tribe#key}. */
	private final Map<String, Fate> fates;

	private TribeData(Map<String, Fate> fates) {
		this.fates = new HashMap<>(fates);
	}

	static TribeData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Null for a tribe that no player has come near yet. */
	Fate fate(String key) {
		return fates.get(key);
	}

	void begin(String key, Fate fate) {
		fates.put(key, fate);
		setDirty();
	}

	/** No tribe knows this player any more, and none waits for them to hunt a beast. */
	void forget(UUID player) {
		for (Fate fate : fates.values()) {
			fate.ties.remove(player);
			if (fate.hunt != null && fate.hunt.hunter.equals(player)) {
				fate.hunt = null;
			}
		}
		setDirty();
	}

	void forget(String key) {
		fates.remove(key);
		setDirty();
	}
}
