package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Needs;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/**
 * Brings a site up to date when a player comes near: its buildings, its people and what lies in it. Nothing changes at
 * places nobody visits, however much happens there.
 */
final class Upkeep {
	/** Nobody vanishes in front of a player. */
	private static final double IN_SIGHT = 32;

	private final LivingWorld living;
	private final LivingData data;

	Upkeep(LivingWorld living, LivingData data) {
		this.living = living;
		this.data = data;
	}

	/** Call often while a player is near and every building of the site is loaded. */
	void visit(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		StoryData told = StoryData.of(level);
		int site = place.site().id();
		// A village that was founded since is not in the export.
		SiteFate.Kind built = story.isVillage(place.site()) || story.built().world().site(site) == null ? SiteFate.Kind.STANDING
			: SiteFate.lookOf(story.built().history(), story.built().world().site(site));
		SiteFate.Kind shown = data.seen(site).map(LivingData.Seen::shown).orElse(built);
		SiteFate.Kind halls = data.seen(site).filter(s -> !s.halls()).isPresent() ? built : shown;
		boolean first = !told.isPopulated(site);
		if (!first && data.seen(site).isEmpty() && story.built().place(site).isPresent()) adopt(story.built(), told, site);
		if (first || data.seen(site).filter(s -> s.season() == living.seasons()).isEmpty()) {
			SiteFate.Kind now = SiteFate.lookOf(story.history(), place.site());
			int banners = data.seen(site).map(LivingData.Seen::banners).orElse(-1), conqueror = SiteFate.conquerorOf(story.history(), place.site());
			// A player who reclaimed a ruin rebuilds it, not the settlers.
			boolean mayChange = told.founding(site).isEmpty() && (first || level.getGameRules().get(HistoryRules.CHANGE_SEEN_TOWNS));
			// Nothing lies in the streets before the first visit.
			boolean littered = !first && data.seen(site).isPresent() && shown == SiteFate.Kind.PLUNDERED;
			if (mayChange && (littered != (now == SiteFate.Kind.PLUNDERED) || banners != conqueror)) {
				Spoils.clear(level, story, place, littered, banners);
				Spoils.show(level, story, place, now == SiteFate.Kind.PLUNDERED, conqueror);
				banners = conqueror;
			}
			if (mayChange) {
				living.growing().update(site, first, shown, halls, now);
				shown = now;
				halls = now;
				story = living.story();
				place = story.place(site).orElseThrow();
			}
			StoryLevel grown = story;
			story.plotsOf(site).stream().filter(placed -> !grown.isOwned(placed)).forEach(placed -> Doorsteps.repair(level, grown, placed));
			if (told.markPopulated(site)) {
				Inhabitants.populate(level, story, place);
				remember(story, told, place);
			} else {
				welcome(level, story, told, place);
			}
			StoryLevel today = story;
			level.getEntitiesOfClass(Mob.class, areaOf(level, story, place), m -> Inhabitants.homeId(m) == site).forEach(m -> Inhabitants.grow(level, today, m));
			living.monuments().raise(place);
			Garrison.update(level, story, living, place, level.getEntitiesOfClass(Mob.class, areaOf(level, story, place)));
			data.see(site, new LivingData.Seen(living.seasons(), shown, shown == halls, banners));
		}
		if (level.getGameTime() % 100 == 0) {
			dismiss(level, story, place);
			living.scarcity().update(story, place);
			living.festivities().update(story, place);
			List<Mob> here = level.getEntitiesOfClass(Mob.class, areaOf(level, story, place));
			Garrison.recall(level, place, here);
			Watch.update(level, story, told, place, here);
			living.growing().relieve(here);
		}
	}

	/** True if what can be seen there is what history says. */
	boolean isUpToDate(int site) { return data.seen(site).filter(s -> s.season() == living.seasons()).isPresent(); }

	/** Makes the next {@link #visit} bring the site up to date, even if no season has passed. */
	void refresh(int site) {
		data.seen(site).ifPresent(seen -> data.see(site, new LivingData.Seen(-1, seen.shown(), seen.halls(), seen.banners())));
	}

	/** This artifact lies somewhere in the game now, so history leaves it there. */
	void placed(int artifact) {
		data.placeTreasure(artifact);
	}

	/** A save from before history went on has people in it already. */
	private void adopt(StoryLevel exported, StoryData told, int site) {
		remember(exported, told, exported.place(site).orElseThrow());
	}

