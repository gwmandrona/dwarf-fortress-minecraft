package io.github.gwmandrona.dfworlds.society;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;

/** What frightens townspeople, and what does not. Apart from other tests, because goblins attack every player they see. */
public class AlarmGameTest {
	private static Villager citizen(GameTestHelper helper, int x, int z, int civ) {
		Villager villager = helper.spawn(EntityTypes.VILLAGER, x, 1, z);
		MobRoles.joinCivilization(villager, civ, "HUMAN");
		return villager;
	}

	/** Soldiers have the body of a pillager or a vindicator, and Minecraft's villagers run from those. */
	@GameTest(environment = "dfworlds-test:alarm", maxTicks = 400)
	public void soldiersFrightenNobodyButGoblinsDo(GameTestHelper helper) {
		prepare(helper);
		Villager villager = citizen(helper, 4, 4, 81);
		BlockPos beside = helper.absolutePos(new BlockPos(2, 1, 4));
		Mob soldier = NamedCreatures.spawnSoldier(helper.getLevel(), beside, null, 81, "HUMAN"), guard = NamedCreatures.spawnSoldier(helper.getLevel(), beside.east(3), null, 82, "ELF");
		helper.onEachTick(() -> helper.assertFalse(villager.getBrain().isActive(Activity.PANIC), "They run around like in Minecraft"));
		helper.runAfterDelay(120, () -> {
			helper.assertFalse(Alarm.isAlarmed(villager) || villager.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE), "Afraid of soldiers");
			soldier.discard();
			guard.discard();
			Mob goblin = NamedCreatures.spawnSoldier(helper.getLevel(), beside, null, 83, "GOBLIN");
			goblin.setNoAi(false);
			helper.succeedWhen(() -> helper.assertTrue(Alarm.isAlarmed(villager) && Alarm.wayOf(villager) != null, "Not afraid of a goblin"));
		});
	}

	@GameTest(environment = "dfworlds-test:alarm", maxTicks = 500)
	public void aFallIsNoReasonToRun(GameTestHelper helper) {
		prepare(helper);
		Villager villager = citizen(helper, 4, 4, 84);
		helper.runAfterDelay(20, () -> villager.hurtServer(helper.getLevel(), helper.getLevel().damageSources().fall(), 2));
		helper.onEachTick(() -> helper.assertFalse(Alarm.isAlarmed(villager) || villager.getBrain().isActive(Activity.PANIC), "Afraid of a fall"));
		helper.runAfterDelay(100, helper::succeed);
	}

	/** Out here there is no house to hide in, so only what they do about it matters, and that they calm down. */
	@GameTest(environment = "dfworlds-test:alarm", maxTicks = 700)
	public void fearPasses(GameTestHelper helper) {
		prepare(helper);
		Villager villager = citizen(helper, 4, 4, 85);
		Mob zombie = helper.spawnWithNoFreeWill(EntityTypes.VINDICATOR, 1, 1, 1);
		MobRoles.joinCivilization(zombie, 86, "GOBLIN");
		zombie.setNoAi(false);
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(Alarm.isAlarmed(villager), "Not afraid");
			zombie.discard();
		});
		helper.runAfterDelay(120, () -> helper.assertTrue(Alarm.isAlarmed(villager), "Calm too soon"));
		helper.runAfterDelay(130, () -> helper.succeedWhen(() -> helper.assertFalse(Alarm.isAlarmed(villager), "Still afraid")));
	}
}
