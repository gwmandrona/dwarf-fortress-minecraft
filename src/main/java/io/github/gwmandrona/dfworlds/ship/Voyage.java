package io.github.gwmandrona.dfworlds.ship;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.caravan.Road;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/** A trading ship on her way from one harbor to another and back. Far from every player she is only this. */
final class Voyage {
	private static final Codec<Integer> NUMBER = Codec.STRING.xmap(Integer::valueOf, String::valueOf);
	private static final Codec<Road> ROAD = Codec.INT.listOf().xmap(numbers -> {
		List<Road.Point> points = new ArrayList<>();
		for (int i = 0; i + 1 < numbers.size(); i += 2) points.add(new Road.Point(numbers.get(i), numbers.get(i + 1)));
		return new Road(points);
	}, road -> road.points().stream().flatMap(p -> List.of(p.x(), p.z()).stream()).toList());

	/**
	 * A player's promise to keep her safe.
	 *
	 * @param pay    silver for the whole way
	 * @param from   how far she had come by then
	 * @param sailed blocks for which the player was there
	 */
	record Contract(int pay, double from, double sailed, boolean fought) {
		private static final Codec<Contract> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("pay").forGetter(Contract::pay), Codec.DOUBLE.fieldOf("from").forGetter(Contract::from),
			Codec.DOUBLE.fieldOf("sailed").forGetter(Contract::sailed), Codec.BOOL.fieldOf("fought").forGetter(Contract::fought)).apply(i, Contract::new));
	}

	static final Codec<Voyage> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(v -> v.id),
		Codec.INT.fieldOf("home").forGetter(v -> v.home),
		Codec.INT.fieldOf("market").forGetter(v -> v.market),
		Codec.INT.fieldOf("civ").forGetter(v -> v.civ),
		Codec.STRING.xmap(ShipKind::valueOf, ShipKind::name).fieldOf("kind").forGetter(v -> v.kind),
		ROAD.fieldOf("way").forGetter(v -> v.way),
		Codec.DOUBLE.fieldOf("travelled").forGetter(v -> v.travelled),
		Codec.INT.fieldOf("rest").forGetter(v -> v.rest),
		Codec.BOOL.fieldOf("homeward").forGetter(v -> v.homeward),
		Codec.LONG.fieldOf("seed").forGetter(v -> v.seed),
		Codec.INT.fieldOf("sailors").forGetter(v -> v.sailors),
		Codec.DOUBLE.optionalFieldOf("raid", -1.0).forGetter(v -> v.raid),
		Codec.unboundedMap(NUMBER, Codec.INT).optionalFieldOf("sold", Map.of()).forGetter(v -> v.sold),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Contract.CODEC).optionalFieldOf("hired", Map.of()).forGetter(v -> v.hired)
	).apply(i, (id, home, market, civ, kind, way, travelled, rest, homeward, seed, sailors, raid, sold, hired) -> {
		Voyage v = new Voyage(id, home, market, civ, kind, way, seed);
		v.travelled = travelled;
		v.rest = rest;
		v.homeward = homeward;
		v.sailors = sailors;
		v.raid = raid;
		v.sold.putAll(sold);
		v.hired.putAll(hired);
		return v;
	}));

	final int id, home, market;
	/** The civilization that sent her. */
	final int civ;
	final ShipKind kind;
	/** From pier to pier. */
	Road way;
	double travelled;
	/** Ticks left in the harbor. */
	int rest;
	boolean homeward;
	/** Decides what she carries. */
	long seed;
	int sailors;
	/** Where pirates wait for her, or -1. Only if a player guards her. */
	double raid = -1;
	/** How often each of her offers was taken. */
	final Map<Integer, Integer> sold = new HashMap<>();
	final Map<UUID, Contract> hired = new LinkedHashMap<>();

	Voyage(int id, int home, int market, int civ, ShipKind kind, Road way, long seed) {
		this.id = id;
		this.home = home;
		this.market = market;
		this.civ = civ;
		this.kind = kind;
		this.way = way;
		this.seed = seed;
		sailors = kind.crew;
	}

	String name() { return ShipNames.of(id * 31L + home, false); }

	boolean isResting() { return rest > 0; }

	int from() { return homeward ? market : home; }

	int goal() { return homeward ? home : market; }

	double left() { return way.length() - travelled; }

	Road.Point position() { return way.at(travelled); }

	/** Silver for guarding her on the rest of her way, or on the next one. */
	int pay() { return (int) Math.clamp(12 + (isResting() ? way.length() : left()) / 55, 15, 140); }
}
