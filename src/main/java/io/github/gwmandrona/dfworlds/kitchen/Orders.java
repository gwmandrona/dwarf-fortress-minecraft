package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.trade.Stock;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** What the cook of a town needs somebody else to make. There is a new order whenever the traders get new goods. */
public final class Orders {
	private Orders() {}

	static void init() {
		NoticeBoard.add("kitchen", new NoticeBoard.Source() {
			@Override
			public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
				Wanted order = at(level, site);
				if (reader != null && isFilled(reader, order)) return List.of();
				return List.of(new Notice("order", "Food wanted", "The cook needs " + order.words() + ". " + order.reason() + " Bring it to them within a few days.", Coins.silverWords(order.pay()), Notice.State.NEWS));
			}

			@Override
			public String accept(ServerPlayer player, StoryLevel story, int site, String id) { return null; }
		});
	}

	/** Follows from the town and the day, so nothing of it is saved. */
	public static Wanted at(ServerLevel level, int site) { return Wanted.of(site, Math.floorDiv(level.getDefaultClockTime(), (long) Age.DAY * Stock.DAYS)); }

	public static boolean isFilled(ServerPlayer player, Wanted order) { return Cookbook.hasFilled(player, order.key()); }

	private static boolean isMetBy(ServerLevel level, Wanted order, ItemStack stack) {
		if (order.boon() == null) return Pour.in(stack).filter(p -> p.age().compareTo(order.age()) >= 0).isPresent();
		return Serving.in(stack).filter(s -> s.dish().boons().containsKey(order.boon()) && s.freshness(Cookery.clock(level)) != Freshness.OLD).isPresent();
	}

	/** Whether the player carries enough of what is wanted. */
	public static boolean canFill(ServerPlayer player, Wanted order) {
		int count = 0;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) if (isMetBy(player.level(), order, player.getInventory().getItem(slot))) count += player.getInventory().getItem(slot).getCount();
		return count >= order.count() && !isFilled(player, order);
	}

	/** Takes them. False if the player has too few. The pay is up to whoever asked. */
	public static boolean fill(ServerPlayer player, Wanted order) {
		if (!canFill(player, order)) return false;
		int left = order.count();
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE && left > 0; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!isMetBy(player.level(), order, stack)) continue;
			int part = Math.min(left, stack.getCount());
			stack.shrink(part);
			left -= part;
		}
		Cookbook.fill(player, order.key());
		return true;
	}
}
