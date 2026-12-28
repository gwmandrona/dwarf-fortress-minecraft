package io.github.gwmandrona.dfworlds.civic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What players owe to rulers and courts, and what taverns remember. Saved with the level. */
public final class CivicData extends SavedData {
	/**
	 * One player's affairs. Change the sets and maps in place, then call {@link #setDirty()}.
	 *
	 * @param dockets  by the id of the civilization
	 * @param promised keys of demands
	 * @param tales    by the id of the town, the day of the last tale told there
	 * @param rounds   by the id of the town, the day of the last round that was thanked for
	 */
	record Affairs(Map<Integer, Docket> dockets, Set<String> promised, Map<Integer, Long> tales, Map<Integer, Long> rounds) {
		private static final Codec<Affairs> CODEC = RecordCodecBuilder.create(i -> i.group(
			byId(DOCKET).optionalFieldOf("dockets", Map.of()).forGetter(Affairs::dockets),
			KEYS.optionalFieldOf("promised", Set.of()).forGetter(Affairs::promised),
			byId(Codec.LONG).optionalFieldOf("tales", Map.of()).forGetter(Affairs::tales),
			byId(Codec.LONG).optionalFieldOf("rounds", Map.of()).forGetter(Affairs::rounds)
		).apply(i, Affairs::new));

		Affairs {
			dockets = new HashMap<>(dockets);
			promised = new LinkedHashSet<>(promised);
			tales = new HashMap<>(tales);
			rounds = new HashMap<>(rounds);
		}

		Docket docket(int civ) {
			return dockets.getOrDefault(civ, Docket.CLEAN);
		}
	}

	private static final Codec<Docket.Charge> CHARGE = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Reputation.Deed::valueOf, Reputation.Deed::name).fieldOf("deed").forGetter(Docket.Charge::deed),
		Codec.INT.optionalFieldOf("site", -1).forGetter(Docket.Charge::siteId),
		Codec.LONG.fieldOf("day").forGetter(Docket.Charge::day)
	).apply(i, Docket.Charge::new));
	private static final Codec<Docket> DOCKET = RecordCodecBuilder.create(i -> i.group(
		CHARGE.listOf().fieldOf("charges").forGetter(Docket::charges),
		Codec.STRING.xmap(Docket.Plea::valueOf, Docket.Plea::name).optionalFieldOf("plea", Docket.Plea.NONE).forGetter(Docket::plea)
	).apply(i, Docket::new));
	private static final Codec<Set<String>> KEYS = Codec.STRING.listOf().xmap(LinkedHashSet::new, List::copyOf);

	static final Codec<CivicData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Affairs.CODEC).optionalFieldOf("players", Map.of()).forGetter(d -> d.players),
		KEYS.optionalFieldOf("settled", Set.of()).forGetter(d -> d.settled),
		byId(Codec.LONG).optionalFieldOf("hired", Map.of()).forGetter(d -> d.hired),
		byId(Codec.LONG).optionalFieldOf("bankers", Map.of()).forGetter(d -> d.bankers),
		byId(Codec.LONG).optionalFieldOf("traders", Map.of()).forGetter(d -> d.traders)
	).apply(i, CivicData::new));

	static final SavedDataType<CivicData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "civic"), CivicData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Affairs> players;
	/** Demands that need no more: met, or their scapegoat spared, or a plea for them refused. */
	private final Set<String> settled;
	/** By the id of the town, the day its performer came. */
	private final Map<Integer, Long> hired;
	/** The same for its banker. */
	private final Map<Integer, Long> bankers;
	/** By {@link Traders#key}, the day that each trader came. */
	private final Map<Integer, Long> traders;

	CivicData() {
		this(Map.of(), Set.of(), Map.of(), Map.of(), Map.of());
	}

	private CivicData(Map<UUID, Affairs> players, Set<String> settled, Map<Integer, Long> hired, Map<Integer, Long> bankers, Map<Integer, Long> traders) {
		this.players = new HashMap<>(players);
		this.settled = new LinkedHashSet<>(settled);
		this.hired = new HashMap<>(hired);
		this.bankers = new HashMap<>(bankers);
		this.traders = new HashMap<>(traders);
	}

	private static <T> Codec<Map<Integer, T>> byId(Codec<T> value) {
		return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), value);
	}

	static CivicData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	static Affairs of(ServerPlayer player) {
		return of(player.level()).affairs(player.getUUID());
	}

	Affairs affairs(UUID player) {
		return players.computeIfAbsent(player, id -> new Affairs(Map.of(), Set.of(), Map.of(), Map.of()));
	}

	/** Every demand that some player has promised to meet. */
	Set<String> promised() {
		Set<String> all = new LinkedHashSet<>();
		players.values().forEach(affairs -> all.addAll(affairs.promised()));
		return all;
	}

	boolean isMet(Demand demand) {
		return settled.contains(demand.key());
	}

	void meet(Demand demand) {
		settled.add(demand.key());
		setDirty();
	}

	boolean isRefused(Demand demand) {
		return settled.contains(demand.key() + " refused");
	}

	void refuse(Demand demand) {
		settled.add(demand.key() + " refused");
		setDirty();
	}

	/** The day this town's performer came, or null. */
	Long hired(int site) {
		return hired.get(site);
	}

	void hire(int site, long day) {
		hired.put(site, day);
		setDirty();
	}

	/** The day this town's banker came, or null. */
	Long bankerCame(int site) {
		return bankers.get(site);
	}

	void bankerComes(int site, long day) {
		bankers.put(site, day);
		setDirty();
	}

	/** The day this trader came, or null. */
	Long traderCame(int key) {
		return traders.get(key);
	}

	void traderComes(int key, long day) {
		traders.put(key, day);
		setDirty();
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerLevel land, ServerPlayer player) {
		CivicData data = of(land);
		if (data.players.remove(player.getUUID()) != null) {
			data.setDirty();
		}
	}
}