	private void remember(StoryLevel story, StoryData told, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		Inhabitants.peopleOf(story, told, site).forEach(f -> data.embody(f.id(), site));
		Inhabitants.treasuresOf(story, place).forEach(a -> data.placeTreasure(a.id()));
	}

	/** Newcomers move in, and what was left behind in a fallen town can be found. */
	private void welcome(ServerLevel level, StoryLevel story, StoryData told, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		int next = living.seasons();
		for (HistoricalFigure figure : Inhabitants.peopleOf(story, told, site)) {
			if (told.isGone(figure.id()) || data.bodyOf(figure.id()) == site) continue;
			// Someone who came back may still have a body here from before.
			if (!isHere(level, story, place, figure)) {
				// Families stay together.
				Mob parent = Inhabitants.parentAmong(story, figure, level.getEntitiesOfClass(Mob.class, areaOf(level, story, place)));
				if (parent == null) Inhabitants.embody(level, story, place, figure, next++);
				else Inhabitants.embody(level, story, place, figure, parent.blockPosition());
			}
			data.embody(figure.id(), site);
		}
		List<StoryLevel.PlacedPlot> all = story.plotsOf(site), kept = all.stream().filter(p -> !story.isOwned(p)).toList(), plots = kept.isEmpty() ? all : kept;
		for (Artifact artifact : Inhabitants.treasuresOf(story, place)) {
			if (data.treasures().contains(artifact.id())) continue;
			PlacedDungeon below = story.dungeonOf(site).orElse(null);
			if (below != null) Delving.keep(level, story, below, artifact);
			else Inhabitants.hide(level, plots.get(next++ % plots.size()).at(1, 1, -1), artifact, story.history());
			data.placeTreasure(artifact.id());
		}
	}

	/** Takes away the bodies of people who died or moved somewhere else in the meantime. */
	private void dismiss(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		boolean fallen = place.plan().fate().kind().ruined();
		for (Mob mob : level.getEntitiesOfClass(Mob.class, areaOf(level, story, place), m -> isGone(story, m) || living.raids().isLeftOver(m)
				|| Garrison.isRelieved(story, living, place, m) || fallen && m.entityTags().contains(Stores.STAFF_TAG))) {
			// Not a death: that would frighten those around it.
			if (level.getNearestPlayer(mob, IN_SIGHT) != null) continue;
			if (isChildInArms(story, mob)) data.disembody(Inhabitants.figureId(mob));
			mob.discard();
		}
	}

	private static boolean isHere(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, HistoricalFigure figure) {
		return !level.getEntitiesOfClass(Mob.class, areaOf(level, story, place), m -> m.isAlive()
			&& Inhabitants.figureId(m) == figure.id() && (Inhabitants.homeId(m) < 0 || Inhabitants.homeId(m) == place.site().id())).isEmpty();
	}

	private static AABB areaOf(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		int r = story.reach(place) + 32;
		return new AABB(place.centerX() - r, level.getMinY(), place.centerZ() - r, place.centerX() + r, level.getMaxY(), place.centerZ() + r);
	}

	/** Saves from before had the children of goblins and bandits fight like the rest. They come back when they are grown. */
	private static boolean isChildInArms(StoryLevel story, Mob mob) {
		HistoricalFigure figure = story.world().figure(Inhabitants.figureId(mob));
		return figure != null && !(mob instanceof Villager) && !Beasts.isBeast(figure) && figure.isAlive() && Needs.isChild(figure, story.year());
	}

	/** True for someone who is held anywhere but here. */
	private static boolean isTakenFrom(StoryLevel story, HistoricalFigure figure, int home) {
		return figure.fields().has(History.CAPTIVE) && Nightfolk.trollHolding(story.world(), figure).flatMap(story.history()::homeOf).filter(s -> s.id() == home).isEmpty();
	}

	private boolean isGone(StoryLevel story, Mob mob) {
		HistoricalFigure figure = story.world().figure(Inhabitants.figureId(mob));
		// Companions stay with their player, wherever history says they live.
		if (figure == null || Companions.isTravelling(mob)) return false;
		if (isChildInArms(story, mob)) return true;
		int home = Inhabitants.homeId(mob);
		// In saves from before vampires hid, one may still go by their true name.
		return !figure.isAlive() || home >= 0 && (Curses.isHiding(figure) || isTakenFrom(story, figure, home)) || home >= 0 && data.bodyOf(figure.id()) >= 0 && data.bodyOf(figure.id()) != home;
	}
}
