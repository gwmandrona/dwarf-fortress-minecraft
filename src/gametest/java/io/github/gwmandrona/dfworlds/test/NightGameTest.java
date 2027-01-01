package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.Kobolds;
import io.github.gwmandrona.dfworlds.creature.NightDangers;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Thieves, necromancers and bogeymen in a running server. */
public class NightGameTest {
	@GameTest(maxTicks = 400)
	public void koboldStealsRunsAndDropsTheLoot(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 6.5, 6.5);
		player.setPermanentlyInvulnerable(true);
		// Facing away from the kobold.
		player.setYRot(-45);
		player.setYHeadRot(-45);
		player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
		player.getInventory().setItem(20, new ItemStack(Items.GOLD_INGOT, 12));
		Mob kobold = Kobolds.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)));
		boolean[] checked = new boolean[1];
		helper.succeedWhen(() -> {
			helper.assertTrue(kobold.getMainHandItem().is(Items.GOLD_INGOT), "Nothing was stolen");
			helper.assertValueEqual(4, player.getInventory().getItem(20).getCount(), "gold left");
			helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "The kobold robbed the hotbar");
			if (!checked[0]) {
				checked[0] = true;
				kobold.kill(helper.getLevel());
			}
			helper.assertItemEntityPresent(Items.GOLD_INGOT);
		});
	}

	@GameTest(maxTicks = 200)
	public void watchedKoboldKeepsAway(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 6.5, 6.5);
		player.setYRot(135);
		player.setYHeadRot(135);
		player.getInventory().setItem(20, new ItemStack(Items.GOLD_INGOT, 12));
		Kobolds.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 3)));
		helper.runAfterDelay(80, () -> {
			helper.assertValueEqual(12, player.getInventory().getItem(20).getCount(), "gold left");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void theDeadRiseNearANecromancer(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		helper.spawnWithNoFreeWill(EntityTypes.EVOKER, 1, 1, 1);
		Villager villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
		villager.kill(helper.getLevel());
		helper.succeedWhen(() -> helper.assertTrue(!helper.getLevel().getEntitiesOfClass(ZombieVillager.class,
			villager.getBoundingBox().inflate(6)).isEmpty(), "The villager stayed dead"));
	}

	@GameTest(maxTicks = 400)
	public void necromancerCallsSkeletonsNotVexes(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		Mob necromancer = helper.spawn(EntityTypes.EVOKER, 1, 1, 1);
		Mob golem = helper.spawnWithNoFreeWill(EntityTypes.IRON_GOLEM, 6, 1, 6);
		helper.succeedWhen(() -> {
			helper.assertTrue(golem.isAlive(), "The golem died first");
			helper.assertTrue(!helper.getLevel().getEntitiesOfClass(Skeleton.class,
				necromancer.getBoundingBox().inflate(6)).isEmpty(), "No skeletons came");
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(Vex.class,
				necromancer.getBoundingBox().inflate(6)).isEmpty(), "Vexes came");
		});
	}

	@GameTest(maxTicks = 200)
	public void bogeymenLeaveWhenThePlayerFindsShelter(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 3.5, 3.5);
		player.setPermanentlyInvulnerable(true);
		List<Mob> pack = NightDangers.sendBogeymen(player);
		helper.assertTrue(pack.size() >= 3, "The pack is too small");
		NightDangers.check(player, true);
		helper.assertTrue(pack.stream().allMatch(Mob::isAlive), "They gave up in the open");
		helper.setBlock(3, 5, 3, Blocks.STONE);
		// The game works out the shade in its own time, which takes longer on a busy machine.
		helper.succeedWhen(() -> {
			NightDangers.check(player, true);
			helper.assertTrue(pack.stream().noneMatch(Mob::isAlive), "They followed the player inside");
		});
	}

	@GameTest(maxTicks = 600)
	public void bogeymenCanBeHeardBeforeTheyCome(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 3.5, 3.5);
		player.setPermanentlyInvulnerable(true);
		NightDangers.warn(player);
		helper.setBlock(3, 5, 3, Blocks.STONE);
		helper.startSequence().thenIdle(40).thenExecute(() -> {
			NightDangers.check(player, true);
			// The pack of another test may be close by.
			helper.assertTrue(helper.getLevel().getEntitiesOfClass(Behemoth.class, player.getBoundingBox().inflate(40), mob -> mob.getTarget() == player).isEmpty(), "They come at once, or under a roof");
		}).thenSucceed();
	}
}
