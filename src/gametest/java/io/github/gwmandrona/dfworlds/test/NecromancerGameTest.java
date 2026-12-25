package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What players can do once they have learned to raise the dead, and what it costs them. */
public class NecromancerGameTest {
	private static final int HUMANS = 1;

	private static InteractionResult call(GameTestHelper helper, ServerPlayer player, int x, int z) {
		BlockPos ground = helper.absolutePos(new BlockPos(x, 0, z));
		return UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false));
	}

	private static List<Mob> servants(GameTestHelper helper, ServerPlayer player) {
		return helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(new BlockPos(4, 1, 4))).inflate(12), m -> m.isAlive() && Necromancers.isServantOf(m, player));
	}

	private static void leave(ServerPlayer player) {
		player.discard();
		player.level().getServer().getPlayerList().remove(player);
	}

	@GameTest(environment = "dfworlds-test:necromancy", maxTicks = 500)
	public void theFallenRiseAndFightForTheirMaster(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1.5, 1.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 20));
		helper.assertTrue(call(helper, player, 4, 4) == InteractionResult.PASS, "Bones work for anyone");
		helper.assertTrue(Necromancers.learn(player) && !Necromancers.learn(player), "Learned twice or never");
		player.getFoodData().setFoodLevel(3);
		Villager villager = helper.spawn(EntityTypes.VILLAGER, 4, 1, 4);
		MobRoles.joinCivilization(villager, HUMANS, "HUMAN");
		villager.setCustomName(Component.literal("Otbi"));
		villager.kill(helper.getLevel());
		helper.startSequence().thenIdle(25).thenExecute(() -> {
			helper.assertTrue(player.getFoodData().getFoodLevel() == 17, "Still starving");
			helper.assertTrue(call(helper, player, 5, 5) == InteractionResult.SUCCESS, "The dead did not listen");
			List<Mob> risen = servants(helper, player);
			helper.assertTrue(risen.size() == 1 && risen.getFirst().getType() == EntityTypes.ZOMBIE_VILLAGER
				&& risen.getFirst().getName().getString().equals("Otbi, risen"), "Not Otbi: " + risen);
			helper.assertTrue(player.getMainHandItem().getCount() == 19, "A body takes one bone");
			helper.assertTrue(call(helper, player, 5, 5) == InteractionResult.FAIL, "No rest between calls");
			// Nobody plays this player, so their cooldowns do not run out.
			player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(player.getMainHandItem()));
		}).thenIdle(20).thenExecute(() -> {
			helper.assertTrue(call(helper, player, 5, 5) == InteractionResult.SUCCESS, "No skeleton came");
			helper.assertTrue(player.getMainHandItem().getCount() == 11, "A skeleton takes eight bones");
			helper.assertTrue(servants(helper, player).size() == 2, "Where are they?");
			// Neither their master nor a harmless animal is their enemy.
			helper.assertTrue(servants(helper, player).stream().noneMatch(m -> m.canAttack(player)), "They would attack their master");
			player.hurtServer(helper.getLevel(), player.damageSources().generic(), 1);
			Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 6, 1, 6);
			goblin.setHealth(4);
		}).thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getEntities(EntityTypes.VINDICATOR, new AABB(helper.absolutePos(new BlockPos(4, 1, 4))).inflate(12), Mob::isAlive).isEmpty(),
			"They do not fight"))
			.thenExecute(() -> {
				Mob servant = servants(helper, player).getFirst();
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				UseEntityCallback.EVENT.invoker().interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, servant, null);
				helper.assertFalse(Necromancers.follows(servant, player), "It does not wait");
				player.setShiftKeyDown(true);
				UseEntityCallback.EVENT.invoker().interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, servant, null);
				helper.assertTrue(servant.isRemoved(), "It does not rest");
				servants(helper, player).forEach(Mob::discard);
				leave(player);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:necromancy", maxTicks = 300)
	public void theDeadPassNecromancersBy(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1.5, 1.5);
		Necromancers.learn(player);
		Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, 5, 1, 5);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(zombie.getTarget() == null && !zombie.canAttack(player), "The zombie does not know its own");
			zombie.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
		});
		helper.runAfterDelay(120, () -> {
			helper.assertTrue(zombie.getTarget() == player, "The zombie does not mind being hit");
			zombie.discard();
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:necromancy", maxTicks = 200)
	public void townspeopleDoNotForgive(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1.5, 1.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 20));
		Necromancers.learn(player);
		int before = Standing.of(player, HUMANS);
		Villager witness = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 6);
		MobRoles.joinCivilization(witness, HUMANS, "HUMAN");
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(call(helper, player, 3, 3) == InteractionResult.SUCCESS, "No skeleton came");
			helper.assertTrue(Standing.of(player, HUMANS) == before - 30, "Nobody minded: " + Standing.of(player, HUMANS));
			Skeleton skeleton = (Skeleton) servants(helper, player).getFirst();
			helper.assertFalse(skeleton.canAttack(witness), "It attacks townspeople");
			servants(helper, player).forEach(Mob::discard);
			witness.discard();
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:necromancy", maxTicks = 200)
	public void theRisenKnowTheirMasterAfterLoading(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1.5, 1.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 20));
		Necromancers.learn(player);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(call(helper, player, 3, 3) == InteractionResult.SUCCESS, "No skeleton came");
			Mob servant = servants(helper, player).getFirst();
			CompoundTag saved = CreatureGameTest.save(servant);
			Mob loaded = CreatureGameTest.reload(helper.getLevel(), servant, saved);
			helper.assertTrue(Necromancers.follows(loaded, player) && !loaded.canAttack(player), "It forgot its master: " + saved.getCompoundOrEmpty("fabric:attachments"));
			helper.assertFalse(Cavalry.isWarAnimal(loaded), "It became a war animal");
			// Older saves have the master of the risen under a name that war animals used as well.
			CompoundTag attached = saved.getCompoundOrEmpty("fabric:attachments");
			attached.remove("dfworlds:risen_master");
			attached.store("dfworlds:master", UUIDUtil.CODEC, player.getUUID());
			loaded = CreatureGameTest.reload(helper.getLevel(), loaded, saved);
			helper.assertTrue(Necromancers.follows(loaded, player) && !loaded.canAttack(player), "One from an older save forgot its master");
			helper.assertFalse(Cavalry.isWarAnimal(loaded), "One from an older save became a war animal");
			helper.assertFalse(CreatureGameTest.save(loaded).getCompoundOrEmpty("fabric:attachments").contains("dfworlds:master"), "The old name is still in use");
			loaded.discard();
			leave(player);
			helper.succeed();
		});
	}
}
