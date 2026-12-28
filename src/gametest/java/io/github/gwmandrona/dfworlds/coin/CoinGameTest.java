package io.github.gwmandrona.dfworlds.coin;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.AABB;

/** Earns, spends and loses coins, and robs the dead, on a real server. */
public class CoinGameTest {
	private static List<ItemEntity> lying(GameTestHelper helper) {
		return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(3, 1, 3))).inflate(6), ItemEntity::isAlive);
	}

	@GameTest(maxTicks = 200)
	public void thePurseFallsWhereItsOwnerDies(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 3.5, 3.5);
		player.getInventory().setItem(20, new ItemStack(Mint.item(Coins.Coin.GOLD), 2));
		player.getInventory().setItem(0, new ItemStack(Mint.item(Coins.Coin.COPPER), 7));
		helper.startSequence().thenExecuteAfter(2, () -> {
			helper.assertValueEqual(207, Money.of(player), "coins in the purse");
			helper.assertTrue(player.getInventory().isEmpty(), "Loose coins");
			Money.deposit(player, 100);
			player.die(player.damageSources().generic());
			helper.assertTrue(Money.of(player) == 0 && Money.saved(player) == 100, "Left with " + Money.of(player) + " and " + Money.saved(player));
			ItemEntity purse = lying(helper).stream().filter(i -> i.getItem().is(Mint.POUCH)).findFirst().orElseThrow();
			helper.assertTrue(Mint.worth(purse.getItem()) == 107 && purse.isCurrentlyGlowing(), "Lying there: " + purse.getItem());
			player.level().getServer().getPlayerList().remove(player);

			// Somebody whose hands are full.
			ServerPlayer finder = CreatureGameTest.survivor(helper, 6.5, 6.5);
			for (int slot = 0; slot < 36; slot++) {
				finder.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
			}
			purse.setNoPickUpDelay();
			purse.playerTouch(finder);
			helper.assertTrue(Money.of(finder) == 107 && purse.isRemoved(), "Found " + Money.of(finder));
			finder.level().getServer().getPlayerList().remove(finder);
		}).thenSucceed();
	}

	@GameTest
	public void tradersTakeCoinsFromThePurse(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		Villager villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 3, 1, 3);
		MerchantOffers offers = new MerchantOffers();
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 2), new ItemStack(Items.BREAD, 6), 16, 0, 0));
		offers.add(new MerchantOffer(new ItemCost(Items.WHEAT, 20), new ItemStack(Items.EMERALD), 16, 0, 0));
		villager.setOffers(offers);
		Money.give(player, 257);
		player.addItem(new ItemStack(Items.WHEAT, 64));
		villager.mobInteract(player, InteractionHand.MAIN_HAND);
		MerchantMenu menu = (MerchantMenu) player.containerMenu;
		helper.assertTrue(menu.getOffers().stream().noneMatch(o -> o.getCostA().is(Items.EMERALD) || o.getResult().is(Items.EMERALD)), "Emeralds");
		menu.tryMoveItems(0);
		menu.clicked(2, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(Items.BREAD), "Bought " + menu.getCarried());
		menu.setCarried(ItemStack.EMPTY);
		helper.assertValueEqual(257 - 2 * Prices.GOODS_COPPER, Money.of(player) + Mint.worth(menu.getSlot(0).getItem()), "coins left");
		menu.tryMoveItems(1);
		helper.assertValueEqual(257 - 2 * Prices.GOODS_COPPER, Money.of(player), "coins after choosing something else");
		menu.clicked(2, 0, ContainerInput.QUICK_MOVE, player);
		player.closeContainer();
		helper.assertValueEqual(257 - 2 * Prices.GOODS_COPPER + 3 * Prices.LOAD_COPPER, Money.of(player), "coins after selling three loads");
		player.level().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	private static List<ItemEntity> slay(GameTestHelper helper, ServerPlayer player, boolean spawner) {
		lying(helper).forEach(ItemEntity::discard);
		Mob foe = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 3)), CreatureGameTest.figure(990_001, "the test of fire", "DRAGON"));
		foe.setNoAi(true);
		if (spawner) {
			Loot.markWorthless(foe);
		}
		foe.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 10_000);
		return lying(helper).stream().filter(ItemEntity::isCurrentlyGlowing).toList();
	}

	@GameTest
	public void greatEnemiesAlwaysHaveSomething(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1.5, 1.5);
		for (int i = 0; i < 5; i++) {
			List<ItemEntity> found = slay(helper, player, false);
			helper.assertTrue(found.size() == 1 && found.getFirst().hasCustomName(), "A beast had " + found);
		}
		helper.assertTrue(slay(helper, player, true).isEmpty(), "Something from a spawner");
		lying(helper).forEach(ItemEntity::discard);
		player.level().getServer().getPlayerList().remove(player);
		helper.succeed();
	}
}
