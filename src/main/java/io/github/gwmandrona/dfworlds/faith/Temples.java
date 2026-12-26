package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Builder;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** Finds temples, shrines and the gods they belong to. */
public final class Temples {
	private Temples() {
	}

	public static BlockPos altarOf(StoryLevel.PlacedPlot temple) {
		int[] altar = Builder.altar(temple.plot());
		return temple.at(altar[0], altar[1], altar[2]);
	}

	/** True where someone can pray. A house built before the mod had shrines may stand there instead, or a player broke the altar. */
	static boolean hasAltar(ServerLevel level, BlockPos altar) {
		return level.getBlockState(altar).is(Blocks.CHISELED_QUARTZ_BLOCK);
	}

	private static List<StoryLevel.PlacedPlot> templesOf(StoryLevel story, StoryLevel.PlacedSite place) {
		return story.plotsOf(place.site().id()).stream().filter(p -> p.plot().use() == TownPlan.Use.TEMPLE).toList();
	}

	/** The temple whose altar this is. */
	static Optional<StoryLevel.PlacedPlot> withAltarAt(StoryLevel story, BlockPos pos) {
		return story.places().stream().filter(place -> place.contains(pos.getX(), pos.getZ()))
			.flatMap(place -> templesOf(story, place).stream()).filter(temple -> altarOf(temple).equals(pos)).findFirst();
	}

	/** The temple that this position is inside of. */
	static Optional<StoryLevel.PlacedPlot> around(StoryLevel story, BlockPos pos) {
		return story.places().stream().filter(place -> place.contains(pos.getX(), pos.getZ()))
			.flatMap(place -> templesOf(story, place).stream())
			.filter(temple -> Math.abs(pos.getX() - temple.x()) <= temple.plot().width() / 2 && Math.abs(pos.getZ() - temple.z()) <= temple.plot().depth() / 2
				&& pos.getY() >= temple.floorY() && pos.getY() <= temple.floorY() + temple.plot().storeys() * Builder.STOREY)
			.findFirst();
	}

	/** The altars of all temples in a place. */
	public static List<BlockPos> altarsOf(StoryLevel story, StoryLevel.PlacedSite place) { return templesOf(story, place).stream().map(Temples::altarOf).toList(); }

	/** True if the people of a town gave their temple to another faith since the export. */
	public static boolean hasChanged(StoryLevel story, int site) {
		int now = faithIn(story, site);
		Site before = story.built().world().site(site);
		if (now == -1 || before == null || Gods.beliefs(before).temple() == now) return false;
		// Some faiths are new, though their god is not.
		return now >= 0 && !story.built().history().gods().orders().containsKey(now) || story.built().history().gods().patron(before).map(HistoricalFigure::id).orElse(-1)
			!= story.history().gods().figureOf(now).map(HistoricalFigure::id).orElse(-1);
	}

	/** Whose temple it is now, or -1 as long as nothing has changed there. */
	private static int faithIn(StoryLevel story, int site) { return story.history().site(site).map(s -> Gods.beliefs(s).temple()).orElse(-1); }

	/** True for the one that the whole town prays in. Others belong to a god of their own, whatever happens in town. */
	private static boolean isTowns(StoryLevel story, StoryLevel.PlacedPlot temple) {
		Site before = story.built().world().site(temple.place().site().id());
		return before != null && story.built().history().gods().patron(before).filter(god -> god.id() == temple.plot().ownerId()).isPresent();
	}

	static Optional<HistoricalFigure> godOf(StoryLevel story, StoryLevel.PlacedPlot temple) {
		int now = isTowns(story, temple) ? faithIn(story, temple.place().site().id()) : -1;
		return now == -1 ? story.history().figure(temple.plot().ownerId()) : story.history().gods().figureOf(now);
	}

	/** Somewhere to pray to this god: in the given town if it can be done there, else in the nearest place that can. */
	private static Optional<StoryLevel.PlacedPlot> nearest(ServerPlayer player, StoryLevel story, int god, int town) {
		return story.places().stream().filter(place -> place.plan().fate().kind() == SiteFate.Kind.STANDING)
			.flatMap(place -> templesOf(story, place).stream()).filter(temple -> godOf(story, temple).filter(g -> g.id() == god).isPresent())
			.filter(temple -> !player.level().isLoaded(altarOf(temple)) || hasAltar(player.level(), altarOf(temple)))
			.min(Comparator.comparing((StoryLevel.PlacedPlot temple) -> temple.place().site().id() != town)
				.thenComparingDouble(temple -> altarOf(temple).distSqr(player.blockPosition())));
	}

	/** What someone says about their god, and where to find it. */
	public static String tell(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home) {
		HistoricalFigure god = story.history().gods().of(speaker)
			.or(() -> story.history().site(home).flatMap(story.history().gods()::patron)).orElse(null);
		if (god == null) {
			return "We have no gods. Nobody would listen.";
		}
		String words = "I pray to " + Names.title(god.name()) + ", " + Gods.title(god) + ". ";
		return words + nearest(player, story, god.id(), home).map(temple -> {
			BlockPos altar = altarOf(temple);
			int dx = altar.getX() - player.getBlockX(), dz = altar.getZ() - player.getBlockZ();
			String name = Names.sentences(Names.within(nameOf(story, temple)));
			return temple.place().site().id() == home ? name + " is " + Compass.nearby(dx, dz) + "."
				: "The nearest altar is in " + story.history().siteName(temple.place().site().id()) + ", " + Compass.describe(dx, dz) + ".";
		}).orElse("There is no altar left that I know of.");
	}

	private static String nameOf(StoryLevel story, StoryLevel.PlacedPlot temple) {
		int site = temple.place().site().id();
		if (isTowns(story, temple) && hasChanged(story, site)) return "The temple of " + Creed.name(story.history(), faithIn(story, site));
		return temple.plot().name().isEmpty() ? "The temple" : temple.plot().name();
	}

	/** For the journal: each temple of a place, and what its god thinks of the player. */
	public static List<String> describe(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite place) {
		if (place.plan().fate().kind() != SiteFate.Kind.STANDING) {
			return List.of();
		}
		return templesOf(story, place).stream()
			.filter(temple -> !player.level().isLoaded(altarOf(temple)) || hasAltar(player.level(), altarOf(temple)))
			.flatMap(temple -> godOf(story, temple).stream().map(god ->
				Names.sentences(Names.within(nameOf(story, temple))) + " honors " + Names.title(god.name()) + ", " + Gods.title(god) + ", who "
					+ Faith.of(player, god.id()).describe(Faith.day(player.level())) + ".")).toList();
	}
}
