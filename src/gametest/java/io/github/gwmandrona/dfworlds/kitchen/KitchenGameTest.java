package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.civic.Drinking;
import io.github.gwmandrona.dfworlds.civic.Tipsiness;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads.Deed;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Cooks, brews, eats and drinks. */
public class KitchenGameTest {
	private static final BlockPos SPOT = new BlockPos(4, 1, 4);

	private static void check(boolean condition, String message) {
		// Fails this test alone. Any other exception would end the whole run.
		if (!condition) throw new GameTestAssertException(Component.literal(message), 0);
	}

	private static ServerPlayer cook(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 3, 3);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		return player;
	}

	private static void leave(ServerPlayer player) { player.level().getServer().getPlayerList().remove(player); }

	private static void pack(ServerPlayer player, String... items) {
		player.getInventory().clearContent();
		for (int i = 0; i < items.length; i++) player.getInventory().setItem(i, Alchemy.stackOf(items[i]));
	}

	private static int count(ServerPlayer player, net.minecraft.world.item.Item item) { return player.getInventory().countItem(item); }

	private static ItemStack dish(ServerLevel level, String key) { return Cookery.plate(level, Recipe.of(key, Recipe.KNOWN).dish(List.of()), 1); }

	/** Eats or drinks it as a player would. */
	private static void consume(LivingEntity who, ItemStack stack) { stack.finishUsingItem(who.level(), who); }

	@GameTest(environment = "dfworlds-test:kitchen", maxTicks = 900)
	public void aPotMakesADishAndTeachesIt(GameTestHelper helper) {
		ServerPlayer player = cook(helper);
		helper.setBlock(SPOT, Cookery.POT);
		PotBlockEntity pot = helper.getBlockEntity(SPOT, PotBlockEntity.class);
		pack(player, "cod", "salmon", "milk_bucket", "potato", "iron_sword");
		for (int slot = 0; slot < 5; slot++) Stove.work(player, pot, Deed.PUT, slot, "");
		check(pot.parts().size() == 4 && count(player, Items.IRON_SWORD) == 1, "In the pot: " + pot.parts());
		// Nobody tells the player that this is a recipe.
		check(Serving.in(Stove.view(player, pot, false).expected()).orElseThrow().dish().recipe().isEmpty(), "The pot gives the recipe away");
		Stove.work(player, pot, Deed.COOK, 0, "");
		check(helper.getBlockState(SPOT).getValue(PotBlock.LIT), "No fire");
		Stove.work(player, pot, Deed.TAKE_OUT, 0, "");
		check(pot.parts().size() == 4, "Took something out of a boiling pot");
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!pot.made().isEmpty(), "Still cooks")).thenExecute(() -> {
			Serving made = Serving.in(pot.made()).orElseThrow();
			check(made.dish().title().equals("Harbor Chowder") && pot.made().getCount() == 4 && made.cook().equals("survivor"), "Made " + pot.made().getCount() + " " + made);
			check(count(player, Items.BUCKET) == 1, "The bucket is gone");
			check(Cookbook.of(player).size() == 1 && PlayerSkills.of(player).experience(Skill.COOK) > 120, "Learned " + Cookbook.of(player));
			Stove.work(player, pot, Deed.COLLECT, 0, "");
			check(count(player, Cookery.MEAL) == 4 && pot.made().isEmpty(), "It is still in the pot");
			// From now on, one click does it.
			pack(player, "carrot", "potato", "cod", "cod", "egg", "milk_bucket");
			player.getInventory().getItem(2).setCount(2);
			Stove.work(player, pot, Deed.FILL, 0, "human.chowder");
			check(pot.parts().size() == 4 && count(player, Items.CARROT) == 1 && count(player, Items.EGG) == 1 && count(player, Items.COD) == 1, "Filled with " + pot.parts());
			check(Serving.in(Stove.view(player, pot, false).expected()).orElseThrow().dish().title().equals("Harbor Chowder"), "Does not know it");
			Stove.work(player, pot, Deed.FILL, 0, "human.pie");
			check(pot.parts().size() == 4, "Fills in what the player never learned");
			leave(player);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:kitchen", maxTicks = 400)
	public void aMealHelpsForLong(GameTestHelper helper) {
		ServerPlayer player = cook(helper);
		ServerLevel level = helper.getLevel();
		consume(player, dish(level, "human.roast"));
		check(player.getMaxHealth() == 24 && player.getHealth() == 24 && Boons.level(player, Boon.HEARTH) == 1, "Health " + player.getHealth() + " of " + player.getMaxHealth());
		int left = player.getEffect(Boons.effect(Boon.WALL)).getDuration();
		check(left > 15 * 1200, "Lasts " + left);
		// A snack does not spoil it.
		consume(player, Cookery.plate(level, Kitchen.improvise(List.of(Ingredient.of("apple"), Ingredient.of("apple"))), 1));
		check(Boons.level(player, Boon.WALL) == 2 && Boons.level(player, Boon.ROAD) == 0, "The snack won");
		// A drink goes with it, and what both do adds up, but never above three.
		consume(player, Cookery.bottle(new Pour(Liquor.DWARVEN_ALE, Age.VINTAGE, "apple", "", 0), 1));
		check(Boons.level(player, Boon.WALL) == 3 && Boons.level(player, Boon.ROAD) == 1 && player.getMaxHealth() == 26, "With a drink: " + Boons.of(player).boons());
		check(Drinking.stage(player) != Tipsiness.Stage.SOBER || Liquor.DWARVEN_ALE.strength() < 2, "Not even merry");
		player.removeAllEffects();
		LivingEntity cow = helper.spawn(EntityTypes.COW, 5, 1, 5);
		helper.startSequence().thenIdle(25).thenExecute(() -> {
			check(Boons.level(player, Boon.WALL) == 3, "Milk washes out a meal");
			// The players of these tests have no effects that tick.
			Boons.eat(cow, new Meals.Course("Stew", Map.of(Boon.HEARTH, 3), 2000));
			cow.setHealth(5);
		}).thenWaitUntil(() -> helper.assertTrue(cow.getHealth() > 5, "Nothing heals")).thenExecute(() -> {
			Cookery.forget(player);
			check(player.getMaxHealth() == 20 && Boons.of(player).isEmpty(), "A new life begins full");
			leave(player);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:kitchen")
	public void everyBoonDoesWhatItSays(GameTestHelper helper) {
		ServerPlayer player = cook(helper);
		double speed = player.getSpeed();
		for (Boon boon : Boon.values()) Boons.eat(player, new Meals.Course("Everything", Map.of(boon, 2), 1000 + boon.ordinal()));
		Boons.forget(player);
		Boons.eat(player, new Meals.Course("Everything", Map.of(Boon.ROAD, 2, Boon.DELVE, 2, Boon.CHASE, 2, Boon.CRAFT, 2, Boon.WATCH, 2), 2000));
		check(Math.abs(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) / speed - 1.1) < 0.02, "Speed " + player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) + " after " + speed);
		check(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_BREAK_SPEED) == 1.2, "Digs no faster");
		LivingEntity cow = helper.spawn(EntityTypes.COW, 5, 1, 5), husk = helper.spawn(EntityTypes.HUSK, 6, 1, 6);
		check(Math.abs(Boons.edge(player, cow) - 1.16) < 1e-6 && Boons.edge(player, husk) == 1, "Against a cow " + Boons.edge(player, cow) + ", a husk " + Boons.edge(player, husk));
		check(Boons.practice(player, 100) == 120, "Learns " + Boons.practice(player, 100));
		for (BlockPos pos : BlockPos.betweenClosed(1, 1, 1, 5, 4, 5)) if (pos.getX() == 1 || pos.getX() == 5 || pos.getZ() == 1 || pos.getZ() == 5 || pos.getY() == 4) helper.setBlock(pos.immutable(), Blocks.STONE);
		helper.runAfterDelay(20, () -> {
			check(Math.abs(Boons.shelter(player) - 0.88) < 1e-6, "In the dark " + Boons.shelter(player));
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:kitchen", maxTicks = 200)
	public void aCaskFermentsAndAges(GameTestHelper helper) {
		ServerPlayer player = cook(helper);
		ServerLevel level = helper.getLevel();
		helper.setBlock(SPOT, Cookery.CASK);
		CaskBlockEntity cask = helper.getBlockEntity(SPOT, CaskBlockEntity.class);
		pack(player, "dfworlds:plump_helmet", "apple", "water_bucket", "glass_bottle", "potato");
		player.getInventory().getItem(0).setCount(10);
		player.getInventory().getItem(3).setCount(16);
		for (int slot : new int[] {2, 0, 4, 1}) use(player, cask, slot);
		check(cask.content().pieces() == 8 && cask.content().taste().equals("apple") && !cask.content().isSealed(), "Holds " + cask.content());
		check(player.getInventory().getItem(0).getCount() == 2 && count(player, Items.POTATO) == 1, "Took too much");
		use(player, cask, 2);
		check(cask.content().isSealed() && count(player, Items.BUCKET) == 1 && helper.getBlockState(SPOT).getValue(CaskBlock.SEALED), "Still open");
		use(player, cask, 3);
		check(count(player, Cookery.DRINK) == 0, "Drew something that is not ready");
		age(level, cask, 0.6);
		use(player, cask, 3);
		check(count(player, Cookery.DRINK) == 1 && cask.content().pieces() == 7, "No drink");
		Pour young = Pour.in(player.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Cookery.DRINK)).findFirst().orElseThrow()).orElseThrow();
		check(young.title().equals("Young Dwarven Wine with Apple") && young.boons().equals(Map.of(Boon.DELVE, 1, Boon.ROAD, 1)), "Drew " + young);
		BlockPos at = helper.absolutePos(SPOT);
		helper.runAfterDelay(20, () -> {
			// Under the open sky it stays mellow, however long nobody comes by.
			age(level, cask, 30);
			check(cask.age(level) == Age.MELLOW, "It is " + cask.age(level));
			for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, -1, -2), at.offset(2, 2, 2))) if (!pos.equals(at) && (Math.abs(pos.getX() - at.getX()) == 2 || Math.abs(pos.getZ() - at.getZ()) == 2 || Math.abs(pos.getY() - at.getY() - 0.5) > 1)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
		});
		helper.runAfterDelay(40, () -> {
			check(cask.isCellar(), "Not dark enough");
			check(cask.age(level) == Age.MELLOW, "It aged under the sky: " + cask.age(level));
			age(level, cask, 9);
			check(cask.age(level) == Age.VINTAGE, "In a cellar it is " + cask.age(level));
			// Whoever moves it keeps it.
			List<ItemStack> drops = Block.getDrops(cask.getBlockState(), level, at, cask, player, new ItemStack(Items.IRON_AXE));
			check(drops.size() == 1 && CaskBlockEntity.isSealed(drops.getFirst()), "Drops " + drops);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 7));
			for (int i = 0; i < 7; i++) cask.use(player, player.getMainHandItem());
			check(cask.content() == null && !helper.getBlockState(SPOT).getValue(CaskBlock.SEALED), "Left " + cask.content());
			leave(player);
			helper.succeed();
		});
	}

	private static void use(ServerPlayer player, CaskBlockEntity cask, int slot) {
		player.getInventory().setSelectedSlot(slot);
		cask.use(player, player.getMainHandItem());
	}

	private static void age(ServerLevel level, CaskBlockEntity cask, double days) {
		CaskBlockEntity.Content now = cask.content();
		cask.set(new CaskBlockEntity.Content(now.liquor(), now.pieces(), now.taste(), Cookery.clock(level) - (long) (days * Age.DAY), Cookery.clock(level) - (long) (days * Age.DAY), now.label()));
	}

	@GameTest(environment = "dfworlds-test:kitchen_table", maxTicks = 600)
	public void aFeastDoesMore(GameTestHelper helper) {
		ServerPlayer player = cook(helper), second = CreatureGameTest.survivor(helper, 5, 3), third = CreatureGameTest.survivor(helper, 3, 5);
		ServerLevel level = helper.getLevel();
		helper.setBlock(SPOT, Cookery.TABLE);
		FeastTableBlockEntity table = helper.getBlockEntity(SPOT, FeastTableBlockEntity.class);
		table.call(player);
		for (String key : List.of("human.roast", "human.pie", "dwarf.pie")) table.serve(player, dish(level, key));
		table.serve(player, Cookery.bottle(new Pour(Liquor.CIDER, Age.OLD, "", "", 0), 2));
		check(table.served().size() == 4, "Served " + table.served());
		table.clear(player);
		check(table.served().size() == 3 && count(player, Cookery.DRINK) == 2, "Nothing came back");
		table.serve(player, player.getInventory().getNonEquipmentItems().stream().filter(s -> s.is(Cookery.DRINK)).findFirst().orElseThrow());
		table.call(player);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(table.served().isEmpty(), "Left: " + table.served())).thenExecute(() -> {
			for (ServerPlayer guest : List.of(player, second, third)) check(Boons.level(guest, Boon.WALL) == 2 && Boons.level(guest, Boon.DELVE) == 1 && Boons.level(guest, Boon.ROAD) >= 1, "Got " + Boons.of(guest).boons());
			int left = player.getEffect(Boons.effect(Boon.WALL)).getDuration();
			check(left > 1.4 * 15 * 1200, "Lasts only " + left);
			check(count(player, Items.GLASS_BOTTLE) == 2, "The bottles are gone");
			for (ServerPlayer guest : List.of(player, second, third)) leave(guest);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:kitchen")
	public void aPageTeachesOnce(GameTestHelper helper) {
		ServerPlayer player = cook(helper);
		Recipe local = Recipe.local("One World", 3, "Oakhold", "DWARF");
		player.setItemInHand(InteractionHand.MAIN_HAND, CooksPage.of(local));
		player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
		check(Cookbook.of(player).equals(List.of(local)), "Learned " + Cookbook.of(player));
		check(!Cookbook.learn(player, local, "Again"), "Learned it twice");
		for (int i = 0; i < 200 && Cookbook.of(player).size() == 1; i++) Cookbook.taste(player, Serving.in(dish(helper.getLevel(), "elf.soup")).orElseThrow());
		check(Cookbook.of(player).size() == 2, "Cannot taste what is in it");
		Cookery.forget(player);
		check(Cookbook.of(player).isEmpty(), "A new life knows it all");
		leave(player);
		helper.succeed();
	}
}
