package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.fortress.Job;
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
			Codec.BOOL.optionalFieldOf("stuck", false).forGetter(s -> s.stuck)
		).apply(i, Settler::new));

		Job job;
		/** Shifts of each job in which they got something done. */
		final Map<Job, Integer> practice = new EnumMap<>(Job.class);
		/** What they got done last, or what keeps them from it if they are {@link #stuck}. */
		String note;
		boolean stuck;

		Settler(Job job) {
			this(job, Map.of(), "", false);
		}

		private Settler(Job job, Map<Job, Integer> practice, String note, boolean stuck) {
			this.job = job;
			this.practice.putAll(practice);
			this.note = note;
			this.stuck = stuck;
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

	/** One player's fortress. */
	static final class Fort {
		private static final Codec<Fort> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("site").forGetter(f -> f.site),
			UUIDUtil.STRING_CODEC.optionalFieldOf("overseer").forGetter(f -> Optional.ofNullable(f.overseer)),
			BlockPos.CODEC.fieldOf("bell").forGetter(f -> f.bell),
			Codec.LONG.optionalFieldOf("clock", 0L).forGetter(f -> f.clock),
			Codec.INT.optionalFieldOf("hungry_days", 0).forGetter(f -> f.hungryDays),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Settler.CODEC).optionalFieldOf("settlers", Map.of()).forGetter(f -> f.settlers)
		).apply(i, (site, overseer, bell, clock, hungryDays, settlers) -> {
			Fort fort = new Fort(site, overseer.orElse(null), bell);
			fort.clock = clock;
			fort.hungryDays = hungryDays;
			fort.settlers.putAll(settlers);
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
