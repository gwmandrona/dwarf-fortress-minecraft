package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.fortress.Deal;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Rank;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The places that players founded or brought back, and what each settler there does. Saved with the level. */
final class FortData extends SavedData {
	/** Someone who lives in a fortress. */
	static final class Settler {
		private static final Codec<Settler> CODEC = RecordCodecBuilder.create(i -> i.group(
			job("job").forGetter(s -> s.job),
			Codec.unboundedMap(Codec.STRING.xmap(Settler::jobNamed, Job::name), Codec.INT).optionalFieldOf("practice", Map.of()).forGetter(s -> s.practice),
			Codec.STRING.optionalFieldOf("note", "").forGetter(s -> s.note),
			Codec.BOOL.optionalFieldOf("stuck", false).forGetter(s -> s.stuck),
			Codec.LONG.optionalFieldOf("rests_until", 0L).forGetter(s -> s.restsUntil)
		).apply(i, Settler::new));

		Job job;
		/** Shifts of each job in which they got something done. */
		final Map<Job, Integer> practice = new EnumMap<>(Job.class);
		/** What they got done last, or what keeps them from it if they are {@link #stuck}. */
		String note;
		boolean stuck;
		/** Until the fortress's clock says this, they do no work. */
		long restsUntil;

		Settler(Job job) {
			this(job, Map.of(), "", false, 0);
		}

		private Settler(Job job, Map<Job, Integer> practice, String note, boolean stuck, long restsUntil) {
			this.job = job;
			this.practice.putAll(practice);
			this.note = note;
			this.stuck = stuck;
			this.restsUntil = restsUntil;
		}

		private static com.mojang.serialization.MapCodec<Job> job(String field) {
			return Codec.STRING.xmap(Settler::jobNamed, Job::name).optionalFieldOf(field, Job.NONE);
		}

		private static Job jobNamed(String name) {
			for (Job job : Job.values()) {
				if (job.name().equals(name)) return job;
			}
			return Job.NONE;
		}

		void did(String what) {
			note = what;
			stuck = false;
		}

		void fails(String why) {
			note = why;
			stuck = true;
		}
	}

