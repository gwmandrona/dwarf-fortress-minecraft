package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Mummies;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.curse.Curses;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;

/** Brings a site to life the first time a player comes near: its people, its beasts and its lost treasures. */
public final class Inhabitants {
	private static final int WAKE_DISTANCE = 32;
	/** This close to a town, the land it stands on is loaded in any case. */
	private static final int ARRIVAL = 16;
	/** Followed by the id of the site. */
	static final String HOME_TAG = "dfworlds.home.";
	/** Larger towns keep their most important people. */
	public static final int MAX_PEOPLE = 24;
	/** Beasts of one lair. */
	private static final int MAX_WILD = 4;

	private Inhabitants() {}

	static void wakeNearbySites(ServerLevel level, StoryLevel story, ServerPlayer player) {
		for (StoryLevel.PlacedSite place : story.places()) {
			if (place.distance(player.getBlockX(), player.getBlockZ()) > story.reach(place) + WAKE_DISTANCE) continue;
			List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
			if (story.dungeonOf(place.site().id()).isPresent() && !level.isLoaded(Delving.home(story, place.site().id(), 0).orElseThrow())) continue;
			if (plots.isEmpty()) continue;
			List<BlockPos> missing = plots.stream().map(p -> p.at(0, 1, 0)).filter(pos -> !level.isLoaded(pos)).toList();
			if (!missing.isEmpty()) {
				// The far side of a large town can be further away than the player sees, and nobody may stay asleep because of that.
				if (place.distance(player.getBlockX(), player.getBlockZ()) <= story.reach(place) + ARRIVAL)
					missing.forEach(pos -> level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(pos), 0));
				continue;
			}
			StoryModule.livingOf(level).ifPresent(living -> living.upkeep().visit(level, story, place));
		}
	}

	static void populate(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(site);
		StoryData data = StoryData.of(level);
		int next = 0;
		for (HistoricalFigure figure : peopleOf(story, data, site)) {
			if (!data.isGone(figure.id())) embody(level, story, place, figure, next++);
		}
		if (Outlaws.isCamp(place.site()) && place.plan().fate().kind() == SiteFate.Kind.STANDING) {
			String race = Goods.peopleOf(story.history(), place.site());
			for (StoryLevel.PlacedPlot tent : plots) {
				// Named bandits have their own tents. Nobody sits in the fire.
				if (tent.plot().use() == TownPlan.Use.TENT && tent.plot().ownerId() < 0) {
					NamedCreatures.spawnBandit(level, tent.at(0, 1, 0), null, place.site().ownerId(), race);
				}
			}
		}
		if (place.site().type().contains("tower")) NightHunts.guard(level, story, place, plots);
		if (place.site().type().contains("tomb")) {
			for (StoryLevel.PlacedPlot grave : plots) {
				if (grave.plot().use() == TownPlan.Use.TOMB) Mummies.spawn(level, grave.at(0, 1, 0));
			}
		}
		// What lies below is locked until its master is gone.
		if (story.dungeonOf(site).isPresent()) return;
		Stores.fill(level, story, place);
		for (Artifact artifact : treasuresOf(story, place)) {
			hide(level, plots.get(next++ % plots.size()).at(1, 1, -1), artifact, story.history());
		}
	}

	/** Everyone who should be met here, those that quests are about first. */
	static List<HistoricalFigure> peopleOf(StoryLevel story, StoryData data, int site) {
		// Those who settled in a player's own place come one by one, see Forts.
		boolean fortress = data.founding(site).isPresent();
		// Anyone history wants dealt with has to be there to be found, even in a ruin.
		Set<HistoricalFigure> all = new LinkedHashSet<>();
		for (Quest quest : story.questMaker().open(data.deeds())) {
			if (quest.kind() != Quest.Kind.RECOVER_ARTIFACT && quest.kind() != Quest.Kind.CLEAR_DUNGEON && quest.targetSiteId() == site) {
				story.history().figure(quest.targetId()).ifPresent(all::add);
			}
		}
		if (fortress) return List.copyOf(all);
		if (story.place(site).filter(p -> p.plan().fate().kind() == SiteFate.Kind.WILD).isPresent()) {
			story.history().livingAt(site).stream().filter(f -> Beasts.isBeast(f) || Beasts.isGuardian(f)).limit(MAX_WILD).forEach(all::add);
		}
		// Trolls also live in ruins, and whoever they took is with them.
		if (story.place(site).filter(p -> p.plan().fate().kind() != SiteFate.Kind.STANDING).isPresent()) {
			for (HistoricalFigure troll : story.history().livingAt(site)) {
				if (!Nightfolk.isTroll(story.world(), troll)) continue;
				all.add(troll);
				all.addAll(Nightfolk.captivesOf(story.world(), troll.id()));
			}
			all.removeIf(f -> Nightfolk.isTroll(story.world(), f) && Nightfolk.isYoung(f, story.year()));
		}
		// Without their body, nobody could find them out, or meet who they once were.
		story.residents().of(site).stream().filter(f -> Curses.isMask(f) || Legend.isHero(f) || f.id() == data.wanted || data.devout.contains(f.id())).forEach(all::add);
		story.residents().of(site).stream().filter(f -> !all.contains(f)).limit(MAX_PEOPLE).filter(f -> !data.away.contains(f.id())).toList().forEach(all::add);
		// It is out hunting, and comes home after that.
		all.removeIf(f -> f.id() == data.prowling || f.id() == data.snatching);
		// Nobody has to fight a child. Among goblins and bandits, they stay out of sight until they are grown.
		all.removeIf(f -> Needs.isChild(f, story.year()) && !Beasts.isBeast(f) && (!NamedCreatures.isCitizen(f) || Outlaws.isBandit(story.history(), f)));
		return List.copyOf(all);
	}

	/** Artifacts lying here for anyone to take. Those in a living town are locked away. */
	static List<Artifact> treasuresOf(StoryLevel story, StoryLevel.PlacedSite place) {
		return place.plan().fate().kind() == SiteFate.Kind.STANDING ? List.of() : story.world().artifacts().stream()
			.filter(a -> a.siteId() == place.site().id() && a.holderId() < 0 && !a.name().isBlank()).toList();
	}

	/** Puts a figure in its own home, or in the next one if it has none. */
	static void embody(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, HistoricalFigure figure, int next) {
		List<StoryLevel.PlacedPlot> all = story.plotsOf(place.site().id());
		// Nobody moves into an empty house or a campfire if there is anything else.
		List<StoryLevel.PlacedPlot> kept = all.stream().filter(p -> p.plot().use() != TownPlan.Use.FIRE && !story.isDeserted(p) && !story.isOwned(p)).toList(), plots = kept.isEmpty() ? all : kept;
		StoryLevel.PlacedPlot home = plots.stream().filter(p -> p.plot().ownerId() == figure.id()).findFirst()
			// A monster in a town lives under it, not among its people.
			.or(() -> Beasts.isBeast(figure) ? tombFor(plots, next) : Optional.empty())
			.orElse(plots.get(next % plots.size()));
		// Beasts are too big for a house, so they wait outside the door.
		BlockPos pos = Beasts.isBeast(figure) && home.plot().use() != TownPlan.Use.DEN && home.plot().use() != TownPlan.Use.TOMB
			? surface(story, home.at(0, 0, home.plot().depth() / 2 + 3)) : home.at(0, 1, 0);
		BlockPos below = Delving.home(story, place.site().id(), next).orElse(null);
		Mob body = embody(level, story, place, figure, below == null ? pos : below);
		if (below != null && body != null) Delving.settle(story, body, figure, place.site().id());
	}

	private static Optional<StoryLevel.PlacedPlot> tombFor(List<StoryLevel.PlacedPlot> plots, int next) {
		List<StoryLevel.PlacedPlot> tombs = plots.stream().filter(p -> p.plot().use() == TownPlan.Use.TOMB).toList();
		return tombs.isEmpty() ? Optional.empty() : Optional.of(tombs.get(next % tombs.size()));
	}

	/** Gives a figure a body right here. Null if Minecraft refuses. */
	static Mob embody(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, HistoricalFigure figure, BlockPos pos) {
		Mob body;
		if (Beasts.isGuardian(figure)) {
			body = NamedCreatures.spawnGuardian(level, pos, figure);
		} else if (Outlaws.isBandit(story.history(), figure)) {
			body = NamedCreatures.spawnBandit(level, pos, figure, place.site().ownerId(), figure.race());
		} else {
			body = NamedCreatures.spawn(level, pos, figure);
			if (body instanceof Villager child && Needs.isChild(figure, story.year())) {
				child.setAge(ageOf(level, story, figure));
			}
			Stores.employ(level, body, figure);
			if (body != null && Curses.isMask(figure)) body.addTag(Curses.MASK_TAG);
		}
		if (body != null) body.addTag(HOME_TAG + place.site().id());
		if (body != null && Nightfolk.captorOf(figure) >= 0) NightHunts.bind(body);
		return body;
	}

	/** Minecraft's count of the ticks until a child is grown up, which happens when history says so. */
	private static int ageOf(ServerLevel level, StoryLevel story, HistoricalFigure figure) {
		int years = Needs.GROWN_UP - (story.year() - figure.birthYear());
		return years <= 0 ? 0 : -(int) Math.min(Integer.MAX_VALUE, years * 4L * Math.max(1, level.getGameRules().get(HistoryRules.SEASON_MINUTES)) * 1200);
	}

	/** Makes a body look as old as its figure is now, and do the same work. */
	static void grow(ServerLevel level, StoryLevel story, Mob mob) {
		HistoricalFigure figure = story.world().figure(figureId(mob));
		if (!(mob instanceof Villager body) || figure == null || Companions.isTravelling(body)) return;
		int age = ageOf(level, story, figure);
		if (body.isBaby() || age < 0) body.setAge(age);
		if (!body.isTrading()) Stores.train(level, body, figure);
	}

	/** The body of one of a child's parents who is here, or null. */
	static Mob parentAmong(StoryLevel story, HistoricalFigure child, java.util.Collection<? extends Mob> bodies) {
		if (!Needs.isChild(child, story.year())) return null;
		Set<Integer> parents = Kin.parents(story.world(), child).stream().map(HistoricalFigure::id).collect(java.util.stream.Collectors.toSet());
		return bodies.stream().filter(m -> m.isAlive() && parents.contains(figureId(m))).findFirst().orElse(null);
	}

	private static BlockPos surface(StoryLevel story, BlockPos pos) {
		return new BlockPos(pos.getX(), Math.max(pos.getY(), story.ground().at(pos.getX(), pos.getZ())) + 1, pos.getZ());
	}

	static void hide(ServerLevel level, BlockPos pos, Artifact artifact, History history) {
		Container chest = Stores.chest(level, pos);
		for (int slot = 0; chest != null && slot < chest.getContainerSize(); slot++) {
			if (chest.getItem(slot).isEmpty()) {
				chest.setItem(slot, Relics.create(level, artifact, history));
				return;
			}
		}
	}

	/** The historical figure an entity stands for, or -1. */
	public static int figureId(Entity entity) {
		return idAfter(NamedCreatures.FIGURE_TAG, entity);
	}

	/** The site a named figure was put in, or -1 if it is not known. */
	static int homeId(Entity entity) {
		return idAfter(HOME_TAG, entity);
	}

	private static int idAfter(String prefix, Entity entity) {
		for (String tag : entity.entityTags()) {
			if (tag.startsWith(prefix)) return Integer.parseInt(tag.substring(prefix.length()));
		}
		return -1;
	}
}
