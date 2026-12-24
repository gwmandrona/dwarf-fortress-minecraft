package io.github.gwmandrona.dfworlds.civic;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Takes things from a player, and gives them. */
public final class Purse {
	private static final List<String> NO_PLURAL = List.of("s", "bread", "leather", "coal", "wool", "meal");

	private Purse() {
	}

	static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	/** Things with a name of their own are keepsakes, too easily given away by mistake. */
	private static Predicate<ItemStack> plain(Item item) {
		return stack -> stack.is(item) && !stack.has(DataComponents.CUSTOM_NAME) && !stack.isEnchanted();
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

	static boolean pay(ServerPlayer player, int emeralds) {
		return take(player, Items.EMERALD, emeralds);
	}

	public static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty() && !player.addItem(stack)) {
			player.spawnAtLocation(player.level(), stack);
		}
	}

	/** Such as "4 lanterns". */
	static String describe(Demand demand) {
		String name = new ItemStack(item(demand.item())).getHoverName().getString().toLowerCase(Locale.ROOT);
		if (demand.count() == 1 || NO_PLURAL.stream().anyMatch(name::endsWith)) {
			return demand.count() + " " + name;
		}
		return demand.count() + " " + (name.endsWith("shelf") ? name.substring(0, name.length() - 1) + "ves" : name.endsWith("ch") ? name + "es" : name + "s");
	}
}
