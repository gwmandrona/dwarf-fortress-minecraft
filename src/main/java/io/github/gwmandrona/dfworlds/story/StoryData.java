package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What has happened since the export, saved with the level. */
public final class StoryData extends SavedData {
	/**
	 * What one player knows and has promised. Holds ids, so wording can improve without breaking saves.
	 *
	 * @param rumors places the player has heard a rumor about, with the id of the map marker it put there
	 * @param owed   finished quests whose reward the player has yet to pick
	 */
	public record Journal(Set<Integer> visitedSites, Set<Integer> knownEvents, Set<String> accepted, Set<String> finished, Map<Integer, Integer> rumors,
			Map<String, Owed> owed) {
		static final Codec<Journal> CODEC = RecordCodecBuilder.create(i -> i.group(
			setOf(Codec.INT).optionalFieldOf("visited", Set.of()).forGetter(Journal::visitedSites),
			setOf(Codec.INT).optionalFieldOf("known", Set.of()).forGetter(Journal::knownEvents),
			setOf(Codec.STRING).optionalFieldOf("accepted", Set.of()).forGetter(Journal::accepted),
			setOf(Codec.STRING).optionalFieldOf("finished", Set.of()).forGetter(Journal::finished),
			Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.INT).optionalFieldOf("rumors", Map.of()).forGetter(Journal::rumors),
			Codec.unboundedMap(Codec.STRING, Owed.CODEC).optionalFieldOf("owed", Map.of()).forGetter(Journal::owed)
		).apply(i, Journal::new));

		public Journal {
			visitedSites = new LinkedHashSet<>(visitedSites);
			knownEvents = new LinkedHashSet<>(knownEvents);
			accepted = new LinkedHashSet<>(accepted);
			finished = new LinkedHashSet<>(finished);
			rumors = new LinkedHashMap<>(rumors);
			owed = new LinkedHashMap<>(owed);
		}

		/** Places the player has heard about but not been to. */
		Set<Integer> openRumors() {
			Set<Integer> open = new LinkedHashSet<>(rumors.keySet());
			open.removeAll(visitedSites);
			return open;
		}

