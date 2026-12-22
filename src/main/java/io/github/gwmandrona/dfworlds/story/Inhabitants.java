package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;

/** Brings a site to life the first time a player comes near: its people, its beasts and its lost treasures. */
final class Inhabitants {
	private static final int WAKE_DISTANCE = 32;
	/** Larger towns keep their most important people. */
	private static final int MAX_PEOPLE = 24;

	private Inhabitants() {}

	static void wakeNearbySites(ServerLevel level, StoryLevel story, ServerPlayer player) {
		for (StoryLevel.PlacedSite place : story.places()) {
			if (place.distance(player.getBlockX(), player.getBlockZ()) > place.plan().radius() + WAKE_DISTANCE) continue;
			List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
			if (plots.isEmpty() || !plots.stream().allMatch(p -> level.isLoaded(p.at(0, 1, 0)))) continue;
			if (StoryData.of(level).markPopulated(place.site().id())) populate(level, story, place);
		}
	}

	static void populate(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(site);
		StoryData data = StoryData.of(level);
		Set<HistoricalFigure> figures = new LinkedHashSet<>(story.residents().of(site));
		// Anyone history wants dealt with has to be there to be found, even in a ruin.
		List<HistoricalFigure> wanted = new ArrayList<>();
		for (Quest quest : story.questMaker().open(data.deeds())) {
			if (quest.kind() != Quest.Kind.RECOVER_ARTIFACT && quest.targetSiteId() == site) {
				story.history().figure(quest.targetId()).ifPresent(wanted::add);
			}
		}
		List<HistoricalFigure> all = new ArrayList<>(wanted);
		figures.stream().filter(f -> !wanted.contains(f)).limit(MAX_PEOPLE).forEach(all::add);
		int next = 0;
		for (HistoricalFigure figure : all) {
			if (data.isGone(figure.id())) continue;
			StoryLevel.PlacedPlot home = plots.stream().filter(p -> p.plot().ownerId() == figure.id()).findFirst()
				.orElse(plots.get(next++ % plots.size()));
			// Beasts are too big for a house, so they wait outside the door.
			BlockPos pos = Beasts.isBeast(figure) && home.plot().use() != TownPlan.Use.DEN
				? surface(story, home.at(0, 0, home.plot().depth() / 2 + 3)) : home.at(0, 1, 0);
			if (Outlaws.isBandit(story.history(), figure)) {
				NamedCreatures.spawnBandit(level, pos, figure, place.site().ownerId(), figure.race());
			} else {
				Stores.employ(level, NamedCreatures.spawn(level, pos, figure), figure);
			}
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
		Stores.fill(level, story, place);
		for (Artifact artifact : story.world().artifacts()) {
			if (artifact.siteId() == site && place.plan().fate().kind() != SiteFate.Kind.STANDING && artifact.holderId() < 0
				&& !artifact.name().isBlank()) {
				hide(level, plots.get(next++ % plots.size()).at(1, 1, -1), artifact, story.history());
			}
		}
	}

	private static BlockPos surface(StoryLevel story, BlockPos pos) {
		return new BlockPos(pos.getX(), Math.max(pos.getY(), story.ground().at(pos.getX(), pos.getZ())) + 1, pos.getZ());
	}

	private static void hide(ServerLevel level, BlockPos pos, Artifact artifact, History history) {
		Container chest = Stores.chest(level, pos);
		for (int slot = 0; chest != null && slot < chest.getContainerSize(); slot++) {
			if (chest.getItem(slot).isEmpty()) {
				chest.setItem(slot, Relics.create(artifact, history));
				return;
			}
		}
	}

	/** The historical figure an entity stands for, or -1. */
	static int figureId(Entity entity) {
		for (String tag : entity.entityTags()) {
			if (tag.startsWith(NamedCreatures.FIGURE_TAG)) return Integer.parseInt(tag.substring(NamedCreatures.FIGURE_TAG.length()));
		}
		return -1;
	}
}
