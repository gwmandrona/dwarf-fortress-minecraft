package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Everything that happened in a level since the export, and how much of it can already be seen there. */
final class LivingData extends SavedData {
	/**
	 * What of one site has been put into the level. {@code shown} is the state its buildings are in. {@code halls} tells if
	 * its halls are in that state too. In saves from before halls could be damaged, they are still as exported.
	 * {@code banners} is the conqueror whose banners hang there, or -1.
	 */
	record Seen(int season, SiteFate.Kind shown, boolean halls, int banners) {
		static final Codec<Seen> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("season").forGetter(Seen::season),
			Codec.STRING.xmap(SiteFate.Kind::valueOf, SiteFate.Kind::name).fieldOf("shown").forGetter(Seen::shown),
			Codec.BOOL.optionalFieldOf("halls", false).forGetter(Seen::halls),
			Codec.INT.optionalFieldOf("banners", -1).forGetter(Seen::banners)
		).apply(i, Seen::new));
	}

	private static final Codec<Fields> FIELDS = Codec.STRING.listOf().xmap(LivingData::readFields, LivingData::writeFields);
	private static final Codec<HistoricalEvent> EVENT = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(HistoricalEvent::id),
		Codec.STRING.fieldOf("type").forGetter(HistoricalEvent::type),
		Codec.INT.fieldOf("year").forGetter(HistoricalEvent::year),
		Codec.INT.fieldOf("time").forGetter(HistoricalEvent::seconds72),
		FIELDS.optionalFieldOf("fields", Fields.EMPTY).forGetter(HistoricalEvent::fields)
	).apply(i, (id, type, year, time, fields) -> new HistoricalEvent(id, type, "", year, time, fields)));
	private static final Codec<Quest> QUEST = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Quest.Kind::valueOf, Quest.Kind::name).fieldOf("kind").forGetter(Quest::kind),
		Codec.INT.fieldOf("target").forGetter(Quest::targetId),
		Codec.INT.fieldOf("target_site").forGetter(Quest::targetSiteId),
		Codec.INT.fieldOf("giver").forGetter(Quest::giverId),
		Codec.INT.fieldOf("giver_site").forGetter(Quest::giverSiteId),
		Codec.INT.fieldOf("renown").forGetter(Quest::renown),
		Codec.STRING.fieldOf("title").forGetter(Quest::title),
		Codec.STRING.fieldOf("plea").forGetter(Quest::plea)
	).apply(i, Quest::new));

	static final Codec<LivingData> CODEC = RecordCodecBuilder.create(i -> i.group(
		EVENT.listOf().optionalFieldOf("events", List.of()).forGetter(d -> d.log),
		Codec.INT.optionalFieldOf("ticks", 0).forGetter(d -> d.ticks),
		Codec.INT.optionalFieldOf("deeds", 0).forGetter(d -> d.deeds),
		Codec.unboundedMap(Codec.STRING, QUEST).optionalFieldOf("quests", Map.of()).forGetter(d -> d.quests),
		byId(Seen.CODEC).optionalFieldOf("sites", Map.of()).forGetter(d -> d.sites),
		byId(Codec.INT).optionalFieldOf("bodies", Map.of()).forGetter(d -> d.bodies),
		Codec.INT.listOf().optionalFieldOf("treasures", List.of()).forGetter(d -> List.copyOf(d.treasures)),
		Assault.CODEC.optionalFieldOf("raid").forGetter(LivingData::assault),
		Struggle.CODEC.optionalFieldOf("mood").forGetter(LivingData::struggle),
		Codec.INT.optionalFieldOf("mood_wait", -1).forGetter(LivingData::moodWait),
		byId(Codec.STRING).optionalFieldOf("gifts", Map.of()).forGetter(d -> d.gifts)
	).apply(i, LivingData::new));

	static final SavedDataType<LivingData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "living"), LivingData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<HistoricalEvent> log;
	/** How far the current season has come. */
	private int ticks;
	/** How many of the players' deeds are already part of the log. */
	private int deeds;
	private final Map<String, Quest> quests;
	private final Map<Integer, Seen> sites;
	/** The site each figure was put in, for those who have been. */
	private final Map<Integer, Integer> bodies;
	/** Artifacts that lie, or once lay, in the level as items. */
	private final Set<Integer> treasures;
	/** The raid that is on its way or being fought, or null. */
	private Assault assault;
	/** The strange mood that someone near a player is in, or null. */
	private Struggle struggle;
	/** Ticks spent in towns until the next one, or -1 if there never was one. */
	private int moodWait;
	/** Artifacts that their makers keep for a player, by the player's name. */
	private final Map<Integer, String> gifts;

	LivingData() {
		this(List.of(), 0, 0, Map.of(), Map.of(), Map.of(), List.of(), Optional.empty(), Optional.empty(), -1, Map.of());
	}

	private LivingData(List<HistoricalEvent> log, int ticks, int deeds, Map<String, Quest> quests, Map<Integer, Seen> sites,
			Map<Integer, Integer> bodies, List<Integer> treasures, Optional<Assault> assault,
			Optional<Struggle> struggle, int moodWait, Map<Integer, String> gifts) {
		this.log = new ArrayList<>(log);
		this.ticks = ticks;
		this.deeds = deeds;
		this.quests = new HashMap<>(quests);
		this.sites = new HashMap<>(sites);
		this.bodies = new HashMap<>(bodies);
		this.treasures = new LinkedHashSet<>(treasures);
		this.assault = assault.orElse(null);
		this.struggle = struggle.orElse(null);
		this.moodWait = moodWait;
		this.gifts = new HashMap<>(gifts);
	}

	private static <T> Codec<Map<Integer, T>> byId(Codec<T> value) {
		return Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), value);
	}

	private static Fields readFields(List<String> pairs) {
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		for (int i = 0; i + 1 < pairs.size(); i += 2) {
			keys.add(pairs.get(i));
			values.add(pairs.get(i + 1));
		}
		return new Fields(keys, values);
	}

	private static List<String> writeFields(Fields fields) {
		List<String> pairs = new ArrayList<>();
		fields.forEach((key, value) -> {
			pairs.add(key);
			pairs.add(value);
		});
		return pairs;
	}

	static LivingData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	List<HistoricalEvent> log() { return Collections.unmodifiableList(log); }
	int deeds() { return deeds; }
	Map<String, Quest> quests() { return Collections.unmodifiableMap(quests); }
	Set<Integer> treasures() { return Collections.unmodifiableSet(treasures); }

	/** What this season has had so far. */
	int ticks() { return ticks; }

	/** Counts time played, and gives the ticks this season has had. */
	int addTicks(int passed) {
		ticks += passed;
		setDirty();
		return ticks;
	}

	/**
	 * A season is over. {@code countedDeeds} is how many deeds it took into account. What a long journey took beyond
	 * this season counts for the next, but never makes more than one of them.
	 */
	void turn(List<HistoricalEvent> events, int countedDeeds, int season) {
		record(events, countedDeeds);
		ticks = Math.clamp(ticks - season, 0, season);
	}

	/** The same for events that took no time, such as the end of a raid. */
	void record(List<HistoricalEvent> events, int countedDeeds) {
		log.addAll(events);
		deeds = countedDeeds;
		setDirty();
	}

	void keep(Quest quest) {
		if (!quest.equals(quests.put(quest.key(), quest))) setDirty();
	}

	Optional<Seen> seen(int site) { return Optional.ofNullable(sites.get(site)); }

	void see(int site, Seen seen) {
		sites.put(site, seen);
		setDirty();
	}

	/** The site this figure was put in, or -1. */
	int bodyOf(int figure) { return bodies.getOrDefault(figure, -1); }

	void embody(int figure, int site) {
		bodies.put(figure, site);
		setDirty();
	}

	/** Nobody knows any more where this figure's body is. */
	void disembody(int figure) {
		if (bodies.remove(figure) != null) setDirty();
	}

	Optional<Assault> assault() { return Optional.ofNullable(assault); }

	void setAssault(Assault assault) {
		this.assault = assault;
		setDirty();
	}

	Optional<Struggle> struggle() { return Optional.ofNullable(struggle); }

	void setStruggle(Struggle struggle) {
		this.struggle = struggle;
		setDirty();
	}

	int moodWait() { return moodWait; }

	void setMoodWait(int ticks) {
		moodWait = ticks;
		setDirty();
	}

	Map<Integer, String> gifts() { return Collections.unmodifiableMap(gifts); }

	void keepGift(int artifact, String player) {
		gifts.put(artifact, player);
		setDirty();
	}

	/** From now on a player has it, so it must not turn up anywhere else. */
	void giveAway(int artifact) {
		gifts.remove(artifact);
		treasures.add(artifact);
		setDirty();
	}

	void placeTreasure(int artifact) {
		// Whoever finds it there needs no gift any more.
		gifts.remove(artifact);
		if (treasures.add(artifact)) setDirty();
	}
}
