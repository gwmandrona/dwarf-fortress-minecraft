package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.InterfaceModule;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Checks people who travel with a player, on a real server. */
public class CompanionGameTest {
	private static HistoricalFigure swordsman(int id, int civ) {
		return fighter(id, civ, "SWORD");
	}

	private static HistoricalFigure fighter(int id, int civ, String skill) {
		return new HistoricalFigure(id, "urist lancerock", "DWARF", "MALE", HistoricalFigure.MALE, 50, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", civ, 100)), List.of(), List.of(),
			List.of(new HistoricalFigure.Skill(skill, SkillLevels.experienceFor(5))), List.of(), List.of(), Fields.EMPTY);
	}

	/** Each test uses its own figure, civilization and player, because they share one level. */
	private static Villager recruit(GameTestHelper helper, ServerPlayer player, int id, BlockPos pos) {
		HistoricalFigure figure = swordsman(id, id);
		Villager villager = (Villager) NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(pos), figure);
		Standing.change(player, id, Fellowship.TRUSTED);
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, villager, figure, false), "answer");
		return villager;
	}

	private static void use(ServerPlayer player, Villager villager, ItemStack held) {
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		player.setShiftKeyDown(true);
		UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, villager, null);
	}

	@GameTest
	public void onlyThoseWhoTrustThePlayerJoin(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		HistoricalFigure figure = swordsman(8001, 8001);
		Villager villager = (Villager) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(4, 1, 4)), figure);
		helper.assertValueEqual(Fellowship.Answer.STRANGER, Companions.ask(player, villager, figure, false), "answer");
		helper.assertFalse(Companions.isCompanion(level, 8001), "A stranger joined");
		Standing.change(player, 8001, Fellowship.TRUSTED);
		helper.assertValueEqual(Fellowship.Answer.HAS_DUTIES, Companions.ask(player, villager, figure, true), "a ruler's answer");
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, villager, figure, false), "answer");
		helper.assertTrue(Companions.isCompanion(level, 8001) && Companions.isCompanionOf(villager, player), "The companion is not remembered");
		helper.assertTrue(villager.getMainHandItem().is(Items.IRON_SWORD), "A swordsman came without a sword");
		helper.assertValueEqual(5, Companions.skillsOf(villager).level(Skill.SWORDSMAN), "skill from the export");
		villager.hurtServer(level, player.damageSources().playerAttack(player), 5);
		helper.assertTrue(villager.getHealth() == villager.getMaxHealth(), "The leader hurt a companion");
		recruit(helper, player, 8002, new BlockPos(5, 1, 5));
		HistoricalFigure third = swordsman(8003, 8001);
		Villager extra = (Villager) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(6, 1, 5)), third);
		helper.assertValueEqual(Fellowship.Answer.PARTY_FULL, Companions.ask(player, extra, third, false), "a third companion's answer");
		villager.kill(level);
		helper.assertFalse(Companions.isCompanion(level, 8001), "A dead companion still counts");
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, extra, third, false), "answer once there is room");
		helper.succeed();
	}

	/** A bridge above the other tests, so there is room to walk. */
	private static void bridge(GameTestHelper helper, int y) {
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(x, y, z, Blocks.STONE);
			}
		}
		CreatureGameTest.keepRunning(helper, 32);
	}

	private static void put(GameTestHelper helper, ServerPlayer player, int x, int y) {
		BlockPos pos = helper.absolutePos(new BlockPos(x, y, 2));
		player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
	}

	@GameTest(maxTicks = 600)
	public void companionsFollowWaitAndCatchUp(GameTestHelper helper) {
		prepare(helper);
		bridge(helper, 30);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		put(helper, player, 2, 31);
		Villager companion = recruit(helper, player, 8010, new BlockPos(3, 31, 2));
		put(helper, player, 15, 31);
		double[] waitingAt = new double[1];
		helper.runAfterDelay(140, () -> {
			helper.assertTrue(companion.distanceTo(player) < 7, "The companion did not follow: " + companion.distanceTo(player));
			Companions.setWaiting(companion, true);
			waitingAt[0] = companion.getX();
			put(helper, player, 30, 31);
		});
		helper.runAfterDelay(240, () -> {
			helper.assertTrue(Math.abs(companion.getX() - waitingAt[0]) < 1, "The companion did not wait");
			Companions.setWaiting(companion, false);
			put(helper, player, 2, 31);
			companion.teleportTo(helper.absolutePos(new BlockPos(30, 31, 2)).getX(), companion.getY(), companion.getZ());
		});
		// Too far to walk in this time.
		helper.runAfterDelay(290, () -> {
			helper.assertTrue(companion.distanceTo(player) < 8, "The companion was left behind: " + companion.distanceTo(player));
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 400)
	public void companionsFightBesideTheirLeaderAndLearn(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager companion = recruit(helper, player, 8020, new BlockPos(3, 1, 3));
		int before = Companions.skillsOf(companion).experience(Skill.SWORDSMAN);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 6, 1, 6);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		helper.succeedWhen(() -> {
			helper.assertFalse(zombie.isAlive(), "The companion has not killed the zombie");
			helper.assertTrue(Companions.skillsOf(companion).experience(Skill.SWORDSMAN) > before, "The companion learned nothing");
		});
	}

	/** The archer stands behind its leader at first, so it has to find a clear shot. */
	@GameTest(maxTicks = 800)
	public void archersShootPastTheirFriends(GameTestHelper helper) {
		prepare(helper);
		bridge(helper, 40);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		put(helper, player, 5, 41);
		HistoricalFigure figure = fighter(8060, 8060, "CROSSBOW");
		Villager archer = (Villager) NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 41, 2)), figure);
		Standing.change(player, 8060, Fellowship.TRUSTED);
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, archer, figure, false), "answer");
		helper.assertTrue(archer.getMainHandItem().is(Items.CROSSBOW), "A dwarven marksman came without a crossbow");
		use(player, archer, new ItemStack(Items.BOW));
		helper.assertTrue(archer.getMainHandItem().is(Items.BOW), "The archer does not take a bow");
		Arrow stray = new Arrow(helper.getLevel(), archer, new ItemStack(Items.ARROW), null);
		helper.assertFalse(player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().arrow(stray, archer), 5),
			"A stray arrow hurt the leader");
		int before = Companions.skillsOf(archer).experience(Skill.ARCHER);
		// A wall, or the arrows push the zombie out of the reach that the archer guards.
		for (int z = 0; z < 5; z++) {
			for (int y = 41; y < 44; y++) {
				helper.setBlock(15, y, z, Blocks.STONE);
			}
		}
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 14, 41, 2);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		double[] nearest = {100};
		helper.onEachTick(() -> nearest[0] = Math.min(nearest[0], archer.distanceTo(zombie)));
		helper.succeedWhen(() -> {
			helper.assertFalse(zombie.isAlive(), "The archer has not killed the zombie, health " + zombie.getHealth());
			helper.assertTrue(player.getHealth() == player.getMaxHealth(), "The leader was hurt");
			helper.assertTrue(nearest[0] > 3, "The archer went as close as " + nearest[0]);
			helper.assertTrue(Companions.skillsOf(archer).experience(Skill.ARCHER) > before, "The archer learned nothing");
		});
	}

	@GameTest(maxTicks = 200)
	public void companionsHelpWithWhateverTheLeaderAttacks(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager companion = recruit(helper, player, 8021, new BlockPos(3, 1, 3));
		var cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 6, 1, 6);
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(companion.getTarget() == null, "The companion attacks a harmless cow");
			player.setLastHurtMob(cow);
			helper.succeedWhen(() -> helper.assertTrue(cow.getHealth() < cow.getMaxHealth(), "The companion does not help"));
		});
	}

	@GameTest
	public void companionsTakeGearAndGiveItBackWhenTheyPart(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager companion = recruit(helper, player, 8030, new BlockPos(3, 1, 3));
		helper.runAfterDelay(3, () -> {
			double iron = companion.getAttributeValue(Attributes.ATTACK_DAMAGE);
			use(player, companion, new ItemStack(Items.DIAMOND_SWORD));
			use(player, companion, new ItemStack(Items.IRON_CHESTPLATE));
			helper.assertTrue(player.getMainHandItem().isEmpty(), "The player kept the item");
			companion.setHealth(10);
			use(player, companion, new ItemStack(Items.BREAD, 2));
			helper.assertValueEqual(15F, companion.getHealth(), "health after bread");
			helper.assertValueEqual(1, player.getMainHandItem().getCount(), "bread left");
			helper.runAfterDelay(3, () -> {
				helper.assertTrue(companion.getAttributeValue(Attributes.ATTACK_DAMAGE) > iron, "The better sword does not hit harder");
				helper.assertTrue(companion.getArmorValue() > 0, "The armor does not protect");
				Companions.part(companion);
				helper.assertFalse(Companions.isCompanion(helper.getLevel(), 8030) || Companions.isTravelling(companion), "Still a companion");
				helper.assertTrue(companion.getMainHandItem().isEmpty(), "The sword was not given back");
				List<Item> returned = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(companion.blockPosition()).inflate(4))
					.stream().map(item -> item.getItem().getItem()).toList();
				helper.assertTrue(returned.contains(Items.DIAMOND_SWORD) && returned.contains(Items.IRON_CHESTPLATE)
					&& !returned.contains(Items.IRON_SWORD), "Wrong things given back: " + returned);
				helper.succeed();
			});
		});
	}

	@GameTest
	public void ordersFromTheJournalReachOnlyTheirOwnLeader(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		ServerPlayer other = survivor(helper, 4.5, 2.5);
		Villager companion = recruit(helper, player, 8050, new BlockPos(3, 1, 3));
		helper.assertTrue(Companions.partyOf(player).equals(List.of(new Companions.Member(8050, companion, companion.blockPosition()))),
			"The party is wrong: " + Companions.partyOf(player));
		helper.assertTrue(Companions.partyOf(other).isEmpty(), "Someone else's companion is listed");
		InterfaceModule.command(other, 8050, AdventurerView.Order.WAIT);
		helper.assertFalse(Companions.isWaiting(companion), "A stranger gave an order");
		InterfaceModule.command(player, 8050, AdventurerView.Order.WAIT);
		helper.assertTrue(Companions.isWaiting(companion), "The companion does not wait");
		InterfaceModule.command(player, 8050, AdventurerView.Order.FOLLOW);
		helper.assertFalse(Companions.isWaiting(companion), "The companion still waits");
		player.teleportTo(player.getX() + 100, player.getY(), player.getZ());
		InterfaceModule.command(player, 8050, AdventurerView.Order.PART);
		helper.assertTrue(Companions.isTravelling(companion), "An order was heard from far away");
		// Out of sight, but not forgotten.
		BlockPos last = companion.blockPosition();
		companion.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(Companions.partyOf(player).equals(List.of(new Companions.Member(8050, null, last))),
				"The unloaded companion is wrong: " + Companions.partyOf(player));
			helper.succeed();
		});
	}

	/** After parting far away, the villager has to turn up at home, even though nobody was there to load it. */
	@GameTest(maxTicks = 600)
	public void formerCompanionsGetHome(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager companion = recruit(helper, player, 8040, new BlockPos(3, 1, 3));
		BlockPos home = companion.blockPosition();
		int farX = (home.getX() >> 4) + 40;
		int farZ = home.getZ() >> 4;
		level.setChunkForced(farX, farZ, true);
		BlockPos far = new BlockPos((farX << 4) + 8, home.getY() + 40, (farZ << 4) + 8);
		for (BlockPos pos : BlockPos.betweenClosed(far.offset(-2, -1, -2), far.offset(2, -1, 2))) {
			level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		}
		helper.runAfterDelay(40, () -> {
			companion.teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
			Companions.part(companion);
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(!Companions.isTravelling(companion) && helper.getTick() > 60, "Not parted yet");
			helper.assertTrue(level.getEntitiesOfClass(Villager.class, new AABB(home).inflate(16),
				villager -> villager.entityTags().contains("dfworlds.figure.8040")).size() == 1, "The villager is not home");
			level.setChunkForced(farX, farZ, false);
		});
	}
}
