package io.github.gwmandrona.dfworlds.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.faith.Faith;
import java.util.*;
import java.util.function.Function;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who is in which guild, what they have to do there and have learned, and which towns talk about a thief. */
public final class GuildData extends SavedData {
	/** Offers that were taken before are kept in mind, but not forever. */
	private static final int REMEMBERED = 60;

	/** A name that this version does not know any more is left out, so that it can not spoil a save. */
	private static <E extends Enum<E>> Codec<List<E>> names(E[] values) {
		return Codec.STRING.listOf().xmap(all -> all.stream().map(n -> find(values, n)).filter(Objects::nonNull).toList(), all -> all.stream().map(E::name).toList());
	}

	private static <E extends Enum<E>> E find(E[] values, String name) { return Arrays.stream(values).filter(v -> v.name().equals(name)).findFirst().orElse(null); }

	private static final Codec<GuildTask> TASK = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("id").forGetter(GuildTask::id), Codec.STRING.xmap(GuildTask.Kind::valueOf, GuildTask.Kind::name).fieldOf("kind").forGetter(GuildTask::kind),
		Codec.INT.fieldOf("guild").forGetter(GuildTask::guild), Codec.INT.fieldOf("site").forGetter(GuildTask::site), Codec.STRING.optionalFieldOf("what", "").forGetter(GuildTask::what),
		Codec.INT.optionalFieldOf("count", 1).forGetter(GuildTask::count), Codec.INT.optionalFieldOf("target", -1).forGetter(GuildTask::target), Codec.INT.optionalFieldOf("pay", 0).forGetter(GuildTask::pay),
		Codec.INT.optionalFieldOf("honor", 0).forGetter(GuildTask::honor),
		Codec.STRING.optionalFieldOf("rank").forGetter(t -> Optional.ofNullable(t.rank()).map(GuildRank::name))
	).apply(i, (id, kind, guild, site, what, count, target, pay, honor, rank) -> new GuildTask(id, kind, guild, site, what, count, target, pay, honor, rank.map(r -> find(GuildRank.values(), r)).orElse(null))));

	/** @param rank null as long as they have not proved themselves */
	public record Place(int guild, GuildRank rank, int honor) {
		private static final Codec<Place> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("guild").forGetter(Place::guild),
			Codec.STRING.optionalFieldOf("rank").forGetter(p -> Optional.ofNullable(p.rank).map(GuildRank::name)), Codec.INT.optionalFieldOf("honor", 0).forGetter(Place::honor)
		).apply(i, (guild, rank, honor) -> new Place(guild, rank.map(r -> find(GuildRank.values(), r)).orElse(null), honor)));

		boolean isMember() { return rank != null; }
	}

	/** Such as what a town thinks, and since when. */
	private record Dated(int amount, long day) {
		private static final Codec<Dated> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("amount").forGetter(Dated::amount), Codec.LONG.fieldOf("day").forGetter(Dated::day)).apply(i, Dated::new));
	}

	private static Codec<Map<Integer, Dated>> dated() { return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Dated.CODEC); }

	/** What one player has to do with guilds. */
	public static final class Member {
		private static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
			Place.CODEC.listOf().optionalFieldOf("places", List.of()).forGetter(m -> m.places), TASK.listOf().optionalFieldOf("tasks", List.of()).forGetter(m -> m.tasks),
			Codec.STRING.listOf().optionalFieldOf("taken", List.of()).forGetter(m -> m.taken), names(Secret.values()).optionalFieldOf("secrets", List.of()).forGetter(m -> List.copyOf(m.secrets)),
			dated().optionalFieldOf("votes", Map.of()).forGetter(m -> m.votes), dated().optionalFieldOf("heat", Map.of()).forGetter(m -> m.heat), dated().optionalFieldOf("dues", Map.of()).forGetter(m -> m.dues),
			Codec.INT.listOf().optionalFieldOf("banned", List.of()).forGetter(m -> List.copyOf(m.banned)), Codec.INT.listOf().optionalFieldOf("dens", List.of()).forGetter(m -> List.copyOf(m.dens)),
			Dated.CODEC.optionalFieldOf("fenced", new Dated(0, 0)).forGetter(m -> m.fenced), Codec.LONG.optionalFieldOf("smoke", -1L).forGetter(m -> m.smoke), Codec.INT.optionalFieldOf("mark", 0).forGetter(m -> m.mark)
		).apply(i, Member::new));

		private final List<Place> places;
		private final List<GuildTask> tasks;
		private final List<String> taken;
		private final Set<Secret> secrets;
		/** By guild: in which season they voted, which season they took their dues for. */
		private final Map<Integer, Dated> votes, dues;
		/** By town: how much it talks about them. */
		private final Map<Integer, Dated> heat;
		/** Guilds that want nothing to do with them. */
		private final Set<Integer> banned;
		/** Guilds of thieves that let them know where they meet. */
		private final Set<Integer> dens;
		/** Silver from fences today. */
		private Dated fenced;
		/** The day when they last got away in smoke. */
		private long smoke;
		/** Which trait their guild of smiths folds into its work. */
		private int mark;

		private Member(List<Place> places, List<GuildTask> tasks, List<String> taken, List<Secret> secrets, Map<Integer, Dated> votes, Map<Integer, Dated> heat, Map<Integer, Dated> dues, List<Integer> banned,
				List<Integer> dens, Dated fenced, long smoke, int mark) {
			this.places = new ArrayList<>(places);
			this.tasks = new ArrayList<>(tasks);
			this.taken = new ArrayList<>(taken);
			this.secrets = EnumSet.noneOf(Secret.class);
			this.secrets.addAll(secrets);
			this.votes = new HashMap<>(votes);
			this.heat = new HashMap<>(heat);
			this.dues = new HashMap<>(dues);
			this.banned = new HashSet<>(banned);
			this.dens = new HashSet<>(dens);
			this.fenced = fenced;
			this.smoke = smoke;
			this.mark = mark;
		}

		public List<Place> places() { return List.copyOf(places); }
		public List<GuildTask> tasks() { return List.copyOf(tasks); }
		public Set<Secret> secrets() { return Collections.unmodifiableSet(secrets); }
		Optional<Place> place(int guild) { return places.stream().filter(p -> p.guild == guild).findFirst(); }
		/** Null for strangers, and for those who have not proved themselves yet. */
		public GuildRank rank(int guild) { return place(guild).map(Place::rank).orElse(null); }
		boolean took(String id) { return taken.contains(id); }
		boolean isBanned(int guild) { return banned.contains(guild); }
		boolean knowsDen(int guild) { return dens.contains(guild); }
		boolean knowsAnyDen() { return !dens.isEmpty(); }
		boolean hasVoted(int guild, int season) { return votes.containsKey(guild) && votes.get(guild).amount == season; }

		// --- Changes. The data has to be marked as changed afterwards, which GuildData#change does.

		void put(Place place) {
			places.removeIf(p -> p.guild == place.guild);
			places.add(place);
		}

		void leave(int guild) {
			places.removeIf(p -> p.guild == guild);
			tasks.removeIf(t -> t.guild() == guild);
			dues.remove(guild);
		}

		void take(GuildTask task) {
			tasks.add(task);
			if (task.isTrial()) return;
			taken.add(task.id());
			if (taken.size() > REMEMBERED) taken.removeFirst();
		}

		void finish(GuildTask task) { tasks.removeIf(t -> t.id().equals(task.id())); }
		int mark() { return mark; }

		boolean learn(Secret secret, Guild from) {
			if (secret == Secret.HIDDEN_FOLD && !secrets.contains(secret)) mark = from.mark();
			return secrets.add(secret);
		}

		void learnAll() { secrets.addAll(Arrays.asList(Secret.values())); }
		void ban(int guild) { banned.add(guild); }
		void pardon(int guild) { banned.remove(guild); }
		boolean showDen(int guild) { return dens.add(guild); }
		void voted(int guild, int season) { votes.put(guild, new Dated(season, 0)); }
		void setDues(int guild, int season) { dues.put(guild, new Dated(season, 0)); }
		/** The season for which they took their dues last, or the given one if they never did. */
		int dues(int guild, int now) { return dues.containsKey(guild) ? dues.get(guild).amount : now; }

		int heat(int site, long day) {
			Dated then = heat.get(site);
			return then == null ? 0 : Heat.after(then.amount, Math.max(0, day - then.day), secrets.contains(Secret.SILVER_TONGUE));
		}

		void setHeat(int site, long day, int amount) {
			if (amount <= 0) heat.remove(site);
			else heat.put(site, new Dated(Math.min(Heat.MOST, amount), day));
		}

		/** Towns that still talk, the loudest first. */
		List<Integer> towns(long day) { return heat.keySet().stream().filter(s -> heat(s, day) > 0).sorted(Comparator.comparingInt((Integer s) -> -heat(s, day)).thenComparingInt(s -> s)).toList(); }

		int fenced(long day) { return fenced.day == day ? fenced.amount : 0; }
		void fence(long day, int silver) { fenced = new Dated(fenced(day) + silver, day); }
		boolean canVanish(long day) { return secrets.contains(Secret.SMOKE) && smoke != day; }
		void vanish(long day) { smoke = day; }
	}

	private static final Codec<GuildData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Member.CODEC).optionalFieldOf("members", Map.of()).forGetter(d -> d.members),
		Codec.unboundedMap(Codec.STRING.xmap(Long::valueOf, String::valueOf), Codec.LONG).optionalFieldOf("locks", Map.of()).forGetter(d -> d.locks)
	).apply(i, GuildData::new));

	private static final SavedDataType<GuildData> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "guilds"), GuildData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	private static final Member NOBODY = blank();

	private final Map<UUID, Member> members;
	/** The day when somebody last opened the lock at a place. */
	private final Map<Long, Long> locks;

	GuildData() { this(Map.of(), Map.of()); }

	private GuildData(Map<UUID, Member> members, Map<Long, Long> locks) {
		this.members = new HashMap<>(members);
		this.locks = new HashMap<>(locks);
	}

	private static Member blank() {
		return new Member(List.of(), List.of(), List.of(), List.of(), Map.of(), Map.of(), Map.of(), List.of(), List.of(), new Dated(0, 0), -1, 0);
	}

	/** The same for all dimensions, so that nobody forgets their craft in the Nether. */
	public static GuildData of(ServerLevel level) { return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE); }

	/** For looking only. */
	public static Member of(ServerPlayer player) { return of(player.level()).members.getOrDefault(player.getUUID(), NOBODY); }

	static <T> T change(ServerPlayer player, Function<Member, T> change) {
		GuildData data = of(player.level());
		T result = change.apply(data.members.computeIfAbsent(player.getUUID(), id -> blank()));
		data.setDirty();
		return result;
	}

	Collection<Member> all() { return members.values(); }

	/** Days until there is something behind this lock again. 0 if there is now. */
	int locked(long pos, long day, int days) {
		Long opened = locks.get(pos);
		return opened == null || day - opened >= days || day < opened ? 0 : (int) (days - (day - opened));
	}

	void open(long pos, long day, int days) {
		locks.values().removeIf(opened -> day - opened >= days);
		locks.put(pos, day);
		setDirty();
	}

	static long today(ServerLevel level) { return Faith.day(level.getServer().overworld()); }

	void forget(UUID player) {
		if (members.remove(player) != null) setDirty();
	}
}
