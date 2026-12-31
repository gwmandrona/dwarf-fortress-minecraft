package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads.Act;
import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads.Deed;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The server's side of the kitchen screen. Everything that a client asks for is checked here. */
final class Stove {
	private Stove() {}

	static void init() { ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (act, context) -> act(context.player(), act)); }

	static boolean isNear(ServerPlayer player, PotBlockEntity pot) {
		return player.isAlive() && pot.getLevel() == player.level() && !pot.isRemoved() && player.distanceToSqr(Vec3.atCenterOf(pot.getBlockPos())) <= PotBlockEntity.REACH * PotBlockEntity.REACH;
	}

	static void open(ServerPlayer player, PotBlockEntity pot) {
		if (!ServerPlayNetworking.canSend(player, KitchenPayloads.Pot.TYPE)) return;
		pot.watch(player);
		KitchenPayloads.sendBook(player, false);
		ServerPlayNetworking.send(player, view(player, pot, true));
	}

	static void show(ServerPlayer player, PotBlockEntity pot) {
		if (ServerPlayNetworking.canSend(player, KitchenPayloads.Pot.TYPE)) ServerPlayNetworking.send(player, view(player, pot, false));
	}

	static KitchenPayloads.Pot view(ServerPlayer player, PotBlockEntity pot, boolean opens) {
		List<Ingredient> parts = pot.ingredients();
		ItemStack expected = ItemStack.EMPTY;
		if (parts.size() >= Kitchen.LEAST) {
			Recipe recipe = Kitchen.find(parts, Cookbook.of(player));
			expected = Cookery.plate(recipe == null ? Kitchen.improvise(parts) : recipe.dish(parts), Cookery.clock(player.level()) / Freshness.QUARTER, Cookery.skill(player), "", parts.size());
		}
		return new KitchenPayloads.Pot(pot.getBlockPos(), List.copyOf(pot.parts()), pot.made(), expected, pot.progress(), pot.word(), opens);
	}

	private static void act(ServerPlayer player, Act act) {
		if (act.deed() == Deed.BOOK) {
			KitchenPayloads.sendBook(player, true);
		} else if (player.level().isLoaded(act.pos()) && player.level().getBlockEntity(act.pos()) instanceof PotBlockEntity pot) {
			if (act.deed() == Deed.LEAVE) pot.leave(player);
			else if (isNear(player, pot) && !player.isSpectator()) work(player, pot, act.deed(), act.number(), act.recipe());
		}
	}

	static void work(ServerPlayer player, PotBlockEntity pot, Deed deed, int number, String key) {
		Inventory pack = player.getInventory();
		switch (deed) {
			case PUT -> {
				if (number < 0 || number >= Inventory.INVENTORY_SIZE) return;
				String problem = pot.put(pack.getItem(number));
				if (problem != null) pot.say(problem);
				else player.level().playSound(null, pot.getBlockPos(), SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.8F, 1);
			}
			case TAKE_OUT -> give(player, pot.takeOut(number));
			case COLLECT -> give(player, pot.collect());
			case COOK -> pot.light(player);
			case FILL -> {
				Recipe recipe = Recipe.of(key, Cookbook.of(player));
				if (recipe != null) fill(player, pot, recipe);
			}
			default -> { }
		}
	}

	static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
	}

	/** Puts in what a recipe takes, as far as the player has it. */
	private static void fill(ServerPlayer player, PotBlockEntity pot, Recipe recipe) {
		if (pot.isLit()) return;
		while (!pot.parts().isEmpty()) give(player, pot.takeOut(0));
		String missing = "";
		// Whatever asks for one certain thing comes first, or it would go to something that takes any of a kind.
		for (boolean open : new boolean[] {false, true}) for (String need : recipe.needs()) if (Recipe.isOpen(need) == open && !put(player, pot, need)) missing = need;
		if (!missing.isEmpty()) pot.say("You have no " + (Recipe.isOpen(missing) ? Fare.valueOf(missing).any().toLowerCase(java.util.Locale.ROOT).replaceFirst("^any ", "") : Alchemy.stackOf(missing).getHoverName().getString().toLowerCase(java.util.Locale.ROOT)) + " left.");
	}

	private static boolean put(ServerPlayer player, PotBlockEntity pot, String need) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			Ingredient part = Cookery.ingredientOf(stack);
			if (part != null && Recipe.takes(need, part)) return pot.put(stack) == null;
		}
		return false;
	}
}
