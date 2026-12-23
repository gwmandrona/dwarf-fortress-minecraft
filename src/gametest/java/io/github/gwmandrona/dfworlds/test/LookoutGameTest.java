package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.ui.Lookout;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;

/** Checks whom the mini-map and the compass give away. */
public class LookoutGameTest {
	private static Sighting.Kind kindOf(Entity entity, ServerPlayer player) {
		return Lookout.look(player).stream().filter(s -> s.entityId() == entity.getId()).map(Sighting::kind).findFirst().orElse(null);
	}

	private static void face(ServerPlayer player, Entity entity) {
		player.lookAt(EntityAnchorArgument.Anchor.EYES, entity.getEyePosition());
	}

	private static void turnAway(ServerPlayer player, Entity entity) {
		face(player, entity);
		player.setYRot(player.getYRot() + 180);
		player.setYHeadRot(player.getYRot());
	}

	@GameTest(maxTicks = 400)
	public void enemiesStayHiddenUntilSeen(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		// The test hall can be dark.
		player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1000));
		Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.HUSK, 6, 1, 6);
		turnAway(player, zombie);
		helper.assertTrue(kindOf(zombie, player) == null, "An enemy behind the player shows");
		for (int y = 1; y < 4; y++) {
			for (int i = 0; i < 8; i++) {
				helper.setBlock(i, y, 4, Blocks.STONE);
			}
		}
		face(player, zombie);
		helper.assertTrue(kindOf(zombie, player) == null, "An enemy behind a wall shows");
		for (int y = 1; y < 4; y++) {
			for (int i = 0; i < 8; i++) {
				helper.setBlock(i, y, 4, Blocks.AIR);
			}
		}
		helper.assertTrue(kindOf(zombie, player) == Sighting.Kind.ENEMY, "An enemy in plain sight does not show");
		turnAway(player, zombie);
		helper.assertTrue(kindOf(zombie, player) == Sighting.Kind.ENEMY, "The player forgot an enemy at once");
		helper.runAfterDelay(210, () -> {
			turnAway(player, zombie);
			helper.assertTrue(kindOf(zombie, player) == null, "The player never forgets");
			player.setLastHurtByMob(zombie);
			helper.assertTrue(kindOf(zombie, player) == Sighting.Kind.ENEMY, "The player does not know who hurt them");
			helper.succeed();
		});
	}

	@GameTest
	public void peopleShowUnlessTheyAreEnemies(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1000));
		Mob villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 2);
		Mob cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 5, 1, 5);
		Mob soldier = NamedCreatures.spawnSoldier(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 5)), null, 81, "HUMAN");
		soldier.setNoAi(true);
		turnAway(player, villager);
		helper.assertTrue(kindOf(villager, player) == Sighting.Kind.PERSON, "A villager does not show");
		helper.assertTrue(kindOf(cow, player) == null, "A cow shows");
		helper.assertTrue(kindOf(soldier, player) == Sighting.Kind.PERSON, "A neutral soldier is no person");
		Standing.change(player, MobRoles.civilizationOf(soldier), -100);
		face(player, soldier);
		helper.assertTrue(kindOf(soldier, player) == Sighting.Kind.ENEMY, "An enemy soldier passes for a friend");
		helper.succeed();
	}
}
