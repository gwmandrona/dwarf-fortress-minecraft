package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.faith.Temples;
import io.github.gwmandrona.dfworlds.fighting.Masters;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.kitchen.Palate;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tastes;
import io.github.gwmandrona.dfworlds.society.Ties;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.Rumors;
import io.github.gwmandrona.dfworlds.story.Smiths;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

/** Gathers what the journal screens show from the saved skills, standing and story. */
public final class AdventurerViews {
	/** As many as fit on the page. */
	private static final int MAX_CIVILIZATIONS = 5;
	/** Enough for anyone, and it keeps the journal quick to send. */
	private static final int MAX_PEOPLE = 200;
	/** How many blocks away a companion still hears an order. */
	private static final double EARSHOT = 48;
	private static final List<EquipmentSlot> GEAR = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
		EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	private final ServerPlayer player;
	private final StoryLevel story;
	private final History history;
	private final StoryData data;
	private final StoryData.Journal journal;
	private final Teller teller;

	private AdventurerViews(ServerPlayer player, StoryLevel story) {
		this.player = player;
		this.story = story;
		history = story.history();
		data = StoryData.of(player.level());
		journal = data.journal(player.getUUID());
		teller = new Teller(history);
	}

	public static AdventurerView of(ServerPlayer player, StoryLevel story) {
		return new AdventurerViews(player, story).build();
	}

	private AdventurerView build() {
		String here = story.placeAt(player.getBlockX(), player.getBlockZ()).map(p -> Names.title(p.site().name())).orElse("");
		List<AdventurerView.Promise> promises = openPromises();
		addPromises(journal.finished(), true, promises);
		List<AdventurerView.Place> places = places();
		String origin = Origins.of(player)
			.map(o -> Names.race(o.race()) + " of " + Names.title(history.siteName(o.siteId()))).orElse("");
		if (Necromancers.isNecromancer(player)) origin = origin.isEmpty() ? "necromancer" : origin + ", necromancer";
		String curse = Affliction.title(player);
		if (!curse.isEmpty()) {
			origin = origin.isEmpty() ? curse : origin + ", " + curse;
		}
		return new AdventurerView(Legends.nameOf(player), origin, story.year(), here,
			PlayerSkills.of(player), civilizations(), promises, places, party(),
			MapMarkers.of(player.level()).of(player.getUUID()),
			StoryModule.wildsOn(story.territory().knownBy(places.stream().map(AdventurerView.Place::id).collect(Collectors.toSet())), player), people(), StoryModule.inquiry(player));
	}

	/** Everything the player still has to do for someone. */
	static List<AdventurerView.Promise> openPromises(ServerPlayer player, StoryLevel story) {
		return new AdventurerViews(player, story).openPromises();
	}

	private List<AdventurerView.Promise> openPromises() {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		addPromises(journal.accepted(), false, promises);
		promises.addAll(CivicModule.promises(player, story));
		promises.addAll(StoryModule.guardedCaravans(player));
		promises.addAll(StoryModule.oaths(player));
		promises.addAll(StoryModule.helpPromised(player));
		promises.addAll(Smiths.promises(player, story));
		promises.addAll(Masters.promises(player, story));
		promises.addAll(GuildModule.promises(player, story));
		promises.addAll(Jobs.promises(player, story));
		return promises;
	}

	/** The name of someone from the world's history, as the journal writes it. */
	public static String nameOf(ServerPlayer player, int figureId) {
		return StoryModule.storyOf(player.level()).map(story -> Names.title(story.history().figureName(figureId))).orElse("");
	}

	/** True if the companion is close enough to take an order. */
	public static boolean hears(Villager companion, ServerPlayer player) {
		return companion.distanceTo(player) <= EARSHOT;
	}