	/**
	 * Something that the settlers are to dig or build.
	 *
	 * @param id tells it from the others of the same fortress
	 */
	record Order(int id, Plan plan) {
		private static final Codec<Spot> SPOT = BlockPos.CODEC.xmap(Groundwork::spotOf, Groundwork::posOf);
		private static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Order::id),
			FortData.named(PlanKind.class).fieldOf("kind").forGetter(o -> o.plan.kind()),
			SPOT.fieldOf("low").forGetter(o -> o.plan.low()),
			SPOT.fieldOf("high").forGetter(o -> o.plan.high()),
			FortData.named(Side.class).fieldOf("way").forGetter(o -> o.plan.way()),
			Codec.STRING.optionalFieldOf("material", "").forGetter(o -> o.plan.material())
		).apply(i, (id, kind, low, high, way, material) -> new Order(id, new Plan(kind, low, high, way, material))));
	}

	private static <E extends Enum<E>> Codec<E> named(Class<E> type) {
		return Codec.STRING.comapFlatMap(name -> {
			try {
				return DataResult.success(Enum.valueOf(type, name));
			} catch (IllegalArgumentException e) {
				return DataResult.error(() -> "Unknown: " + name);
			}
		}, E::name);
	}

	/**
	 * A deal with the traders of one people.
	 *
	 * @param served the last caravan that it was settled with, or that left without the goods, or -1
	 * @param missed visits in a row without the goods, or -1 if they have never come for them
	 */
	record Agreement(int id, int civ, Deal deal, int served, int missed) {
		private static final Codec<Agreement> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Agreement::id),
			Codec.INT.fieldOf("civ").forGetter(Agreement::civ),
			Codec.STRING.fieldOf("given").forGetter(a -> a.deal.given()),
			Codec.INT.fieldOf("given_count").forGetter(a -> a.deal.givenCount()),
			Codec.STRING.fieldOf("gotten").forGetter(a -> a.deal.gotten()),
			Codec.INT.fieldOf("gotten_count").forGetter(a -> a.deal.gottenCount()),
			Codec.INT.optionalFieldOf("served", -1).forGetter(Agreement::served),
			Codec.INT.optionalFieldOf("missed", -1).forGetter(Agreement::missed)
		).apply(i, (id, civ, given, givenCount, gotten, gottenCount, served, missed) -> new Agreement(id, civ, new Deal(given, givenCount, gotten, gottenCount), served, missed)));

		Agreement after(int caravan, int missed) { return new Agreement(id, civ, deal, caravan, missed); }
	}

	/** Someone of rank who has moved in. */
	static final class Noble {
		private static final Codec<Noble> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("figure").forGetter(n -> n.figure),
			FortData.named(Rank.class).fieldOf("rank").forGetter(n -> n.rank),
			Codec.STRING.optionalFieldOf("wish", "").forGetter(n -> n.wish),
			Codec.STRING.optionalFieldOf("last", "").forGetter(n -> n.last),
			Codec.INT.optionalFieldOf("unmet", 0).forGetter(n -> n.unmet)
		).apply(i, (figure, rank, wish, last, unmet) -> {
			Noble noble = new Noble(figure, rank);
			noble.wish = wish;
			noble.last = last;
			noble.unmet = unmet;
			return noble;
		}));

		final int figure;
		Rank rank;
		/** The key of the {@link io.github.gwmandrona.dfworlds.civic.Demand} they wait for, or empty, and of the last one they had. */
		String wish = "", last = "";
		/** Demands in a row that nobody met. */
		int unmet;

		Noble(int figure, Rank rank) {
			this.figure = figure;
			this.rank = rank;
		}
	}

	/** One player's fortress. */
	static final class Fort {
		private static final Codec<Fort> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("site").forGetter(f -> f.site),
			UUIDUtil.STRING_CODEC.optionalFieldOf("overseer").forGetter(f -> Optional.ofNullable(f.overseer)),
			BlockPos.CODEC.fieldOf("bell").forGetter(f -> f.bell),
			Codec.LONG.optionalFieldOf("clock", 0L).forGetter(f -> f.clock),
			Codec.INT.optionalFieldOf("hungry_days", 0).forGetter(f -> f.hungryDays),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Settler.CODEC).optionalFieldOf("settlers", Map.of()).forGetter(f -> f.settlers),
			Order.CODEC.listOf().optionalFieldOf("orders", List.of()).forGetter(f -> f.orders),
			Agreement.CODEC.listOf().optionalFieldOf("deals", List.of()).forGetter(f -> f.deals),
			Noble.CODEC.optionalFieldOf("noble").forGetter(f -> Optional.ofNullable(f.noble)),
			Codec.LONG.optionalFieldOf("noble_not_before", 0L).forGetter(f -> f.nobleNotBefore)
		).apply(i, (site, overseer, bell, clock, hungryDays, settlers, orders, deals, noble, nobleNotBefore) -> {
			Fort fort = new Fort(site, overseer.orElse(null), bell);
			fort.clock = clock;
			fort.hungryDays = hungryDays;
			fort.settlers.putAll(settlers);
			fort.orders.addAll(orders);
			fort.deals.addAll(deals);
			fort.noble = noble.orElse(null);
			fort.nobleNotBefore = nobleNotBefore;
			return fort;
		}));

		final int site;
		/** Whoever gives out the work. Null in saves where only their name is known, until they come back. */
		UUID overseer;
		/** The middle of the place, where settlers and enemies go. */
		final BlockPos bell;
		/** Ticks that a player has spent here. Nothing happens in a fortress while nobody is there. */
		long clock;
		/** Days in a row without enough to eat. */
		int hungryDays;
		/** By the id of their historical figure. */
		final Map<Integer, Settler> settlers = new LinkedHashMap<>();
		/** What there is to dig and build, the most urgent first. */
		final List<Order> orders = new ArrayList<>();
		final List<Agreement> deals = new ArrayList<>();
		/** Null if none lives here. */
		Noble noble;
		/** The day of this place before which no noble comes. */
		long nobleNotBefore;
		/** True while history is asked for one. */
		boolean awaitsNoble;

		Fort(int site, UUID overseer, BlockPos bell) {
			this.site = site;
			this.overseer = overseer;
			this.bell = bell.immutable();
		}
	}

	static final Codec<FortData> CODEC = Fort.CODEC.listOf().optionalFieldOf("forts", List.of()).codec()
		.xmap(FortData::new, data -> List.copyOf(data.forts.values()));
	static final SavedDataType<FortData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "fortresses"), FortData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, Fort> forts = new LinkedHashMap<>();

	FortData() {
	}

	private FortData(List<Fort> saved) {
		saved.forEach(fort -> forts.put(fort.site, fort));
	}

	static FortData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Call {@link #setDirty()} after changing one. */
	Collection<Fort> all() {
		return Collections.unmodifiableCollection(forts.values());
	}

	Optional<Fort> at(int site) {
		return Optional.ofNullable(forts.get(site));
	}

	void add(Fort fort) {
		forts.put(fort.site, fort);
		setDirty();
	}
}
