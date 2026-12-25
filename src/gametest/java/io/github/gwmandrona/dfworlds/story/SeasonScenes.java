package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.season.Seasons;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Turns the year and calls festivals, for the test in the real client. */
public final class SeasonScenes {
	private SeasonScenes() {}

	/** @param late true for the second half of the season */
	public static void turn(ServerPlayer player, Season season, boolean late) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		living.passNow(Math.floorMod(season.ordinal() - living.seasons(), 4));
		if (Season.of(living.seasons()) != season) throw new AssertionError("It is " + living.date());
		if (late && living.moment().half() == 0) LivingData.of(player.level()).addTicks(living.seasonTicks() / 2);
	}

	/** Goes on to a winter that is hard here, or one that is not. */
	public static void winter(ServerPlayer player, BlockPos at, boolean hard) {
		for (int year = 0; year < 30; year++) {
			turn(player, Season.WINTER, false);
			LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
			var tile = io.github.gwmandrona.dfworlds.wilds.Landscape.tileAt(player.level(), at.getX(), at.getZ());
			if (io.github.gwmandrona.dfworlds.season.Climate.isHard(player.level().getSeed(), living.story().year(), tile.x(), tile.y()) == hard) return;
			living.passNow(1);
		}
		throw new AssertionError("Every winter is the same");
	}

	public static boolean isDone(ServerLevel level, BlockPos middle, int chunks) {
		for (int x = -chunks; x <= chunks; x++) {
			for (int z = -chunks; z <= chunks; z++) {
				var chunk = level.getChunkSource().getChunkNow((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
				if (chunk == null || !Seasons.isDone(level, chunk)) return false;
			}
		}
		return true;
	}

	public static BlockPos middleOf(ServerPlayer player, int town) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return Spoils.ground(story, story.place(town).orElseThrow(), 0, 0);
	}

	/** A town in a land with a winter, close to the middle of the world. */
	public static int snowyTown(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return story.places().stream().filter(p -> p.site().type().equalsIgnoreCase("town") && !p.plan().underground() && !p.plan().fate().kind().ruined())
			.filter(p -> Seasons.hasWinter(player.level().getBiome(new BlockPos(p.centerX(), p.gateY(), p.centerZ()))))
			.min(java.util.Comparator.comparingDouble(p -> Math.hypot(p.centerX(), p.centerZ()))).orElseThrow().site().id();
	}

	public static void visit(ServerPlayer player, int town) {
		StoryLevel.PlacedSite place = StoryModule.storyOf(player.level()).orElseThrow().place(town).orElseThrow();
		player.teleportTo(player.level(), place.centerX() + 0.5, place.gateY() + 1, place.centerZ() + 0.5, Set.of(), 0, 0, true);
	}

	public static void celebrate(ServerPlayer player, int town) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		if (living.festivities().call(town).isEmpty()) throw new AssertionError("Nothing to celebrate: " + living.shortageAt(town));
	}

	/** Goes where nothing hides the pole of the festival, this far from it, and looks at a point this high above its foot. */
	public static void lookAtPole(ServerPlayer player, int town, int away, int up, int aim) {
		BlockPos pole = middleOf(player, town);
		ServerLevel level = player.level();
		Vec3 top = Vec3.atCenterOf(pole).add(0, 3, 0);
		for (int turn = 0; turn < 32; turn++) {
			double angle = Math.toRadians(20 + turn * 360 / 32.0), dx = Math.sin(angle) * away, dz = Math.cos(angle) * away, y = pole.getY() + up;
			Vec3 at = new Vec3(pole.getX() + 0.5 + dx, y, pole.getZ() + 0.5 + dz), eye = at.add(0, player.getEyeHeight(), 0), side = new Vec3(-dz, 0, dx).normalize().scale(2.5);
			if (!isClear(player, eye, top) || !isClear(player, eye, top.add(side)) || !isClear(player, eye, top.subtract(side)) || !level.noCollision(player.getType().getDimensions().makeBoundingBox(at).inflate(0.5, 0, 0.5))) continue;
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			player.teleportTo(level, at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)), (float) Math.toDegrees(Math.atan2(eye.y - pole.getY() - aim, away)), true);
			return;
		}
		throw new AssertionError("No view of the pole");
	}

	private static boolean isClear(ServerPlayer player, Vec3 from, Vec3 to) {
		var hit = player.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(to) < 1.5;
	}

	/** True while a rocket is on its way up. */
	public static boolean isRocketUp(ServerPlayer player) {
		return !player.level().getEntitiesOfClass(FireworkRocketEntity.class, player.getBoundingBox().inflate(64)).isEmpty();
	}

	public static void race(ServerPlayer player, int town) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		living.festivities().contests().enter(player, living.festivities().at(town).orElseThrow(), true);
		BlockPos start = Contests.corner(living.story(), living.story().place(town).orElseThrow(), 0);
		player.getAbilities().flying = false;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), start.getX() + 0.5, start.getY(), start.getZ() + 0.5, Set.of(), -70, 5, true);
	}
}
