package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** A town people live in, as it is now. History goes on, so do not keep it. */
public record Town(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
	private static final int GROWN_UP = 18;

	/** Empty for ruins, camps, lairs, and places that a player founded. */
	public static Optional<Town> of(ServerLevel level, StoryLevel story, int site) {
		return story.place(site).map(place -> new Town(level, story, place)).filter(Town::isLivedIn);
	}

	public static Optional<Town> at(ServerPlayer player, StoryLevel story) {
		return story.placeAt(player.getBlockX(), player.getBlockZ()).map(place -> new Town(player.level(), story, place)).filter(Town::isLivedIn);
	}

	private boolean isLivedIn() {
		return place.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(place.site())
			// There a player gives the orders.
			&& StoryData.of(level).founding(id()).isEmpty();
	}

	public int id() {
		return place.site().id();
	}

	public int civ() {
		Site site = place.site();
		return Standing.peopleOf(level, site.ownerId() >= 0 ? site.ownerId() : site.civId());
	}

	public String race() {
		return Goods.peopleOf(story.history(), place.site());
	}

	private List<HistoricalFigure> people() {
		StoryData data = StoryData.of(level);
		return story.residents().of(id()).stream().limit(Inhabitants.MAX_PEOPLE)
			.filter(f -> !data.isGone(f.id()) && !Companions.isCompanion(level, f.id())).toList();
	}

	/** Everyone who is old enough to work or to have work done, and is not away with an army or a caravan. */
	public List<HistoricalFigure> adults() {
		return people().stream().filter(f -> story.year() - f.birthYear() >= GROWN_UP && !StoryModule.isAway(level, f.id())).toList();
	}

	/** As it is written on signs. */
	public String name() {
		return Names.title(place.site().name());
	}

	public List<HistoricalFigure> rulers() {
		return Rulers.among(people(), story.residents(), story.year());
	}

	public Optional<HistoricalFigure> judge() {
		return Rulers.judge(people(), story.residents(), story.year());
	}

	public List<HistoricalFigure> subjects() {
		return Rulers.subjects(people(), story.residents(), story.year());
	}

	public String nameOf(HistoricalFigure figure) {
		return Rulers.name(story.history(), figure);
	}

	/** Directions to someone, if they are around. */
	public String whereIs(ServerPlayer player, HistoricalFigure figure) {
		return level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == figure.id()).stream().findFirst()
			.map(v -> "Look " + Compass.nearby(v.getBlockX() - player.getBlockX(), v.getBlockZ() - player.getBlockZ()) + ".").orElse("Ask around.");
	}
}
