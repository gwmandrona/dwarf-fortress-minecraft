package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.caravan.Holdup;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.travel.Peril;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Every caravan on the roads, and the goods that robbers took from others. Saved with the level. */
final class CaravanData extends SavedData {
	private static final Codec<Integer> NUMBER = Codec.STRING.xmap(Integer::valueOf, String::valueOf);

	/**
	 * A player's promise to guard a caravan until it gets where it is going now.
	 *
	 * @param pay    emeralds for walking along the whole way
	 * @param from   how far the caravan had come when the promise was made
	 * @param walked blocks of the way that the player was there for
	 * @param fought true if they helped in a fight
	 */
	record Contract(int pay, double from, double walked, boolean fought) {
		private static final Codec<Contract> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("pay").forGetter(Contract::pay),
			Codec.DOUBLE.fieldOf("from").forGetter(Contract::from),
			Codec.DOUBLE.fieldOf("walked").forGetter(Contract::walked),
			Codec.BOOL.optionalFieldOf("fought", false).forGetter(Contract::fought)
		).apply(i, Contract::new));

		Contract walking(double blocks) { return new Contract(pay, from, walked + blocks, fought); }
		Contract fighting() { return new Contract(pay, from, walked, true); }
	}

	static final class Caravan {
		private static final Codec<Holdup> HOLDUP = RecordCodecBuilder.create(i -> i.group(
			Codec.DOUBLE.fieldOf("at").forGetter(Holdup::at),
			Codec.STRING.xmap(Peril.Kind::valueOf, Peril.Kind::name).fieldOf("kind").forGetter(Holdup::kind),
			Codec.INT.fieldOf("who").forGetter(Holdup::who),
			Codec.INT.fieldOf("site").forGetter(Holdup::site)
		).apply(i, Holdup::new));
		private static final Codec<Road> ROAD = Codec.INT.listOf().xmap(numbers -> {
			List<Road.Point> points = new ArrayList<>();
			for (int i = 0; i + 1 < numbers.size(); i += 2) points.add(new Road.Point(numbers.get(i), numbers.get(i + 1)));
			return new Road(points);
		}, road -> road.points().stream().flatMap(p -> List.of(p.x(), p.z()).stream()).toList());
		private static final Codec<Caravan> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(c -> c.id),
			Codec.INT.fieldOf("home").forGetter(c -> c.home),
			Codec.INT.fieldOf("market").forGetter(c -> c.market),
			Codec.INT.fieldOf("civ").forGetter(c -> c.civ),
			Codec.INT.optionalFieldOf("trader", -1).forGetter(c -> c.trader),
			Codec.INT.fieldOf("guards").forGetter(c -> c.guards),
			Codec.INT.fieldOf("animals").forGetter(c -> c.animals),
			ROAD.fieldOf("way").forGetter(c -> c.way),
			Codec.DOUBLE.fieldOf("travelled").forGetter(c -> c.travelled),
			Codec.INT.optionalFieldOf("rest", 0).forGetter(c -> c.rest),
			Codec.BOOL.optionalFieldOf("homeward", false).forGetter(c -> c.homeward),
			Codec.LONG.fieldOf("seed").forGetter(c -> c.seed),
			Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("sold", Map.of()).forGetter(c -> c.sold),
			HOLDUP.optionalFieldOf("holdup").forGetter(c -> Optional.ofNullable(c.holdup)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Contract.CODEC).optionalFieldOf("hired", Map.of()).forGetter(c -> c.hired),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("known", Map.of()).forGetter(c -> c.known)
		).apply(i, (id, home, market, civ, trader, guards, animals, way, travelled, rest, homeward, seed, sold, holdup, hired, known) -> {
			Caravan c = new Caravan(id, home, market, civ, trader, way, seed);
			c.guards = guards;
			c.animals = animals;
			c.travelled = travelled;
			c.rest = rest;
			c.homeward = homeward;
			c.sold.putAll(sold);
			c.holdup = holdup.orElse(null);
			c.hired.putAll(hired);
			c.known.putAll(known);
			return c;
		}));

		final int id, home, market;
		/** The civilization that sent it. */
		final int civ;
		/** The townsperson who leads it, or -1 for someone without a name. */
		final int trader;
		int guards, animals;
		/** From where it set out last to where it is going now. */
		Road way;
		double travelled;
		/** Ticks left to stay where it is. On the road, this is 0. */
		int rest;
		boolean homeward;
		/** Decides what it carries. */
		long seed;
		/** How often each of its offers was taken. */
		final Map<Integer, Integer> sold = new HashMap<>();
		/** Null if nothing waits for it on this way. */
		Holdup holdup;
		final Map<UUID, Contract> hired = new LinkedHashMap<>();
		/** Players who were told about it, with the id of the map marker they got. */
		final Map<UUID, Integer> known = new LinkedHashMap<>();

		Caravan(int id, int home, int market, int civ, int trader, Road way, long seed) {
			this.id = id;
			this.home = home;
			this.market = market;
			this.civ = civ;
			this.trader = trader;
			this.way = way;
			this.seed = seed;
		}

		boolean isResting() { return rest > 0; }
		/** Where it set out from last. */
		int from() { return homeward ? market : home; }
		/** Where it is going, or where it is while it rests. */
		int goal() { return homeward ? home : market; }
		double left() { return way.length() - travelled; }
		Road.Point position() { return way.at(travelled); }
	}

	/** Goods that lie in a robbers' camp, or will once someone looks. */
	record Loot(int camp, String item, int count) {
		private static final Codec<Loot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("camp").forGetter(Loot::camp),
			Codec.STRING.fieldOf("item").forGetter(Loot::item),
			Codec.INT.fieldOf("count").forGetter(Loot::count)
		).apply(i, Loot::new));
	}

	static final Codec<CaravanData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Caravan.CODEC.listOf().optionalFieldOf("caravans", List.of()).forGetter(d -> d.caravans),
		Loot.CODEC.listOf().optionalFieldOf("loot", List.of()).forGetter(d -> d.loot),
		Codec.unboundedMap(NUMBER, Codec.LONG).optionalFieldOf("visits", Map.of()).forGetter(d -> d.visits),
		Codec.INT.optionalFieldOf("next", 0).forGetter(d -> d.next)
	).apply(i, CaravanData::new));
	static final SavedDataType<CaravanData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "caravans"), CaravanData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Call {@link #setDirty()} after changing any of these. */
	final List<Caravan> caravans;
	final List<Loot> loot;
	/** When a caravan last set out for a player's own place. */
	final Map<Integer, Long> visits;
	private int next;

	CaravanData() {
		this(List.of(), List.of(), Map.of(), 0);
	}

	private CaravanData(List<Caravan> caravans, List<Loot> loot, Map<Integer, Long> visits, int next) {
		this.caravans = new ArrayList<>(caravans);
		this.loot = new ArrayList<>(loot);
		this.visits = new HashMap<>(visits);
		this.next = next;
	}

	static CaravanData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	int nextId() { return next++; }
}
