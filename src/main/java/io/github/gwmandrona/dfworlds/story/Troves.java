package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** The part of history in what enemies carry. */
public final class Troves {
	private Troves() {}

	/**
	 * An artifact that is nowhere else in the world: one that history lost, or else one it never heard of. That the player
	 * won it goes into the history books. Empty if history stands still here.
	 *
	 * @param foe who had it, such as "a goblin"
	 */
	public static Optional<ItemStack> unique(ServerLevel level, ServerPlayer player, String foe, RandomGenerator random) {
		LivingWorld living = StoryModule.livingOf(level).orElse(null);
		if (living == null) return Optional.empty();
		List<Integer> lost = lost(level, living);
		int known = lost.isEmpty() || random.nextBoolean() ? -1 : lost.get(random.nextInt(lost.size()));
		return living.win(known, foe, Legends.nameOf(player)).map(artifact -> {
			living.upkeep().placed(artifact.id());
			return Relics.create(level, artifact, living.story().history());
		});
	}

	/** Artifacts that nobody has, that lie nowhere, and that nobody is looking for. */
	private static List<Integer> lost(ServerLevel level, LivingWorld living) {
		LivingData data = LivingData.of(level);
		Set<Integer> wanted = living.story().questMaker().open(StoryData.of(level).deeds()).stream().filter(q -> q.kind() == Quest.Kind.RECOVER_ARTIFACT)
			.map(Quest::targetId).collect(Collectors.toSet());
		return living.story().world().artifacts().stream().filter(a -> a.holderId() < 0 && a.siteId() < 0 && !a.name().isBlank())
			.map(Artifact::id).filter(id -> !wanted.contains(id) && !data.treasures().contains(id) && !data.gifts().containsKey(id)).toList();
	}

	/** Who had it before: somebody who was killed near here. Empty if nobody was. */
	public static Optional<String> past(ServerLevel level, BlockPos pos, RandomGenerator random) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null) return Optional.empty();
		History history = story.history();
		return story.places().stream().sorted(Comparator.comparingInt(p -> p.distance(pos.getX(), pos.getZ()))).limit(12)
			.map(place -> history.eventsAt(place.site().id()).stream().filter(e -> e.isType("hf died") && History.id(e, History.SLAYER) >= 0).toList())
			.filter(deaths -> !deaths.isEmpty()).findFirst().map(deaths -> {
				HistoricalEvent death = deaths.get(random.nextInt(deaths.size()));
				return "Carried by " + history.figureName(History.id(death, "hfid")) + " until " + history.figureName(History.id(death, History.SLAYER))
					+ " killed them near " + history.siteName(History.id(death, History.SITE)) + " in the year " + death.year() + ".";
			});
	}

	/** True for somebody history knows by name. */
	public static boolean isKnown(Entity entity) { return Inhabitants.figureId(entity) >= 0; }

	/** Whose coins they carry, or an empty string. */
	public static String people(ServerLevel level, int civ) {
		return civ < 0 ? "" : StoryModule.storyOf(level).filter(s -> s.world().entity(civ) != null).map(s -> Names.title(s.history().entityName(civ))).orElse("");
	}

	/** Lines that fit on the screen. */
	public static List<String> lines(String text) { return Masterwork.lines(text); }
}
