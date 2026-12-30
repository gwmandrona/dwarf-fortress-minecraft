package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.fortress.Work;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Takes things from a player, and gives them. */
public final class Purse {
	private static final List<String> NO_PLURAL = List.of("s", "bread", "leather", "coal", "wool", "meal", "wheat", "string", "paper", "dust", "lazuli", "andesite", "terracotta", "glass");

	private Purse() {
	}

	public static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	/** Things with a name of their own are keepsakes, too easily given away by mistake. So are alloys. */
	private static Predicate<ItemStack> plain(Item item) {
		return stack -> stack.is(item) && !stack.has(DataComponents.CUSTOM_NAME) && !stack.isEnchanted() && !stack.has(Cast.TYPE);
	}

	public static int count(ServerPlayer player, Item item) {
		return player.getInventory().clearOrCountMatchingItems(plain(item), true, 0, player.inventoryMenu.getCraftSlots());
	}

	/** Takes all of it or nothing. */
	public static boolean take(ServerPlayer player, Item item, int count) {
		if (count(player, item) < count) {
			return false;
		}
		if (count > 0) {
			player.getInventory().clearOrCountMatchingItems(plain(item), false, count, player.inventoryMenu.getCraftSlots());
		}
		return true;
	}

	static boolean pay(ServerPlayer player, int silver) {
		return Money.take(player, Coins.silver(silver));
	}

	public static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty() && !player.addItem(stack)) {
			player.spawnAtLocation(player.level(), stack);
		}
	}

	/** Such as "4 lanterns". */
	public static String describe(Demand demand) {
		return describe(demand.item(), demand.count());
	}

	public static String describe(String item, int count) {
		String name = item.equals(Work.ALE) ? item : new ItemStack(item(item)).getHoverName().getString().toLowerCase(Locale.ROOT);
		if (count == 1 || item.equals(Work.ALE) || NO_PLURAL.stream().anyMatch(name::endsWith)) {
			return count + " " + name;
		}
		// Such as blocks of iron, and bottles o' enchanting.
		int of = name.indexOf(" o");
		if (of > 0 && (name.startsWith(" of ", of) || name.startsWith(" o' ", of))) {
			return count + " " + name.substring(0, of) + "s" + name.substring(of);
		}
		return count + " " + (name.endsWith("shelf") ? name.substring(0, name.length() - 1) + "ves" : name.endsWith("ch") ? name + "es" : name + "s");
	}
}
