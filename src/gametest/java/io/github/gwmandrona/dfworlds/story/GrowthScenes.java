package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.living.Events;
import java.util.Comparator;
import java.util.Set;
import java.util.function.IntPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Finds towns that changed, for the test in the real client. */
public final class GrowthScenes {
	private static final int YEARS = 200;

	private GrowthScenes() {}

	private static LivingWorld living(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow(); }

	private static StoryLevel.PlacedSite place(ServerLevel level, int site) { return living(level).story().place(site).orElseThrow(); }

	/** Lets time go by until settlers found a village, and tells which. */
	public static int untilVillage(ServerLevel level) {
		LivingWorld living = living(level);
		for (int season = 0; season < YEARS * 4; season++) {
			living.passNow(1);
			int year = living.story().year();
			for (StoryLevel.PlacedSite place : living.story().places()) {
				if (living.story().isVillage(place.site()) && living.since().stream().anyMatch(e -> e.isType(Events.FOUNDED) && e.year() == year && History.id(e, History.SITE) == place.site().id())
					// Goblins do not build by hand, so there would be nobody to look at.
					&& living.story().residents().of(place.site().id()).stream().anyMatch(NamedCreatures::isCitizen)) return place.site().id();
			}
		}
		throw new IllegalStateException("Nobody founds a village");
	}

	/** Lets time go by until a town that stands in the open has a wall. The largest one, if there are several. */
	public static int untilWalled(ServerLevel level) {
		LivingWorld living = living(level);
		for (int season = 0; season < YEARS * 4; season++) {
			living.passNow(1);
			StoryLevel story = living.story();
			var town = living.walled().stream().map(id -> story.place(id).orElseThrow()).filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !story.isVillage(p.site())
				&& SiteFate.lookOf(story.history(), p.site()) == SiteFate.Kind.STANDING).max(Comparator.comparingInt(p -> living.population().getOrDefault(p.site().id(), 0)));
			if (town.isPresent() && season > 24) return town.get().site().id();
		}
		throw new IllegalStateException("Nobody builds a wall");
	}

	/** Puts the player over a site, looking at its middle. Negative numbers are north and west of it. */
	public static void lookAt(ServerPlayer player, int site, int dx, int dz, int up) {
		StoryLevel.PlacedSite place = place(player.level(), site);
		look(player, new BlockPos(place.centerX(), living(player.level()).story().dry().at(place.centerX(), place.centerZ()), place.centerZ()), dx, dz, up);
	}

	private static void look(ServerPlayer player, BlockPos at, int dx, int dz, int up) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		int ground = living(player.level()).story().dry().at(at.getX() + dx, at.getZ() + dz);
		double y = Math.max(at.getY(), ground) + up, down = y + player.getEyeHeight() - at.getY() - 2;
		player.teleportTo(player.level(), at.getX() + dx + 0.5, y, at.getZ() + dz + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)), (float) Math.toDegrees(Math.atan2(down, Math.hypot(dx, dz))), true);
	}

	/** Looks at the front of the first house that is being built, from where there is a clear view. */
	public static void lookAtWork(ServerPlayer player, int site) {
		BlockPos front = work(player.level(), site).south(5);
		for (int[] from : new int[][] {{5, 8}, {-5, 8}, {8, 5}, {-8, 5}, {0, 10}, {6, 12}, {-6, 12}}) {
			look(player, front, from[0], from[1], 3);
			if (player.level().noCollision(player.getBoundingBox().inflate(1)) && player.level().clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(front.above()),
				ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return;
		}
	}

	private static BlockPos work(ServerLevel level, int site) {
		StoryLevel story = living(level).story();
		GrowthData.Town town = GrowthData.of(level).town(site);
		int lot = town.houses.entrySet().stream().filter(e -> e.getValue() >= 0).findFirst().orElseThrow().getKey();
		return story.onSurface(place(level, site), Expansion.lots(story.built().place(site).orElse(place(level, site)).plan(), story.isVillage(place(level, site).site())).get(lot)).at(0, 1, 0);
	}

	public static void lookAtGate(ServerPlayer player, int site, int away, int up) {
		int[] gate = TownWall.gates(GrowthData.of(player.level()).town(site).rings).get(2);
		StoryLevel.PlacedSite place = place(player.level(), site);
		int x = place.centerX() + gate[0], z = place.centerZ() + gate[1];
		look(player, new BlockPos(x, living(player.level()).story().dry().at(x, z), z), away / 3, away, up);
	}

	public static String state(ServerLevel level, int site) {
		GrowthData.Town town = GrowthData.of(level).town(site);
		return place(level, site).site().type() + " with " + living(level).population().get(site) + " people, houses " + town.houses + ", wall " + town.rings + " " + town.wall + ", deserted " + town.deserted.size();
	}

	/** For the log, if nobody comes to work. */
	public static String people(ServerLevel level, int site) {
		BlockPos work = work(level, site);
		return "Work at " + work.toShortString() + ", people " + level.getEntitiesOfClass(Villager.class, new AABB(work).inflate(80), v -> true).stream()
			.map(v -> v.blockPosition().toShortString() + " " + v.entityTags() + " " + v.isSleeping() + v.isBaby()).toList();
	}

	public static boolean isBegun(ServerLevel level, int site) { return !GrowthData.of(level).town(site).houses.isEmpty() && GrowthData.of(level).town(site).time > 0; }
	public static boolean isWalled(ServerLevel level, int site) { return GrowthData.of(level).town(site).rings > 0; }
	public static void hurry(ServerLevel level, int site, int steps) { living(level).growing().hurry(site, steps); }
	/** What blocks the streets of a town, or an empty string. */
	public static String blocked(ServerLevel level, int site) {
		try {
			StoryGameTest.checkStreets(level, living(level).story(), place(level, site));
			return "";
		} catch (IllegalStateException e) {
			return e.getMessage();
		}
	}

	/** In which towns guilds build houses. Nowhere, unless a test wants it. */
	public static void letGuildsBuild(IntPredicate where) { Growing.guildsBuild = where; }

	/** Forgets the houses of guilds in a town. Their blocks stay. */
	public static void forgetGuildHouses(ServerLevel level, int site) {
		GrowthData.of(level).town(site).houses.keySet().removeIf(house -> house >= Growing.GUILDS && house < Growing.GUILDS + Expansion.GUILD_LOTS * io.github.gwmandrona.dfworlds.guild.Craft.values().length);
		living(level).townsChanged();
	}

	public static void pass(ServerLevel level, int seasons) { living(level).passNow(seasons); }

	public static boolean hasBuilders(ServerLevel level, int site) {
		return !level.getEntitiesOfClass(Villager.class, new AABB(work(level, site)).inflate(12), v -> v.entityTags().contains("dfworlds.builder")).isEmpty();
	}
}
