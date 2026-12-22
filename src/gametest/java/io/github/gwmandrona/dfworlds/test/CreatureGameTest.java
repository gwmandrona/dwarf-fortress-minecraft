package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Checks the behavior on real mobs in a running server. */
public class CreatureGameTest {
	private static void prepare(GameTestHelper helper) {
		CreatureModule.setDfLevels(level -> true);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
			}
		}
	}

	/** A helmet keeps the sun from burning the undead during a test. */
	private static <M extends Mob> M spawnShaded(GameTestHelper helper, EntityType<M> type, int x, int z) {
		M mob = helper.spawn(type, x, 1, z);
		mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		return mob;
	}

	@GameTest(maxTicks = 200)
	public void goblinsAndUndeadFight(GameTestHelper helper) {
		prepare(helper);
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 2, 1, 2);
		Zombie zombie = spawnShaded(helper, EntityTypes.ZOMBIE, 5, 5);
		boolean[] seen = new boolean[2];
		helper.onEachTick(() -> {
			seen[0] |= goblin.getTarget() == zombie;
			seen[1] |= zombie.getTarget() == goblin;
		});
		helper.succeedWhen(() -> helper.assertTrue(seen[0] && seen[1], "They did not target each other"));
	}

	@GameTest(maxTicks = 200)
	public void beatenGoblinRunsInsteadOfFighting(GameTestHelper helper) {
		prepare(helper);
		Pillager goblin = helper.spawn(EntityTypes.PILLAGER, 2, 1, 2);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 5, 1, 5);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		// Its own civilization, so goblins in neighboring tests do not count as its squad.
		MobRoles.joinCivilization(goblin, 99, "GOBLIN");
		goblin.setHealth(goblin.getMaxHealth() * 0.2F);
		goblin.setLastHurtByMob(zombie);
		double before = goblin.distanceTo(zombie);
		helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == null && goblin.distanceTo(zombie) > before + 1,
			"The goblin did not run"));
	}

	@GameTest(maxTicks = 300)
	public void squadBreaksWhenMostOfItIsDead(GameTestHelper helper) {
		prepare(helper);
		Mob survivor = helper.spawn(EntityTypes.VINDICATOR, 2, 1, 2);
		MobRoles.joinCivilization(survivor, 98, "GOBLIN");
		Mob[] fallen = {helper.spawn(EntityTypes.VINDICATOR, 3, 1, 2), helper.spawn(EntityTypes.VINDICATOR, 2, 1, 3)};
		for (Mob mob : fallen) {
			MobRoles.joinCivilization(mob, 98, "GOBLIN");
		}
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 6, 1, 6);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		zombie.setHealth(1000);
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(survivor.getTarget() == zombie, "The full squad is not fighting");
			for (Mob mob : fallen) {
				mob.kill(helper.getLevel());
			}
		});
		// Unhurt, so only the squad's losses can make it run.
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(survivor.getTarget() == null && survivor.getHealth() == survivor.getMaxHealth(),
				"The survivor is still fighting");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void wolvesAttackTheLoneButNotAGroup(GameTestHelper helper) {
		prepare(helper);
		Mob wolf = helper.spawn(EntityTypes.WOLF, 1, 1, 1);
		Villager first = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 6);
		Villager second = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 6);
		Villager third = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 5);
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(!(wolf.getTarget() instanceof Villager), "The wolf attacked a group");
			second.discard();
			third.discard();
			helper.succeedWhen(() -> helper.assertTrue(wolf.getTarget() == first || !first.isAlive(),
				"The wolf ignores a lone villager"));
		});
	}

	@GameTest
	public void dwarvesAreShortAndBelongToTheirCivilization(GameTestHelper helper) {
		prepare(helper);
		Villager dwarf = helper.spawn(EntityTypes.VILLAGER, 2, 1, 2);
		MobRoles.joinCivilization(dwarf, 7, "DWARF");
		helper.assertValueEqual(7, MobRoles.civilizationOf(dwarf), "civilization");
		helper.assertTrue(dwarf.getScale() < 1, "The dwarf is not short");
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void namedPeopleAndBeastsGetFittingBodies(GameTestHelper helper) {
		prepare(helper);
		Mob dwarf = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 2)), figure(41, "Urist", "DWARF"));
		Mob beast = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 1, 5)), figure(42, "Smunstu", "DRAGON"));
		helper.assertTrue(dwarf instanceof Villager && dwarf.getScale() < 1, "The dwarf has the wrong body");
		helper.assertValueEqual(7, MobRoles.civilizationOf(dwarf), "civilization");
		helper.assertTrue(dwarf.entityTags().contains("dfworlds.figure.41"), "The figure tag is missing");
		helper.assertTrue(beast.getScale() > 1 && beast.getHealth() == beast.getMaxHealth(), "The beast has the wrong body");
		helper.succeedWhen(() -> helper.assertTrue(beast.getTarget() == dwarf || !dwarf.isAlive(), "The beast ignores the dwarf"));
	}

	private static int civilization(String race) {
		return DfWorldsMod.world().entities().stream()
			.filter(entity -> entity.type().equals("civilization") && entity.race().equals(race)).findFirst().orElseThrow().id();
	}

	/** In the sample world the goblins are at war with the dwarves and have made peace with the humans. */
	@GameTest(maxTicks = 200)
	public void goblinsKeepThePeaceTheExportDescribes(GameTestHelper helper) {
		prepare(helper);
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 1, 1, 1);
		MobRoles.joinCivilization(goblin, civilization("GOBLIN"), "GOBLIN");
		Villager human = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
		MobRoles.joinCivilization(human, civilization("HUMAN"), "HUMAN");
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(goblin.getTarget() != human && human.getHealth() == human.getMaxHealth(), "The goblin broke the peace");
			Villager dwarf = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 2);
			MobRoles.joinCivilization(dwarf, civilization("DWARF"), "DWARF");
			helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == dwarf || !dwarf.isAlive(), "The goblin ignores the war"));
		});
	}

	@GameTest(maxTicks = 200)
	public void wildCowsRunFromPeople(GameTestHelper helper) {
		prepare(helper);
		Cow cow = helper.spawn(EntityTypes.COW, 3, 1, 3);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		Vec3 spot = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
		player.teleportTo(spot.x, spot.y, spot.z);
		double before = cow.distanceTo(player);
		helper.assertTrue(Wildlife.isWild(cow), "The cow is not wild");
		helper.succeedWhen(() -> helper.assertTrue(cow.distanceTo(player) > before + 2, "The cow did not run"));
	}

	@GameTest
	public void cuttingASavageForestAgitatesIt(GameTestHelper helper) {
		prepare(helper);
		DfWorld world = DfWorldsMod.world();
		WorldLookup lookup = new WorldLookup(world);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos savage = middleOf(lookup, world, true);
		BlockPos calm = middleOf(lookup, world, false);
		// The test server keeps its world between runs.
		Wildlife.calmEverywhere(helper.getLevel());
		Wildlife.disturb(helper.getLevel(), savage, 90, player);
		helper.assertFalse(Wildlife.isAgitated(helper.getLevel(), savage), "Agitated too early");
		Wildlife.disturb(helper.getLevel(), savage, 20, player);
		Wildlife.disturb(helper.getLevel(), calm, 200, player);
		helper.assertTrue(Wildlife.isAgitated(helper.getLevel(), savage), "The savage region stayed calm");
		if (lookup.regionAt(calm.getX(), calm.getZ()) != lookup.regionAt(savage.getX(), savage.getZ())) {
			helper.assertFalse(Wildlife.isAgitated(helper.getLevel(), calm), "The calm region was agitated");
		}
		helper.succeed();
	}

	private static BlockPos middleOf(WorldLookup lookup, DfWorld world, boolean savage) {
		WorldTile tile = world.tiles().stream().filter(t -> t.isSavage() == savage).findFirst().orElseThrow();
		return new BlockPos(lookup.scale().blockX(tile.x()) + 128, 64, lookup.scale().blockZ(tile.y()) + 128);
	}

	private static HistoricalFigure figure(int id, String name, String race) {
		return new HistoricalFigure(id, name, race, "MALE", HistoricalFigure.MALE, 50, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", 7, 100)), List.of(), List.of(), List.of(), List.of(),
			List.of(), Fields.EMPTY);
	}

	@GameTest
	public void practiceMakesTheWeaponHitHarder(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		double[] untrained = new double[1];
		helper.runAfterDelay(5, () -> {
			untrained[0] = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerSkills.practice(player, Skill.SWORDSMAN, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
		});
		helper.runAfterDelay(10, () -> {
			double trained = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			helper.assertTrue(Math.abs(trained - untrained[0] * 1.25) < 0.001,
				"Damage went from " + untrained[0] + " to " + trained);
			helper.succeed();
		});
	}

	@GameTest
	public void hittingAnEnemyTeachesTheWeapon(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		LivingEntity zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 2, 1, 2);
		player.attack(zombie);
		helper.assertTrue(PlayerSkills.of(player).experience(Skill.AXEMAN) > 0, "No axe experience");
		helper.assertTrue(PlayerSkills.of(player).experience(Skill.FIGHTER) > 0, "No fighter experience");
		helper.succeed();
	}
}
