package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Practices the skills of work and travel as a player would, and checks what they give. */
public class EverydaySkillGameTest {
	private static final BlockPos SPOT = new BlockPos(3, 1, 3);

	private static ServerPlayer worker(GameTestHelper helper, Item tool) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 5.5, 3.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
		return player;
	}

	private static void master(ServerPlayer player, Skill skill) {
		PlayerSkills.practice(player, skill, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, BlockState state) {
		helper.setBlock(SPOT, state);
		player.gameMode.destroyBlock(helper.absolutePos(SPOT));
	}

	private static void place(GameTestHelper helper, ServerPlayer player, Item block) {
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(block));
		BlockPos floor = helper.absolutePos(SPOT.below());
		player.gameMode.useItemOn(player, helper.getLevel(), player.getOffhandItem(), InteractionHand.OFF_HAND,
			new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false));
	}

	private static void assertLearned(GameTestHelper helper, ServerPlayer player, Skill skill, int experience) {
		helper.assertValueEqual(experience, PlayerSkills.of(player).experience(skill), skill.title() + " experience");
	}

	@GameTest
	public void miningTeachesOnceForEachPlace(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.DIAMOND_PICKAXE);
		dig(helper, player, Blocks.IRON_ORE.defaultBlockState());
		assertLearned(helper, player, Skill.MINER, 30);
		// As a stone generator would.
		dig(helper, player, Blocks.STONE.defaultBlockState());
		assertLearned(helper, player, Skill.MINER, 30);
		helper.succeed();
	}

	@GameTest
	public void placedBlocksTeachNothing(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.DIAMOND_PICKAXE);
		place(helper, player, Items.STONE);
		helper.assertBlockPresent(Blocks.STONE, SPOT);
		player.gameMode.destroyBlock(helper.absolutePos(SPOT));
		assertLearned(helper, player, Skill.MINER, 0);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		place(helper, player, Items.OAK_LOG);
		helper.assertBlockPresent(Blocks.OAK_LOG, SPOT);
		player.gameMode.destroyBlock(helper.absolutePos(SPOT));
		assertLearned(helper, player, Skill.WOOD_CUTTER, 0);
		// A tree that grows there later is as good as any other.
		dig(helper, player, Blocks.OAK_LOG.defaultBlockState());
		dig(helper, player, Blocks.OAK_LOG.defaultBlockState());
		assertLearned(helper, player, Skill.WOOD_CUTTER, 20);
		helper.succeed();
	}

	@GameTest
	public void toolsWorkFasterOnlyWithTheirSkill(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.IRON_PICKAXE);
		double untrained = player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) == untrained, "An untrained miner digs at another speed");
			master(player, Skill.MINER);
		});
		helper.runAfterDelay(6, () -> {
			helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) - untrained * 1.25) < 0.001, "No faster digging");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		});
		helper.runAfterDelay(9, () -> {
			helper.assertTrue(player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED) == untrained, "A miner chops faster");
			helper.succeed();
		});
	}

	@GameTest
	public void ripeCropsTeachAndGiveMore(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.STICK);
		CropBlock wheat = (CropBlock) Blocks.WHEAT;
		helper.setBlock(SPOT.below(), Blocks.FARMLAND);
		dig(helper, player, wheat.getStateForAge(3));
		assertLearned(helper, player, Skill.GROWER, 0);
		dig(helper, player, wheat.getStateForAge(wheat.getMaxAge()));
		assertLearned(helper, player, Skill.GROWER, 5);
		master(player, Skill.GROWER);
		for (int i = 0; i < 60; i++) {
			dig(helper, player, wheat.getStateForAge(wheat.getMaxAge()));
		}
		int gathered = helper.getEntities(EntityTypes.ITEM).stream().map(ItemEntity::getItem).filter(i -> i.is(Items.WHEAT))
			.mapToInt(ItemStack::getCount).sum();
		helper.assertTrue(gathered > 61 && gathered < 61 + 40, "61 plants gave " + gathered + " wheat");
		helper.succeed();
	}

	@GameTest
	public void cookingTeachesAndFeedsBetter(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		helper.setBlock(SPOT, Blocks.FURNACE);
		FurnaceBlockEntity furnace = helper.getBlockEntity(SPOT, FurnaceBlockEntity.class);
		furnace.setItem(2, new ItemStack(Items.COOKED_BEEF, 8));
		AbstractContainerMenu menu = furnace.createMenu(1, player.getInventory(), player);
		menu.quickMoveStack(player, 2);
		assertLearned(helper, player, Skill.COOK, 8 * 8 * 2);
		furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 8));
		menu.quickMoveStack(player, 2);
		assertLearned(helper, player, Skill.COOK, 8 * 8 * 2);

		float plain = saturationFrom(helper, player, Items.BAKED_POTATO);
		float raw = saturationFrom(helper, player, Items.CARROT);
		PlayerSkills.practice(player, Skill.COOK, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
		helper.assertTrue(Math.abs(saturationFrom(helper, player, Items.BAKED_POTATO) - plain * 1.25F) < 0.01F, "A cook's meal is no better");
		helper.assertTrue(saturationFrom(helper, player, Items.CARROT) == raw, "Raw food got better");
		helper.succeed();
	}

	private static float saturationFrom(GameTestHelper helper, ServerPlayer player, Item food) {
		player.getFoodData().setFoodLevel(12);
		player.getFoodData().setSaturation(0);
		new ItemStack(food).finishUsingItem(helper.getLevel(), player);
		return player.getFoodData().getSaturationLevel();
	}

	@GameTest
	public void craftingMetalGearTeachesSmithing(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(SPOT)));
		player.containerMenu = menu;
		for (int slot = 1; slot <= 3; slot++) {
			menu.getSlot(slot).set(new ItemStack(Items.IRON_INGOT));
		}
		menu.getSlot(5).set(new ItemStack(Items.STICK));
		menu.getSlot(8).set(new ItemStack(Items.STICK));
		helper.assertTrue(menu.getSlot(0).getItem().is(Items.IRON_PICKAXE), "No pickaxe to take");
		menu.quickMoveStack(player, 0);
		assertLearned(helper, player, Skill.METALSMITH, 45);
		// A block of iron can be taken apart again, so it teaches nothing.
		for (int slot = 1; slot <= 9; slot++) {
			menu.getSlot(slot).set(new ItemStack(Items.IRON_INGOT));
		}
		menu.quickMoveStack(player, 0);
		assertLearned(helper, player, Skill.METALSMITH, 45);
		for (int slot = 1; slot <= 9; slot++) {
			menu.getSlot(slot).set(slot <= 3 ? new ItemStack(Items.WHEAT) : ItemStack.EMPTY);
		}
		menu.quickMoveStack(player, 0);
		assertLearned(helper, player, Skill.COOK, 10);
		helper.succeed();
	}

	@GameTest
	public void smithsPayLessAtTheAnvil(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		player.giveExperienceLevels(20);
		helper.assertValueEqual(4, repair(helper, player), "levels an untrained smith pays");
		assertLearned(helper, player, Skill.METALSMITH, 120);
		PlayerSkills.practice(player, Skill.METALSMITH, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
		helper.assertValueEqual(3, repair(helper, player), "levels a legendary smith pays");

		int before = PlayerSkills.of(player).experience(Skill.METALSMITH);
		AnvilMenu menu = anvil(helper, player);
		menu.getSlot(0).set(new ItemStack(Items.IRON_SWORD));
		menu.setItemName("Bite");
		helper.assertValueEqual(1, menu.getCost(), "cost of a new name");
		menu.quickMoveStack(player, 2);
		assertLearned(helper, player, Skill.METALSMITH, before);
		helper.succeed();
	}

	private static AnvilMenu anvil(GameTestHelper helper, ServerPlayer player) {
		helper.setBlock(SPOT, Blocks.ANVIL);
		return new AnvilMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(SPOT)));
	}

	/** Mends a worn sword with four ingots, and returns how many levels it took. */
	private static int repair(GameTestHelper helper, ServerPlayer player) {
		AnvilMenu menu = anvil(helper, player);
		ItemStack worn = new ItemStack(Items.IRON_SWORD);
		worn.setDamageValue(worn.getMaxDamage() - 1);
		menu.getSlot(0).set(worn);
		menu.getSlot(1).set(new ItemStack(Items.IRON_INGOT, 4));
		int before = player.experienceLevel;
		menu.quickMoveStack(player, 2);
		return before - player.experienceLevel;
	}

	@GameTest
	public void appraisersGetBetterPrices(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		Villager villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 3, 1, 3);
		MerchantOffer offer = new MerchantOffer(new ItemCost(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 16, 2, 0.05F);
		MerchantOffers offers = new MerchantOffers();
		offers.add(offer);
		villager.setOffers(offers);
		villager.mobInteract(player, InteractionHand.MAIN_HAND);
		offer = villager.getOffers().getFirst();
		helper.assertValueEqual(20, offer.getCostA().getCount(), "price for an untrained player");
		villager.notifyTrade(offer);
		assertLearned(helper, player, Skill.APPRAISER, 12);
		player.closeContainer();
		master(player, Skill.APPRAISER);
		villager.mobInteract(player, InteractionHand.MAIN_HAND);
		helper.assertValueEqual(17, offer.getCostA().getCount(), "price for a legendary appraiser");
		player.closeContainer();
		helper.succeed();
	}

	@GameTest
	public void persuasiveWordsOnlyHelpGoodDeeds(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		Standing.earn(player, 0, 10);
		helper.assertValueEqual(10, Standing.of(player, 0), "standing of an untrained player");
		master(player, Skill.PERSUADER);
		Standing.earn(player, 0, 10);
		helper.assertValueEqual(25, Standing.of(player, 0), "standing after a persuasive player's deed");
		Standing.change(player, 0, -10);
		helper.assertValueEqual(15, Standing.of(player, 0), "standing after a crime");
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void distanceTeachesSwimming(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.AIR);
		double untrained = player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY);
		helper.runAfterDelay(45, () -> player.awardStat(Stats.SWIM_ONE_CM, 1050));
		helper.runAfterDelay(90, () -> {
			assertLearned(helper, player, Skill.SWIMMER, 10);
			helper.assertTrue(player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY) == untrained, "An untrained swimmer is faster");
			master(player, Skill.SWIMMER);
		});
		helper.runAfterDelay(93, () -> {
			helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY) - untrained - 1 / 3.0) < 0.001, "No faster swimming");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 400)
	public void catchingFishTeachesFishing(GameTestHelper helper) {
		ServerPlayer player = worker(helper, Items.FISHING_ROD);
		helper.assertValueEqual(100, EverydaySkills.fishingWait(player, 100), "wait of an untrained fisher");
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				boolean edge = x == 0 || z == 0 || x == 7 || z == 7;
				helper.setBlock(x, 1, z, edge ? Blocks.STONE : Blocks.WATER);
				helper.setBlock(x, 2, z, edge ? Blocks.STONE : Blocks.WATER);
			}
		}
		Vec3 shore = helper.absoluteVec(new Vec3(0.5, 3, 3.5));
		player.teleportTo(shore.x, shore.y, shore.z);
		// Lured well, so that a fish comes soon. The wait is 100 to 600 ticks less this, drawn anew each tick until it is above 0. Any closer to 600 can take minutes.
		FishingHook hook = new FishingHook(player, helper.getLevel(), 0, 560);
		helper.getLevel().addFreshEntity(hook);
		Vec3 middle = helper.absoluteVec(new Vec3(3.5, 3, 3.5));
		hook.setPos(middle);
		hook.setDeltaMovement(Vec3.ZERO);
		helper.succeedWhen(() -> {
			helper.assertTrue(isBiting(hook), "Nothing bites");
			hook.retrieve(player.getMainHandItem());
			assertLearned(helper, player, Skill.FISHERMAN, 60);
			master(player, Skill.FISHERMAN);
			helper.assertValueEqual(75, EverydaySkills.fishingWait(player, 100), "wait of a legendary fisher");
		});
	}

	private static boolean isBiting(FishingHook hook) {
		try {
			var nibble = FishingHook.class.getDeclaredField("nibble");
			nibble.setAccessible(true);
			return nibble.getInt(hook) > 0;
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
