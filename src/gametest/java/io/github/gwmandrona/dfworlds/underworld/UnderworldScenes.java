package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.terrain.Spire;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Moves the player from one place to the next, for the test in the real client. */
public final class UnderworldScenes {
	private UnderworldScenes() {
	}

	private static Spire spire(ServerPlayer player) {
		return ExportTerrain.of(player.level()).orElseThrow().terrain().spireNear(player.getBlockX(), player.getBlockZ(), 2000).orElseThrow();
	}

	private static UnderworldData.Gate gate(ServerPlayer player) {
		return UnderworldData.of(Underworld.landOf(player.level())).gates().getFirst();
	}

	private static void put(ServerPlayer player, ServerLevel level, double x, double y, double z, float yaw, float pitch) {
		player.teleportTo(level, x, y, z, Set.of(), yaw, pitch, true);
	}

	private static void fly(ServerPlayer player, boolean flying) {
		player.getAbilities().flying = flying;
		player.onUpdateAbilities();
	}

	private static ServerLevel below(ServerPlayer player) {
		return player.level().getServer().getLevel(Underworld.KEY);
	}

	public static void besideSpire(ServerPlayer player) {
		player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, true, false));
		player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, true, false));
		fly(player, true);
		Spire spire = spire(player);
		// A tunnel to look through.
		BlockPos.betweenClosed(new BlockPos(spire.x() - 1, -191, spire.z() + 4), new BlockPos(spire.x() + 1, -188, spire.z() + 9))
			.forEach(pos -> player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
		put(player, player.level(), spire.x() + 0.5, -191, spire.z() + 6.5, 180, -5);
	}

	/** From above, as a miner would. */
	public static void digToTheRoot(ServerPlayer player) {
		Spire spire = spire(player);
		for (int y = Spire.TOP; y >= Spire.ROOT; y--) {
			BlockPos pos = new BlockPos(spire.x(), y, spire.z());
			if (!player.level().getBlockState(pos).isAir()) {
				player.gameMode.destroyBlock(pos);
			}
		}
		fly(player, false);
		put(player, player.level(), spire.x() + 0.5, Spire.ROOT, spire.z() + 0.5, 180, 60);
	}

	public static void digThrough(ServerPlayer player) {
		player.gameMode.destroyBlock(new BlockPos(spire(player).x(), Spire.ROOT - 1, spire(player).z()));
	}

	public static void stepOff(ServerPlayer player) {
		player.setGameMode(GameType.SURVIVAL);
		Hosts.quietFor(player, 100_000);
		Shaft shaft = gate(player).shaft;
		put(player, player.level(), shaft.x() + 1.5, shaft.top() - 2, shaft.z() + 0.5 - shaft.side(), 90, 40);
	}

	public static boolean isBelow(ServerPlayer player) {
		return Underworld.is(player.level());
	}

	public static void overlook(ServerPlayer player) {
		player.setGameMode(GameType.CREATIVE);
		fly(player, true);
		// What anyone sees, without a potion.
		player.removeAllEffects();
		UnderworldData.Gate gate = gate(player);
		float yaw = (float) Math.toDegrees(Math.atan2(gate.shaft.x() - gate.keep.getX(), gate.keep.getZ() - gate.shaft.z()));
		put(player, below(player), gate.shaft.x() + 0.5, gate.keep.getY() + 32, gate.shaft.z() + 0.5 + 8 * gate.shaft.side(), yaw, 22);
	}

	public static void beforeKeep(ServerPlayer player) {
		UnderworldData.Gate gate = gate(player);
		Direction front = Direction.getApproximateNearest(gate.shaft.x() - gate.keep.getX(), 0, gate.shaft.z() - gate.keep.getZ());
		BlockPos at = gate.keep.relative(front, Keep.RADIUS + 12);
		put(player, below(player), at.getX() + 0.5, at.getY() + 9, at.getZ() + 0.5, front.getOpposite().toYRot(), 20);
	}

	public static void callLord(ServerPlayer player) {
		UnderworldData.Gate gate = gate(player);
		Direction front = Direction.getApproximateNearest(gate.shaft.x() - gate.keep.getX(), 0, gate.shaft.z() - gate.keep.getZ());
		BlockPos at = gate.keep.relative(front, 6);
		put(player, below(player), at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5, front.getOpposite().toYRot(), 5);
		ServerLevel land = Underworld.landOf(player.level());
		Hosts.rise(below(player), land, UnderworldData.of(land), gate);
	}

	public static void toLadder(ServerPlayer player) {
		fly(player, false);
		Shaft shaft = gate(player).shaft;
		BlockPos rung = shaft.ladder(105);
		put(player, below(player), rung.getX() + 0.5, rung.getY(), rung.getZ() + 0.5, shaft.side() < 0 ? 180 : 0, 0);
	}

	/** On open land some way from the shaft. */
	public static void atSurface(ServerPlayer player) {
		ServerLevel land = player.level();
		var terrain = ExportTerrain.of(land).orElseThrow().terrain();
		Shaft shaft = gate(player).shaft;
		for (int reach = 0; reach < 600; reach += 32) {
			for (Direction way : Direction.Plane.HORIZONTAL) {
				int x = shaft.x() + way.getStepX() * reach;
				int z = shaft.z() + way.getStepZ() * reach;
				if (!terrain.column(x, z).isWater()) {
					put(player, land, x + 0.5, terrain.column(x, z).surfaceY() + 1, z + 0.5, 0, 10);
					return;
				}
			}
		}
		throw new IllegalStateException("No dry land near the shaft");
	}

	public static void hunt(ServerPlayer player) {
		for (int i = 0; i < 20 && Hosts.hunt(player.level(), player) == 0; i++) {
			// The ground differs from place to place, so not every try finds room.
		}
	}

	public static boolean isHunted(ServerPlayer player) {
		return !player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60), m -> m.entityTags().contains(NamedCreatures.FIEND_TAG)).isEmpty();
	}
}
