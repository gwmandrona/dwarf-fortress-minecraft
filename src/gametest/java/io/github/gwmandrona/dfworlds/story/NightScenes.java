package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.NightDangers;
import io.github.gwmandrona.dfworlds.night.Experiment;
import io.github.gwmandrona.dfworlds.night.NightForms;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the client test needs from this package. */
public final class NightScenes {
	private NightScenes() {}

	private static NightHunts nights(ServerPlayer player) { return StoryModule.livingOf(player.level()).orElseThrow().nights(); }

	/** Four trolls, a bogeyman and an experiment of each sort. */
	public static List<Form> forms() {
		List<Form> forms = new ArrayList<>();
		for (long seed : new long[] {3, 14, 159, 2653}) forms.add(NightForms.troll(seed));
		forms.add(NightForms.bogeyman(7));
		for (Experiment.Sort sort : Experiment.Sort.values()) if (sort != Experiment.Sort.PERSON) forms.add(NightForms.experiment(sort.ordinal() * 31L, sort, Set.of()));
		return forms;
	}

	public static String send(ServerPlayer player, String what) { return nights(player).tryOut(player, what); }

	public static Mob troll(ServerPlayer player) { return nights(player).body(); }

	public static boolean carries(ServerPlayer player) { return troll(player) != null && troll(player).getFirstPassenger() != null; }

	/** Where everyone is, for when it goes wrong. */
	public static String state(ServerPlayer player) { return nights(player).state(); }

	/** Puts the player a few steps away from it, looking at it. */
	public static void watch(ServerPlayer player, Entity what, double distance) {
		ServerLevel level = player.level();
		BlockPos ground = what.blockPosition();
		for (int i = 0; i < 24; i++) {
			// The first side from which nothing is in the way.
			double turn = Math.toRadians(what.getYRot() + 40 + i * 15), dx = -Math.sin(turn) * distance, dz = Math.cos(turn) * distance;
			ground = BlockPos.containing(what.getX() + dx, what.getY(), what.getZ() + dz);
			Vec3 eyes = Vec3.atBottomCenterOf(ground).add(0, 2.1, 0);
			if (level.getBlockState(ground).isAir() && level.getBlockState(ground.above(2)).isAir()
				&& level.clip(new ClipContext(eyes, what.getEyePosition(), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) break;
		}
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(level, ground.getX() + 0.5, ground.getY() + 0.5, ground.getZ() + 0.5, Set.of(), 0, 0, true);
		player.lookAt(EntityAnchorArgument.Anchor.EYES, what.getEyePosition());
	}

	public static void bogeymen(ServerPlayer player) { NightDangers.sendBogeymen(player); }

	/** Open land where experiments roam. */
	public static BlockPos haunt(ServerPlayer player) {
		return WildsScenes.land(player.level(), biome -> !biome.contains("ocean"), tile -> nights(player).experiments().near(tile).isPresent());
	}

	public static Entity nearest(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Behemoth.class, player.getBoundingBox().inflate(50)).stream().min(java.util.Comparator.comparingDouble(b -> b.distanceTo(player))).orElse(null);
	}
}
