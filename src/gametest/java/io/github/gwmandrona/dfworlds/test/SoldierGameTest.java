package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.civilization;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Checks the fighters that take part in raids. */
public class SoldierGameTest {
	private static Mob soldier(GameTestHelper helper, int x, int z, int civ, String race) {
		return NamedCreatures.spawnSoldier(helper.getLevel(), helper.absolutePos(new BlockPos(x, 1, z)), null, civ, race);
	}

	@GameTest(maxTicks = 300)
	public void soldiersLeaveANeutralPlayerAloneUntilHit(GameTestHelper helper) {
		prepare(helper);
		// A civilization of its own, so soldiers in neighboring tests do not join in.
		Mob soldier = soldier(helper, 1, 1, 71, "HUMAN");
		ServerPlayer player = survivor(helper, 5.5, 5.5);
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(soldier.getTarget() == null, "The soldier attacks a stranger");
			soldier.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
			helper.assertValueEqual(0, Standing.of(player, 71), "standing after hitting a soldier");
		});
		helper.runAfterDelay(140, () -> {
			helper.assertTrue(soldier.getTarget() == null, "The soldier fights back after one blow");
			soldier.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
			helper.succeedWhen(() -> helper.assertTrue(soldier.getTarget() == player, "The soldier does not fight back"));
		});
	}

	/** Someone whose people are at war with theirs, but who has done nothing. */
	@GameTest(maxTicks = 400)
	public void soldiersWarnBeforeTheyFight(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 5.5, 5.5);
		Standing.change(player, 74, -50);
		Mob soldier = soldier(helper, 3, 3, 74, "HUMAN");
		helper.runAfterDelay(100, () -> helper.assertTrue(soldier.getTarget() == null && player.getHealth() == player.getMaxHealth(), "There was no warning"));
		helper.runAfterDelay(110, () -> helper.succeedWhen(() -> helper.assertTrue(soldier.getTarget() == player, "The soldier never acts")));
	}

	@GameTest(maxTicks = 500)
	public void whoeverYieldsIsLeftAlone(GameTestHelper helper) {
		prepare(helper);
		Mob soldier = soldier(helper, 1, 1, 75, "HUMAN");
		soldier.setNoAi(false);
		ServerPlayer player = survivor(helper, 5.5, 5.5);
		player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		player.setHealth(1000);
		helper.runAfterDelay(20, () -> soldier.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1));
		helper.runAfterDelay(40, () -> soldier.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1));
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(soldier.getTarget() == player, "The soldier does not fight back");
			player.setShiftKeyDown(true);
			player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
		});
		helper.runAfterDelay(160, () -> helper.assertTrue(soldier.getTarget() == null, "The soldier goes on"));
		helper.runAfterDelay(260, () -> {
			helper.assertTrue(soldier.getTarget() == null, "The soldier starts again");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void soldiersAttackEnemiesOfTheirCivilization(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 5.5, 5.5);
		Standing.change(player, 72, -100);
		Mob soldier = soldier(helper, 1, 1, 72, "ELF");
		helper.succeedWhen(() -> helper.assertTrue(soldier.getTarget() == player, "The soldier ignores an enemy"));
	}

	/**
	 * In the sample world the dwarves are at war with the goblins only. It runs apart from the other tests, because goblins
	 * attack every player they see, also those next door.
	 */
	@GameTest(environment = "dfworlds-test:soldiers_war", maxTicks = 300)
	public void soldiersFightTheirWarAndNobodyElse(GameTestHelper helper) {
		prepare(helper);
		// Mobs and players from tests that are over still stand about, and a goblin would go for them instead.
		helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(128, 300, 128), mob -> true).forEach(Mob::discard);
		helper.getLevel().players().forEach(player -> player.setGameMode(GameType.SPECTATOR));
		Mob soldier = soldier(helper, 1, 1, civilization("DWARF"), "DWARF");
		Villager human = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 4, 1, 4);
		MobRoles.joinCivilization(human, civilization("HUMAN"), "HUMAN");
		Villager stranger = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 2, 1, 5);
		Mob[] goblin = new Mob[1];
		boolean[] seen = new boolean[2];
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(soldier.getTarget() == null && human.isAlive() && stranger.isAlive(), "The soldier attacks villagers");
			// Goblins do attack villagers, and an archer among them could be busy with these for the whole test.
			human.discard();
			stranger.discard();
			goblin[0] = soldier(helper, 6, 6, civilization("GOBLIN"), "GOBLIN");
		});
		helper.onEachTick(() -> {
			seen[0] |= goblin[0] != null && soldier.getTarget() == goblin[0];
			seen[1] |= goblin[0] != null && goblin[0].getTarget() == soldier;
		});
		helper.succeedWhen(() -> helper.assertTrue(seen[0] && seen[1], "The two armies do not fight, but the soldier goes for " + soldier.getTarget() + " and the goblin for "
			+ (goblin[0] == null ? null : goblin[0].getTarget())));
	}

	/** Takes long when few tests run, because time flies then, and the ground on the way is still being made. */
	@GameTest(maxTicks = 6000)
	public void soldiersMarchWhereTheyAreSent(GameTestHelper helper) {
		prepare(helper);
		// A long bridge above the other tests, farther than one path reaches.
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(x, 20, z, Blocks.STONE);
			}
		}
		CreatureGameTest.keepRunning(helper, 32);
		Mob soldier = NamedCreatures.spawnSoldier(helper.getLevel(), helper.absolutePos(new BlockPos(1, 21, 2)), null, 73, "HUMAN");
		BlockPos far = helper.absolutePos(new BlockPos(30, 21, 2));
		March.sendTo(soldier, far);
		helper.succeedWhen(() -> helper.assertTrue(!March.isMarching(soldier) && soldier.blockPosition().closerThan(far, 6),
			"The soldier has not arrived"));
	}
}