		private static <T> Codec<Set<T>> setOf(Codec<T> item) {
			return item.listOf().xmap(LinkedHashSet::new, List::copyOf);
		}
	}

	/** A choice of things that a town owes somebody, and what the quest was worth. */
	record Owed(int site, int renown) {
		private static final Codec<Owed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("site").forGetter(Owed::site),
			Codec.INT.fieldOf("renown").forGetter(Owed::renown)).apply(i, Owed::new));
	}

	private static final Codec<Deed> DEED = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Deed.Kind::valueOf, Deed.Kind::name).fieldOf("kind").forGetter(Deed::kind),
		Codec.INT.fieldOf("subject").forGetter(Deed::subjectId),
		Codec.INT.fieldOf("site").forGetter(Deed::siteId),
		Codec.INT.fieldOf("year").forGetter(Deed::year),
		Codec.STRING.fieldOf("player").forGetter(Deed::player)
	).apply(i, Deed::new));

	static final Codec<StoryData> CODEC = RecordCodecBuilder.create(i -> i.group(
		DEED.listOf().optionalFieldOf("deeds", List.of()).forGetter(d -> d.deeds),
		Codec.INT.listOf().optionalFieldOf("populated", List.of()).forGetter(d -> List.copyOf(d.populated)),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Journal.CODEC).optionalFieldOf("journals", Map.of()).forGetter(d -> d.journals),
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.LONG).optionalFieldOf("grown", Map.of())
			.forGetter(d -> d.lastGrown),
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Codec.LONG).optionalFieldOf("watched", Map.of()).forGetter(d -> d.lastWatched)
	).apply(i, StoryData::new));

	static final SavedDataType<StoryData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "story"), StoryData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Deed> deeds;
	private final Set<Integer> populated;
	private final Map<UUID, Journal> journals;
	/** Site id to the last day settlers were counted there. */
	private final Map<Integer, Long> lastGrown;
	/** Site id to the last day its guard was brought up to strength. */
	private final Map<Integer, Long> lastWatched;
	/** People who are on the road, so nobody meets them at home. {@link Caravans} and {@link Armies} keep this up to date, and it is not saved. */
	final Set<Integer> away = new HashSet<>();
	/** Someone whom a player looks for, so they have to be there to be found, or -1. {@link Plots} keeps this up to date, and it is not saved. */
	int wanted = -1;
	/** Prophets, and those who meet at night. {@link Creeds} keeps this up to date, and it is not saved. */
	Set<Integer> devout = Set.of();
	/** A night troll that is in a town, or -1. {@link NightHunts} keeps this up to date, and it is not saved. */
	int snatching = -1;
	/** A beast that hunts away from its lair, or -1. {@link Prowler} keeps this up to date, and it is not saved. */
	int prowling = -1;

	StoryData() {
		this(List.of(), List.of(), Map.of(), Map.of(), Map.of());
	}

	private StoryData(List<Deed> deeds, List<Integer> populated, Map<UUID, Journal> journals, Map<Integer, Long> lastGrown, Map<Integer, Long> lastWatched) {
		this.deeds = new ArrayList<>(deeds);
		this.populated = new LinkedHashSet<>(populated);
		this.journals = new HashMap<>(journals);
		this.lastGrown = new HashMap<>(lastGrown);
		this.lastWatched = new HashMap<>(lastWatched);
	}

	public static StoryData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public List<Deed> deeds() {
		return Collections.unmodifiableList(deeds);
	}

	public void add(Deed deed) {
		deeds.add(deed);
		setDirty();
	}

	public boolean isGone(int figureId) {
		return deeds.stream().anyMatch(d -> d.subjectId() == figureId && d.endsLife());
	}

	/** Who brought this ruin back, if anyone has. */
	public Optional<Deed> reclaimed(int siteId) {
		return deeds.stream().filter(d -> d.kind() == Deed.Kind.RECLAIMED && d.subjectId() == siteId).findFirst();
	}

	/** Who founded this place or brought it back, if a player did. */
	public Optional<Deed> founding(int siteId) {
		return deeds.stream().filter(d -> (d.kind() == Deed.Kind.RECLAIMED || d.kind() == Deed.Kind.FOUNDED) && d.subjectId() == siteId).findFirst();
	}

	public boolean has(Deed.Kind kind, int subjectId) {
		return deeds.stream().anyMatch(d -> d.kind() == kind && d.subjectId() == subjectId);
	}

	/** True once for each site and day. */
	public boolean markGrown(int siteId, long day) {
		Long before = lastGrown.put(siteId, day);
		boolean first = before == null || before != day;
		if (first) setDirty();
		return first;
	}

	/** True once for each site and day. */
	boolean markWatched(int siteId, long day) {
		Long before = lastWatched.put(siteId, day);
		boolean first = before == null || before != day;
		if (first) setDirty();
		return first;
	}

	/** True the first time only. */
	public boolean markPopulated(int siteId) {
		boolean first = populated.add(siteId);
		if (first) setDirty();
		return first;
	}

	boolean isPopulated(int siteId) {
		return populated.contains(siteId);
	}

	/** Every quest a player has open. */
	Set<String> promised() {
		Set<String> keys = new LinkedHashSet<>();
		journals.values().forEach(j -> keys.addAll(j.accepted()));
		return keys;
	}

	/** Every place a player has heard a rumor about and not been to. */
	Set<Integer> rumored() {
		Set<Integer> sites = new LinkedHashSet<>();
		journals.values().forEach(j -> sites.addAll(j.openRumors()));
		return sites;
	}

	/** Every quest a player has open or has finished. */
	Set<String> remembered() {
		Set<String> keys = promised();
		journals.values().forEach(j -> keys.addAll(j.finished()));
		return keys;
	}

	/** Call {@link #setDirty()} after changing it. */
	public Journal journal(UUID player) {
		return journals.computeIfAbsent(player, k -> new Journal(Set.of(), Set.of(), Set.of(), Set.of(), Map.of(), Map.of()));
	}

	/** A new character of the same player has been nowhere and promised nothing. */
	void forget(UUID player) {
		if (journals.remove(player) != null) setDirty();
	}
}
