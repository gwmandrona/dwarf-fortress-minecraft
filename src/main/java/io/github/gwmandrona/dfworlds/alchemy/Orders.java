package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.trade.Stock;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** What the apothecary of a town needs somebody else to brew. There is a new order whenever the traders get new goods. */
public final class Orders {
	private static final int PAY = 12, STRONG = 6, DAY = 24_000;
	private static final List<String> REASONS = List.of("The guard asked for it.", "A sick child cannot wait for my next batch.", "My own still is cracked.", "Somebody rich wants it, and will not say why.",
		"The miners need it before they dig on.", "Travelers bought all I had.");

	/** @param strength the least that will do */
	public record Order(String key, Form form, Virtue virtue, int strength, int pay, String reason) {
		public String words() {
			String title = virtue.name(form == Form.DRAUGHT || form == Form.SALVE);
			return "a " + form.name().toLowerCase(Locale.ROOT) + " of " + title + (strength > 1 ? ", at least of strength " + "I".repeat(strength) : "");
		}

		boolean isMetBy(ItemStack stack) { return Vial.in(stack).filter(v -> v.brew().form() == form && v.brew().strength() >= strength && (v.brew().virtue() == virtue || v.brew().twin().filter(virtue::equals).isPresent())).isPresent(); }
	}

	private Orders() {}

	static void init() {
		NoticeBoard.add("alchemy", new NoticeBoard.Source() {
			@Override
			public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
				Order order = at(level, site);
				if (reader != null && isFilled(reader, order)) return List.of();
				return List.of(new Notice("order", "Brew wanted", "The apothecary needs " + order.words() + ". " + order.reason() + " Bring it to them within a few days.", Coins.silverWords(order.pay()), Notice.State.NEWS));
			}

			@Override
			public String accept(ServerPlayer player, StoryLevel story, int site, String id) { return null; }
		});
	}

	/** Follows from the town and the day, so nothing of it is saved. */
	public static Order at(ServerLevel level, int site) {
		long period = Math.floorDiv(level.getDefaultClockTime(), (long) DAY * Stock.DAYS);
		Random random = new Random(site * 7_349L + period * 31);
		random.nextInt();
		Rules rules = Alchemy.rules(level);
		Form form = Form.values()[random.nextInt(Form.values().length)];
		Virtue virtue = rules.virtue(random.nextInt(Rules.ESSENCES));
		int strength = random.nextInt(3) == 0 ? 2 : 1;
		return new Order(site + "/" + period, form, virtue, strength, PAY + STRONG * (strength - 1) + random.nextInt(4), REASONS.get(random.nextInt(REASONS.size())));
	}

	public static boolean isFilled(ServerPlayer player, Order order) { return Notebook.hasFilled(player, order.key()); }

	/** Whether the player carries what is wanted. */
	public static boolean canFill(ServerPlayer player, Order order) { return !isFilled(player, order) && slotOf(player, order) >= 0; }

	/** The weakest that will do. */
	private static int slotOf(ServerPlayer player, Order order) {
		int best = -1, strength = Integer.MAX_VALUE;
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!order.isMetBy(stack) || Vial.in(stack).orElseThrow().brew().strength() >= strength) continue;
			best = slot;
			strength = Vial.in(stack).orElseThrow().brew().strength();
		}
		return best;
	}

	/** Takes one of them. False if the player has none. The pay is up to whoever asked. */
	public static boolean fill(ServerPlayer player, Order order) {
		if (!canFill(player, order)) return false;
		player.getInventory().getItem(slotOf(player, order)).shrink(1);
		Notebook.fill(player, order.key());
		return true;
	}
}
