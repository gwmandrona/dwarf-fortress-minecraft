package io.github.gwmandrona.dfworlds.creature;

import static io.github.gwmandrona.dfworlds.creature.BeastScenes.FLOOR;

import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Move;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;

/** Sets up legendary monsters for tests and pictures. */
public final class LegendaryScenes {
	private LegendaryScenes() {
	}

	public static LegendaryBeast place(ServerLevel level, BlockPos pos, Breed breed, int twist, boolean still) {
		LegendaryBeast beast = LegendaryBeast.TYPE.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		beast.setBreed(breed, twist);
		beast.setNoAi(still);
		beast.setPersistenceRequired();
		level.addFreshEntity(beast);
		return beast;
	}

	private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), x, y, z, Set.of(), yaw, pitch, true);
	}

	private static void meadow(ServerPlayer player) {
		BeastScenes.clear(player);
		for (BlockPos step : BlockPos.betweenClosed(-22, FLOOR, -6, 22, FLOOR, 24)) player.level().setBlockAndUpdate(step, Blocks.GRASS_BLOCK.defaultBlockState());
	}

	/** One of them from close by, turned a little, with a villager beside it to show its size. */
	public static void portrait(ServerPlayer player, Breed breed, int twist) {
		meadow(player);
		LegendaryBeast beast = place(player.level(), new BlockPos(0, FLOOR + 1, 6), breed, twist, true);
		beast.setYRot(145);
		beast.setYBodyRot(145);
		beast.setYHeadRot(155);
		Mob villager = EntityTypes.VILLAGER.create(player.level(), null, new BlockPos(-4, FLOOR + 1, 5), EntitySpawnReason.EVENT, false, false);
		villager.setNoAi(true);
		villager.setYRot(180);
		villager.setYBodyRot(180);
		villager.setYHeadRot(180);
		player.level().addFreshEntity(villager);
		look(player, 0, FLOOR + 1.6, breed == Breed.DRAGON || breed == Breed.HYDRA ? -4 : -2.5, 0, breed.height() > 4 ? -6 : 2);
	}

	/** Two of them side by side. */
	public static void pair(ServerPlayer player, Breed left, Breed right) {
		meadow(player);
		int i = 0;
		for (Breed breed : new Breed[] {left, right}) {
			LegendaryBeast beast = place(player.level(), new BlockPos(4 - 8 * i++, FLOOR + 1, 7), breed, 3, true);
			beast.setYRot(165);
			beast.setYBodyRot(165);
			beast.setYHeadRot(170);
		}
		look(player, 0, FLOOR + 1.6, -4, 0, -4);
	}

	/** One of them against an iron golem, for as long as it takes to use this move. */
	public static void fight(ServerPlayer player, Breed breed, Move move) {
		meadow(player);
		boolean far = move.nearest() > 0 || move == Move.SNATCH;
		LegendaryBeast beast = place(player.level(), new BlockPos(far ? 6 : 2, FLOOR + 1, 8), breed, 1, false);
		beast.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		Mob prey = (move == Move.SNATCH ? EntityTypes.VILLAGER : EntityTypes.IRON_GOLEM).create(player.level(), null, new BlockPos(far ? -6 : -2, FLOOR + 1, 8), EntitySpawnReason.EVENT, false, false);
		prey.setNoAi(true);
		player.level().addFreshEntity(prey);
		beast.setTarget(prey);
		look(player, 0, FLOOR + 3.5, move == Move.SNATCH ? -9 : -5, 0, move == Move.SNATCH ? -10 : 5);
	}

	/** True once the one in the scene has begun this move. */
	public static boolean isDoing(ServerPlayer player, Move move) {
		return player.level().getEntitiesOfClass(LegendaryBeast.class, player.getBoundingBox().inflate(60)).stream().anyMatch(beast -> beast.move() == move);
	}
}