	private List<AdventurerView.Companion> party() {
		List<AdventurerView.Companion> party = new ArrayList<>();
		for (Companions.Member member : Companions.partyOf(player)) {
			String name = Names.title(history.figureName(member.figureId()));
			String people = history.figure(member.figureId()).map(figure -> Names.race(figure)
				+ history.homeOf(figure).map(site -> " of " + Names.title(history.siteName(site.id()))).orElse("")).orElse("");
			BlockPos at = member.lastSeen();
			String direction = at == null ? "" : Compass.describe(at.getX() - player.getBlockX(), at.getZ() - player.getBlockZ());
			Villager body = member.body();
			if (body == null) {
				party.add(new AdventurerView.Companion(member.figureId(), -1, name, people, AdventurerView.Reach.LOST, false, 0, 0, 0,
					direction, SkillSheet.EMPTY, List.of(), ""));
				continue;
			}
			List<AdventurerView.Gear> gear = new ArrayList<>();
			for (EquipmentSlot slot : GEAR) {
				ItemStack held = body.getItemBySlot(slot);
				if (!held.isEmpty()) {
					gear.add(new AdventurerView.Gear(BuiltInRegistries.ITEM.getKey(held.getItem()).toString(), held.getHoverName().getString(),
						Companions.isLent(body, slot)));
				}
			}
			party.add(new AdventurerView.Companion(member.figureId(), body.getId(), name, people,
				hears(body, player) ? AdventurerView.Reach.NEAR : AdventurerView.Reach.FAR, Companions.isWaiting(body), body.getHealth(),
				body.getMaxHealth(), body.getArmorValue(), direction, Companions.skillsOf(body), gear, Injuries.of(body).describe()));
		}
		return party;
	}

