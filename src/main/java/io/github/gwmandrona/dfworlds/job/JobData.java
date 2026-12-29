package io.github.gwmandrona.dfworlds.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The jobs of all players, and who hands out the work in each town. Saved with the level. */
final class JobData extends SavedData {
	private static final int MOST_REGULARS = 200;

	/** Everything about one player's work. Change it only through {@link JobData}. */
	static final class Worker {
		private static final Codec<Worker> CODEC = RecordCodecBuilder.create(i -> i.group(
			Post.CODEC.listOf().optionalFieldOf("posts", List.of()).forGetter(w -> w.posts),
			Codec.unboundedMap(Codec.STRING.xmap(Job::valueOf, Job::name), Codec.INT).optionalFieldOf("points", Map.of()).forGetter(w -> w.points),
			Codec.LONG.optionalFieldOf("day", 0L).forGetter(w -> w.day),
			Codec.STRING.listOf().optionalFieldOf("taken", List.of()).forGetter(w -> w.taken),
			Codec.INT.listOf().optionalFieldOf("regulars", List.of()).forGetter(w -> w.regulars)
		).apply(i, Worker::new));

		private final List<Post> posts;
		private final Map<Job, Integer> points = new EnumMap<>(Job.class);
		private long day;
		private final List<String> taken;
		private final List<Integer> regulars;

		private Worker(List<Post> posts, Map<Job, Integer> points, long day, List<String> taken, List<Integer> regulars) {
			this.posts = new ArrayList<>(posts);
			this.points.putAll(points);
			this.day = day;
			this.taken = new ArrayList<>(taken);
			this.regulars = new ArrayList<>(regulars);
		}

		List<Post> posts() {
			return List.copyOf(posts);
		}

		/** Nobody has the same job twice. */
		Optional<Post> post(Job job) {
			return posts.stream().filter(p -> p.job() == job).findFirst();
		}

		Optional<Post> post(Job job, int site) {
			return post(job).filter(p -> p.site() == site);
		}

		int points(Job job) {
			return points.getOrDefault(job, 0);
		}

		Rank rank(Job job) {
			return Rank.of(points(job));
		}

		Rank best() {
			return Rank.of(points.values().stream().mapToInt(p -> p).max().orElse(0));
		}

		int slots() {
			return Rank.slots(best());
		}

		/** True if they took this offer before, whatever became of it. */
		boolean took(String id) {
			return taken.contains(id);
		}

		/** True if this person was happy with what they served them in a tavern. */
		boolean knowsTasteOf(int figure) {
			return regulars.contains(figure);
		}
	}

	private static final Codec<JobData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(UUID::fromString, UUID::toString), Worker.CODEC).optionalFieldOf("workers", Map.of()).forGetter(d -> d.workers),
		Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("bosses", Map.of()).forGetter(d -> d.bosses)
	).apply(i, JobData::new));

	static final SavedDataType<JobData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "jobs"), JobData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Worker> workers;
	/** By town and job, such as "12 MINER". */
	private final Map<String, Integer> bosses;

	JobData() {
		this(Map.of(), Map.of());
	}

	private JobData(Map<UUID, Worker> workers, Map<String, Integer> bosses) {
		this.workers = new HashMap<>(workers);
		this.bosses = new HashMap<>(bosses);
	}

	static JobData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	static Codec<JobData> codec() {
		return CODEC;
	}

	Map<UUID, Worker> all() {
		return workers;
	}

	Worker worker(UUID player) {
		return workers.computeIfAbsent(player, id -> new Worker(List.of(), Map.of(), 0, List.of(), List.of()));
	}

	/** Adds a job, or changes what is known about it. */
	void put(UUID player, Post post) {
		List<Post> posts = worker(player).posts;
		int at = posts.indexOf(worker(player).post(post.job()).orElse(null));
		if (at < 0) {
			posts.add(post);
		} else {
			posts.set(at, post);
		}
		setDirty();
	}

	void remove(UUID player, Job job) {
		if (worker(player).posts.removeIf(p -> p.job() == job)) {
			setDirty();
		}
	}

	/** Gives the new number. */
	int earn(UUID player, Job job, int points) {
		setDirty();
		return worker(player).points.merge(job, points, Integer::sum);
	}

	/** Offers are for one day, so older ones can be forgotten. */
	void took(UUID player, String id, long day) {
		Worker worker = worker(player);
		if (worker.day != day) {
			worker.day = day;
			worker.taken.clear();
		}
		worker.taken.add(id);
		setDirty();
	}

	void served(UUID player, int figure) {
		List<Integer> regulars = worker(player).regulars;
		if (!regulars.contains(figure)) {
			regulars.add(figure);
			if (regulars.size() > MOST_REGULARS) {
				regulars.removeFirst();
			}
			setDirty();
		}
	}

	/** The figure who hands out this work, or -1 if nobody was chosen yet. */
	int boss(int site, Job job) {
		return bosses.getOrDefault(site + " " + job.name(), -1);
	}

	void setBoss(int site, Job job, int figure) {
		bosses.put(site + " " + job.name(), figure);
		setDirty();
	}

	/** Whoever comes after them never worked anywhere. */
	void forget(UUID player) {
		if (workers.remove(player) != null) {
			setDirty();
		}
	}
}
