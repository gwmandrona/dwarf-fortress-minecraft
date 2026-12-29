package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;

/** Works in a town for the test in a real client. */
public final class JobScenes {
	private JobScenes() {
	}

	private static Town town(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> Town.of(player.level(), story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && Evenings.tavernOf(t).isPresent() && TownPlan.hasTradingHall(t.place().site())).findFirst().orElseThrow();
	}

	private static void move(ServerPlayer player, BlockPos to, float yaw) {
		player.teleportTo(player.level(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), yaw, 0, true);
	}

	public static void arrive(ServerPlayer player) {
		Town town = town(player);
		int x = town.place().centerX() + 3, z = town.place().centerZ();
		player.level().getChunk(x >> 4, z >> 4);
		move(player, player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)), 0);
	}

	/** The body of whoever hands out this work, or null if they are not there yet. */
	public static UUID boss(ServerPlayer player, String job) {
		Town town = town(player);
		int boss = Bosses.of(town, Job.valueOf(job)).orElseThrow().id();
		return bodies(player, town).stream().filter(v -> Inhabitants.figureId(v) == boss).findFirst().map(Villager::getUUID).orElse(null);
	}

	private static List<? extends Villager> bodies(ServerPlayer player, Town town) {
		return new Shift(player, town, null, null).bodies();
	}

	public static List<String> openings(ServerPlayer player) {
		return Jobs.openings(town(player)).stream().map(Job::name).toList();
	}

	/** Gives this work to the player, whether or not the town looks for it today. */
	public static void give(ServerPlayer player, String job, String kind) {
		Town town = town(player);
		Job which = Job.valueOf(job);
		HistoricalFigure boss = Bosses.of(town, which).orElseThrow();
		Draft draft = null;
		for (int seed = 0; draft == null; seed++) {
			draft = Offers.of(which, Rank.JOURNEYMAN, Jobs.describe(town), new Random(seed)).stream().filter(d -> d.kind().name().equals(kind)).findFirst().orElse(null);
		}
		Assignment task = Assignment.of(job + ":" + kind, draft, Pay.of(draft, 4, Rank.JOURNEYMAN, 1));
		task = Work.of(task).begin(player, town, Work.of(task).plan(town, boss, task, new Random(5)));
		new Shift(player, town, new Post(which, town.id(), Optional.empty()), task).save(task);
	}

	public static void enterTavern(ServerPlayer player) {
		StoryLevel.PlacedPlot tavern = Evenings.tavernOf(town(player)).orElseThrow();
		BlockPos in = Evenings.seats(player.level(), tavern).stream().min(java.util.Comparator.comparingDouble(s -> s.distSqr(tavern.at(0, 1, tavern.plot().depth() / 2 - 2)))).orElseThrow();
		BlockPos middle = tavern.at(0, 1, 0);
		move(player, in, (float) Math.toDegrees(Math.atan2(in.getX() - middle.getX(), middle.getZ() - in.getZ())));
	}

	/** A guest who has ordered, or null. */
	public static UUID guest(ServerPlayer player) {
		Town town = town(player);
		return bodies(player, town).stream().filter(v -> v.entityTags().contains(Evenings.GUEST_TAG)
			&& Jobs.greet(player, town.story().world().figure(Inhabitants.figureId(v))) != null).findFirst().map(Villager::getUUID).orElse(null);
	}

	/** Where the task leads next. */
	public static void goToWork(ServerPlayer player, int before) {
		BlockPos goal = Jobs.goals(player).values().iterator().next();
		player.level().getChunk(goal.getX() >> 4, goal.getZ() >> 4);
		move(player, player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, goal.offset(0, 0, -before)), 0);
	}

	/** The outlaw's body, or null. */
	public static UUID outlaw(ServerPlayer player) {
		Post post = JobData.of(player.level()).worker(player.getUUID()).post(Job.BOUNTY_HUNTER).orElseThrow();
		String id = post.task().map(t -> t.note("outlaw:")).orElse(null);
		return id == null ? null : UUID.fromString(id);
	}

	/** One blow short of giving up. */
	public static void beat(ServerPlayer player) {
		Mob outlaw = (Mob) player.level().getEntity(outlaw(player));
		outlaw.setHealth(9);
		outlaw.hurtServer(player.level(), player.damageSources().playerAttack(player), 2);
	}

	public static boolean isBound(ServerPlayer player) {
		return JobData.of(player.level()).worker(player.getUUID()).post(Job.BOUNTY_HUNTER).flatMap(Post::task).filter(t -> t.notes().contains("bound")).isPresent();
	}

	/** Nobody waits for the player any more. */
	public static void dropTavern(ServerPlayer player) {
		for (Job job : Job.values()) {
			if (job != Job.BOUNTY_HUNTER) {
				Jobs.quit(player, StoryModule.storyOf(player.level()).orElseThrow(), job);
			}
		}
	}

	public static int tasks(ServerPlayer player) {
		return (int) JobData.of(player.level()).worker(player.getUUID()).posts().stream().filter(p -> p.task().isPresent()).count();
	}

	/** For the page about work. */
	public static void remember(ServerPlayer player) {
		JobData data = JobData.of(player.level());
		data.earn(player.getUUID(), Job.MINER, 17);
		data.earn(player.getUUID(), Job.INNKEEPER, 6);
	}
}
