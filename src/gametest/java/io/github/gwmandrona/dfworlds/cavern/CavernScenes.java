package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Moves the player from one place to the next, for the test in the real client. */
public final class CavernScenes {
	private static final int STAGE = 250;
	private static Tribe tribe;

	private CavernScenes() {
	}

	private static void fly(ServerPlayer player, boolean flying) {
		player.getAbilities().flying = flying;
		player.onUpdateAbilities();
	}

	private static DfTerrain terrain(ServerPlayer player) {
		return ExportTerrain.of(player.level()).orElseThrow().terrain();
	}

	public static void toCamp(ServerPlayer player, int layer) {
		player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, true, false));
		tribe = CavernCommands.visit(player, layer);
		if (tribe == null) {
			throw new IllegalStateException("No camp in layer " + layer);
		}
		fly(player, true);
		player.setDeltaMovement(0, 0, 0);
		player.teleportTo(player.level(), player.getX(), player.getY() + 1.5, player.getZ(), Set.of(), player.getYRot(), 12, true);
		player.getInventory().clearContent();
	}

	public static boolean isSettled(ServerPlayer player) {
		TribeData.Fate fate = TribeData.of(player.level()).fate(tribe.key());
		if (fate != null && !fate.camp) {
			// Something was in their way, such as the stairs of a mountain hall.
			toCamp(player, tribe.layer());
			return false;
		}
		return fate != null && Tribes.people(player.level(), tribe).size() >= tribe.size();
	}

	/** For when that takes too long. */
	public static String describe(ServerPlayer player) {
		TribeData.Fate fate = TribeData.of(player.level()).fate(tribe.key());
		return tribe + " with the player at " + player.position() + (fate == null ? ", not settled, land loaded: " + CampBuilder.isLoaded(player.level(), tribe)
			: ", " + fate.alive + " alive, near the camp: " + Tribes.people(player.level(), tribe).stream().map(Mob::position).toList());
	}

	/** Where most grows. */
	public static void toGrowth(ServerPlayer player, int layer) {
		DfTerrain terrain = terrain(player);
		player.getInventory().clearContent();
		int[] best = null;
		int most = 0;
		for (int x = -12; x < 12; x++) {
			for (int z = -12; z < 12; z++) {
				int chunkX = tribe.x() + x * 24 >> 4;
				int chunkZ = tribe.z() + z * 24 >> 4;
				int grown = (int) terrain.newGrowth(chunkX, chunkZ).stream().filter(change -> terrain.cavernLayerAt(change.x(), change.y(), change.z()) == layer).count();
				if (grown > most) {
					// Somewhere to look at it from.
					for (int k = 0; k < 24; k++) {
						int px = chunkX * 16 + 8 + (int) (Math.cos(k * Math.PI / 12) * 16);
						int pz = chunkZ * 16 + 8 + (int) (Math.sin(k * Math.PI / 12) * 16);
						if (terrain.cavernFloor(layer, px, pz).isPresent() && terrain.cavernHeight(layer, px, pz) > 9) {
							most = grown;
							best = new int[] {px, pz, chunkX * 16 + 8, chunkZ * 16 + 8};
							break;
						}
					}
				}
			}
		}
		float yaw = (float) Math.toDegrees(Math.atan2(best[3] - best[1], best[2] - best[0])) - 90;
		fly(player, true);
		player.teleportTo(player.level(), best[0] + 0.5, terrain.cavernFloor(layer, best[0], best[1]).getAsInt() + 5, best[1] + 0.5, Set.of(), yaw, 8, true);
	}

	private static BlockPos stage(ServerPlayer player) {
		return new BlockPos(player.getBlockX() & ~15, STAGE, player.getBlockZ() & ~15);
	}

	/** Everyone in a row, high above the land. */
	public static void showPeoples(ServerPlayer player) {
		BlockPos stage = stage(player);
		ServerLevel level = player.level();
		for (BlockPos pos : BlockPos.betweenClosed(stage.offset(-14, -1, -4), stage.offset(14, -1, 12))) {
			level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
		}
		int place = 0;
		for (CavernPeople people : CavernPeople.values()) {
			Mob mob = CavernBodies.spawnTribesman(level, stage.offset(8 - 2 * place++, 0, 0), people, "none", place % 2 == 0);
			mob.setNoAi(true);
			mob.setYRot(0);
			mob.setYHeadRot(0);
			mob.setYBodyRot(0);
		}
		fly(player, true);
		player.teleportTo(level, stage.getX() + 0.5, STAGE + 0.6, stage.getZ() + 8, Set.of(), 180, 6, true);
	}

	public static void showBeasts(ServerPlayer player, List<CavernBeast> beasts) {
		ServerLevel level = player.level();
		BlockPos stage = stage(player);
		level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60), mob -> mob.getY() > STAGE - 5).forEach(Mob::discard);
		for (BlockPos pos : BlockPos.betweenClosed(stage.offset(-16, -1, -6), stage.offset(16, -1, 14))) {
			level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
		}
		double x = 12;
		for (CavernBeast beast : beasts) {
			double width = Math.max(1.4, CavernBodies.sizeOf(beast)[0]);
			x -= width / 2;
			Mob mob = CavernBodies.spawnBeast(level, stage.offset((int) Math.round(x), beast.flies() ? 1 : 0, 0), beast);
			mob.setNoAi(true);
			mob.setYRot(0);
			mob.setYHeadRot(0);
			mob.setYBodyRot(0);
			x -= width / 2 + 1.2;
		}
		fly(player, true);
		player.teleportTo(level, stage.getX() + 0.5, STAGE + 1.5, stage.getZ() + 12, Set.of(), 180, 6, true);
	}

	public static void plantField(ServerPlayer player) {
		BlockPos stage = stage(player);
		int row = 0;
		player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(60), mob -> mob.getY() > STAGE - 5).forEach(Mob::discard);
		for (String name : new String[] {"plump_helmet", "cave_wheat", "sweet_pod", "pig_tail", "dimple_cup", "quarry_bush"}) {
			for (int x = 0; x < 2; x++) {
				BlockPos at = stage.offset(5 - 2 * row + x, 0, 5);
				player.level().setBlockAndUpdate(at.below(), Blocks.MYCELIUM.defaultBlockState());
				player.level().setBlockAndUpdate(at, Block.byItem(CavernPlants.item(name)).defaultBlockState());
			}
			player.getInventory().setItem(row, new ItemStack(CavernPlants.item(name), 3));
			row++;
		}
		player.getInventory().setSelectedSlot(8);
		player.teleportTo(player.level(), stage.getX() + 1, STAGE + 0.6, stage.getZ() + 10, Set.of(), 180, 25, true);
	}

	/** Face to face with their elder, with something to give. */
	public static void talk(ServerPlayer player, int trust) {
		Mob elder = Tribes.people(player.level(), tribe).stream().filter(mob -> mob.getName().getString().endsWith("Elder")).findFirst().orElseThrow();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 5));
		fly(player, false);
		Direction side = Direction.Plane.HORIZONTAL.stream().filter(way -> player.level().noCollision(player.getBoundingBox().move(elder.position().subtract(player.position()))
			.move(way.getStepX() * 2, 0, way.getStepZ() * 2))).findFirst().orElse(Direction.NORTH);
		player.teleportTo(player.level(), elder.getX() + side.getStepX() * 2, elder.getY(), elder.getZ() + side.getStepZ() * 2, Set.of(), side.getOpposite().toYRot(), 5, true);
		Tribes.tie(player.level(), tribe, player).trust = trust;
		Tribes.greet(player, elder);
	}

	public static void ask(ServerPlayer player, String reply) {
		Mob elder = Tribes.people(player.level(), tribe).stream().filter(mob -> mob.getName().getString().endsWith("Elder")).findFirst().orElseThrow();
		Tribes.replied(player, elder, reply);
	}
}
