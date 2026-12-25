package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.living.Events;
import java.util.Comparator;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

/** Makes a hero of the player and finds what is left of them, for the test in the real client. */
public final class LegendScenes {
	private LegendScenes() {}

	private static LivingWorld living(ServerPlayer player) { return StoryModule.livingOf(player.level()).orElseThrow(); }

	/** The player slew the worst beasts there are, in their hometown. Then a season passes. */
	public static void becomeAHero(ServerPlayer player) {
		StoryLevel story = living(player).story();
		int town = Origins.of(player).orElseThrow().siteId();
		story.world().figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f)).sorted(Comparator.comparing(f -> !f.race().equals("DRAGON"))).limit(3).toList()
			.forEach(f -> StoryData.of(player.level()).add(new Deed(Deed.Kind.SLEW, f.id(), town, story.year(), Legends.nameOf(player))));
		living(player).passNow(1);
		if (living(player).since().stream().noneMatch(e -> e.isType(Events.STATUE))) throw new IllegalStateException("Nobody wants a statue");
	}

	/** Puts the player in front of the first statue or grave, with nobody in the way. False if there is none yet. */
	public static boolean lookAt(ServerPlayer player, boolean grave) {
		LegendData.Monument monument = LegendData.of(player.level()).monuments().stream()
			.filter(m -> m.kind() == (grave ? LegendData.Kind.GRAVE : LegendData.Kind.STATUE)).findFirst().orElse(null);
		if (monument == null) return false;
		BlockPos at = monument.pos();
		boolean south = player.level().getBlockState(at.south()).is(net.minecraft.world.level.block.Blocks.OAK_WALL_SIGN);
		look(player, at, 2, south ? 5 : -5, 1);
		// Nobody stands in the picture.
		player.level().getEntitiesOfClass(Mob.class, new AABB(at).inflate(12), m -> true).forEach(Mob::discard);
		return true;
	}

	/** Puts the player next to who they were before. False if they are not here. */
	public static boolean lookAtLast(ServerPlayer player) {
		int figure = LegendData.of(player.level()).pastOf(player.getUUID()).getLast().figure();
		Mob body = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(120), m -> Inhabitants.figureId(m) == figure).stream().findFirst().orElse(null);
		if (body == null) return false;
		look(player, body.blockPosition(), 1, 2, 0);
		return true;
	}

	/** What the last character says when the next one asks for their things. */
	public static String askForThings(ServerPlayer player) {
		int figure = LegendData.of(player.level()).pastOf(player.getUUID()).getLast().figure();
		if (!Legends.keepsThingsFor(player, figure)) throw new IllegalStateException("They kept nothing");
		return Legends.handOver(player, figure);
	}

	public static String nameOf(ServerPlayer player) { return Legends.nameOf(player); }

	private static void look(ServerPlayer player, BlockPos at, int dx, int dz, int up) {
		ServerLevel level = player.level();
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		double down = up + player.getEyeHeight() - 1;
		player.teleportTo(level, at.getX() + dx + 0.5, at.getY() + up, at.getZ() + dz + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)), (float) Math.toDegrees(Math.atan2(down, Math.hypot(dx, dz))), true);
	}
}