	/** Whoever the player has talked with or hurt, the closest friends first. */
	private List<AdventurerView.Person> people() {
		long today = Society.day(player.level());
		Map<Integer, Mob> near = new HashMap<>();
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(EARSHOT))) near.put(NamedCreatures.figureId(mob), mob);
		List<AdventurerView.Person> people = new ArrayList<>();
		Society.acquaintances(player).forEach((id, regard) -> {
			HistoricalFigure figure = history.world().figure(id);
			// Some have heard of the player and are thankful, but the two have never met.
			if (figure == null || regard.talkedOn() < 0 && regard.score() >= 0) return;
			boolean alive = figure.isAlive() && !data.isGone(id);
			Site home = history.homeOf(figure).orElse(null);
			Mob body = alive ? near.get(id) : null;
			long days = today - regard.talkedOn();
			String met = regard.talkedOn() < 0 ? "Never talked" : days <= 0 ? "Talked today" : days == 1 ? "Talked yesterday" : "Talked " + days + " days ago";
			people.add(new AdventurerView.Person(id, body == null ? -1 : body.getId(), Names.title(history.figureName(id)),
				Names.race(figure) + (home == null ? "" : " of " + Names.title(history.siteName(home.id()))),
				!alive || home == null ? "" : direction(home.id()), alive, body == null ? "" : Society.moodOf(player.level(), id).title(), regard.score(), met,
				regard.toldTaste() ? Tastes.of(figure).name() + ", and " + Palate.of(id, figure.race()).loves().title() + " at table" : "", regard.toldTies() ? Ties.describe(history, Society.tiesOf(player.level(), id)) : List.of(),
				regard.memories(), Lineage.detail(story.world(), figure), regard.toldTies() ? Lineage.tree(history, figure) : List.of()));
		});
		people.sort(Comparator.comparing((AdventurerView.Person p) -> !p.alive()).thenComparing(p -> -p.friendship()));
		return people.subList(0, Math.min(MAX_PEOPLE, people.size()));
	}

	/** The civilizations with the strongest feelings about the player, friends first. */
	private List<AdventurerView.Civilization> civilizations() {
		return story.world().entities().stream().filter(e -> e.type().equals("civilization") && !e.name().isBlank())
			.map(e -> new AdventurerView.Civilization(Names.title(e.name()), Names.people(e.race()), Standing.of(player, e.id())))
			.sorted(Comparator.comparingInt((AdventurerView.Civilization c) -> Math.abs(c.score())).reversed()).limit(MAX_CIVILIZATIONS)
			.sorted(Comparator.comparingInt(AdventurerView.Civilization::score).reversed()).toList();
	}

	private void addPromises(Collection<String> keys, boolean kept, List<AdventurerView.Promise> promises) {
		for (String key : keys) {
			Quest quest = story.quest(key).orElse(null);
			if (quest == null) continue;
			AdventurerView.State state = kept ? AdventurerView.State.KEPT
				: StoryModule.isFulfilled(player, story, quest) ? AdventurerView.State.RETURN : AdventurerView.State.OPEN;
			int place = state == AdventurerView.State.OPEN ? quest.targetSiteId() : quest.giverSiteId();
			promises.add(new AdventurerView.Promise(quest.title(), history.figureName(quest.giverId()),
				Names.title(history.siteName(quest.giverSiteId())), kept ? quest.plea() : quest.plea() + "\n" + StoryModule.payOf(quest), state, place, direction(place)));
		}
	}

	private String direction(int siteId) {
		return story.place(siteId).map(p -> Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
	}

	/** The sites on the player's map. */
	static Set<Integer> knownPlaces(ServerPlayer player, StoryLevel story) {
		AdventurerViews views = new AdventurerViews(player, story);
		return views.knownPlaces(views.knownEvents());
	}

	private List<HistoricalEvent> knownEvents() {
		return journal.knownEvents().stream().map(story.world()::event).filter(Objects::nonNull)
			// What players did is listed with their deeds.
			.filter(e -> !e.fields().has(Events.PLAYER))
			.sorted(History.ORDER).toList();
	}

	private Set<Integer> knownPlaces(List<HistoricalEvent> known) {
		Set<Integer> ids = new LinkedHashSet<>(journal.visitedSites());
		for (String key : journal.accepted()) {
			story.quest(key).ifPresent(q -> {
				ids.add(q.giverSiteId());
				ids.add(q.targetSiteId());
			});
		}
		known.forEach(e -> ids.add(History.id(e, History.SITE)));
		ids.addAll(journal.rumors().keySet());
		return ids;
	}

	/** Places the player has been to, has heard a story about, or has been sent to. */
	private List<AdventurerView.Place> places() {
		List<HistoricalEvent> known = knownEvents();
		Set<Integer> ids = knownPlaces(known);
		Rumors rumors = journal.rumors().isEmpty() ? null : new Rumors(history, story.questMaker(), data.deeds());
		List<AdventurerView.Place> places = new ArrayList<>();
		for (int id : ids) {
			StoryLevel.PlacedSite place = story.place(id).orElse(null);
			if (place == null) continue;
			// What matters most right now comes first.
			List<String> lines = new ArrayList<>(StoryModule.describeDeaths(player, id));
			lines.addAll(StoryModule.describeWant(player, id));
			if (journal.rumors().containsKey(id)) rumors.about(id).ifPresent(r -> lines.add(r.words()));
			known.stream().filter(e -> History.id(e, History.SITE) == id).forEach(e -> teller.tell(e).ifPresent(lines::add));
			data.deeds().stream().filter(d -> d.siteId() == id).forEach(d -> lines.add(d.tell(history)));
			Deed founding = data.founding(id).orElse(null);
			boolean visited = journal.visitedSites().contains(id);
			if (visited) lines.addAll(Temples.describe(player, story, place));
			if (visited) lines.addAll(CivicModule.describe(player, story, place));
			if (visited) lines.addAll(Smiths.describe(player, story, id));
			if (visited) lines.addAll(Masters.describe(player, id));
			if (visited) lines.addAll(GuildModule.describe(player, id));
			if (visited) lines.addAll(Jobs.describe(player, story, id));
			places.add(new AdventurerView.Place(id, Names.title(place.site().name()), place.site().type().toLowerCase(Locale.ROOT),
				!visited ? "You have only heard of it." : founding != null ? founding.kind() == Deed.Kind.FOUNDED ? "Founded by " + founding.player() + "." : "Its people have come home." : StoryModule.describe(player.level(), story, place),
				place.plan().fate().kind().ruined() && founding == null, visited, place.centerX(), place.centerZ(), direction(id), lines));
		}
		return places;
	}
}
