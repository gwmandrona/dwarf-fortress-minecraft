package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.society.Alarm;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Watches what the people of a town do, for the tests in the real client, and counts it. */
public final class PeopleScenes {
	/** What one second of one person looked like. */
	private static int seconds, panicking, running, walking, still, outside, turns, alarmed;
	private static final Map<Mob, Vec3> LAST = new HashMap<>(), HEADING = new HashMap<>();

	private PeopleScenes() {}

	/** The place of this race with the most people who have a name. */
	public static int largest(ServerLevel level, String race) {
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		return story.places().stream().filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(p.site())
				&& Goods.peopleOf(story.history(), p.site()).equals(race) && !story.plotsOf(p.site().id()).isEmpty())
			.max(Comparator.comparingInt(p -> story.residents().of(p.site().id()).size())).orElseThrow().site().id();
	}

	/** On the square, or this far from it, looking at its middle. */
	public static void square(ServerPlayer player, int site, int dx, int dz, int up) { GrowthScenes.lookAt(player, site, dx, dz, up); }

	/** In a corner of the first building of this kind. */
	public static boolean inside(ServerPlayer player, int site, TownPlan.Use use) {
		StoryLevel.PlacedPlot room = StoryModule.storyOf(player.level()).orElseThrow().plotsOf(site).stream().filter(p -> p.plot().use() == use).findFirst().orElse(null);
		if (room == null) return false;
		BlockPos middle = room.at(0, 1, 0);
		// The free spot farthest from the middle has the best view.
		BlockPos at = Drawings.floor(room.plot()).stream().map(f -> room.at(f[0], 1, f[1])).filter(f -> player.level().getBlockState(f).isAir() && player.level().getBlockState(f.above()).isAir())
			.max(Comparator.comparingDouble(f -> f.distSqr(middle))).orElse(room.at(room.plot().width() / 2 - 1, 1, room.plot().depth() / 2 - 1));
		player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(),
			(float) Math.toDegrees(Math.atan2(at.getX() - middle.getX(), middle.getZ() - at.getZ())), 12, true);
		return true;
	}

	public static List<Villager> people(ServerLevel level, int site) {
		StoryLevel.PlacedSite place = StoryModule.storyOf(level).orElseThrow().place(site).orElseThrow();
		int reach = place.plan().radius() + 16;
		return level.getEntitiesOfClass(Villager.class, new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach,
			place.centerX() + reach, level.getMaxY(), place.centerZ() + reach), Villager::isAlive);
	}

	public static void begin() {
		seconds = panicking = running = walking = still = outside = turns = alarmed = 0;
		LAST.clear();
		HEADING.clear();
	}

	/** Call once a second. */
	public static void look(ServerLevel level, int site) {
		for (Villager person : people(level, site)) {
			Vec3 before = LAST.put(person, person.position());
			if (before == null || person.isSleeping()) continue;
			seconds++;
			Vec3 step = person.position().subtract(before).multiply(1, 0, 1);
			if (person.getBrain().isActive(Activity.PANIC)) panicking++;
			if (Alarm.isAlarmed(person)) alarmed++;
			if (step.length() > 3.2) running++;
			else if (step.length() > 0.4) walking++;
			else still++;
			Vec3 heading = HEADING.get(person);
			if (step.length() > 0.4) {
				if (heading != null && heading.dot(step.normalize()) < -0.3) turns++;
				HEADING.put(person, step.normalize());
			}
			if (level.canSeeSky(person.blockPosition())) outside++;
		}
	}

	public static String report(ServerLevel level, int site, String when) {
		int all = Math.max(1, seconds);
		return String.format(Locale.ROOT, "PEOPLE %s: %d here, %d asleep, panic %d%%, alarmed %d%%, run %d%%, walk %d%%, still %d%%, outside %d%%, turned back %d per 100 steps, tick %.2f ms", when, people(level, site).size(), people(level, site).stream().filter(Villager::isSleeping).count(),
			100 * panicking / all, 100 * alarmed / all, 100 * running / all, 100 * walking / all, 100 * still / all, 100 * outside / all, 100 * turns / Math.max(1, running + walking),
			level.getServer().getAverageTickTimeNanos() / 1e6);
	}

	/** Brings traders and their guards to the square of this town. */
	public static boolean market(ServerPlayer player) {
		player.level().getGameRules().set(HistoryRules.CARAVANS, true, player.level().getServer());
		Caravans caravans = StoryModule.livingOf(player.level()).orElseThrow().caravans();
		caravans.quiet = true;
		if (!caravans.summon(player)) return false;
		caravans.all().forEach(c -> {
			c.holdup = null;
			c.travelled = c.way.length() - 7;
		});
		return true;
	}

	public static List<Mob> soldiers(ServerLevel level, int site) {
		StoryLevel.PlacedSite place = StoryModule.storyOf(level).orElseThrow().place(site).orElseThrow();
		return level.getEntitiesOfClass(Mob.class, new AABB(new BlockPos(place.centerX(), place.gateY(), place.centerZ())).inflate(90), m -> m.isAlive() && MobRoles.of(m) == Role.SOLDIER);
	}

	public static boolean raid(ServerPlayer player, int site) { return StoryModule.livingOf(player.level()).orElseThrow().raidNow(site); }

	/** Someone to look at from close by, who stands still in front of the player. */
	public static void pose(Mob mob, ServerPlayer player) {
		((MobAccessor) mob).dfworlds$goals().removeAllGoals(goal -> true);
		mob.setNoAi(true);
		float yaw = (float) Math.toDegrees(Math.atan2(mob.getX() - player.getX(), player.getZ() - mob.getZ()));
		mob.snapTo(mob.getX(), mob.getY(), mob.getZ(), yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
	}

	/** People of each race in a row, so that each can be seen from close by. */
	public static List<Mob> row(ServerPlayer player, BlockPos left, String race, int count) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		List<Mob> row = new ArrayList<>();
		for (var figure : story.world().figures()) {
			if (row.size() >= count) break;
			if (!figure.isAlive() || !figure.race().equalsIgnoreCase(race) || figure.name().isBlank()) continue;
			Mob mob = io.github.gwmandrona.dfworlds.creature.NamedCreatures.spawn(level, left.offset(row.size() * 2, 0, 0), figure);
			if (mob == null) continue;
			Stores.employ(level, mob, figure);
			pose(mob, player);
			row.add(mob);
		}
		return row;
	}
}
