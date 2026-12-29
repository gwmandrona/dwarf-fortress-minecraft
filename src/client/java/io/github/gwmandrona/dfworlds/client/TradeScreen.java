package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.trade.Haggle;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.Stall;
import io.github.gwmandrona.dfworlds.trade.TradePayloads;
import io.github.gwmandrona.dfworlds.trade.TradePayloads.Deal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.Vec3;

/** Trading over the counter of a hall: one tab for each stall, one for what the player sells, and one for the notice board. */
final class TradeScreen extends StoneScreen {
	private static final double REACH = 9;
	private static final int ROW = 16, ROWS = 9, SLOT = 18;
	private static final int LIST_TOP = 28, FOOT = 174;
	/** The left part of the goods and of the pack. The rest is for the thing that was picked. */
	private static final int LIST = 170, PICKED = Look.WIDTH - 2 * MARGIN - LIST - 10;
	private static final int TITLES = 140, TEXT = Look.WIDTH - 2 * MARGIN - TITLES - 10;
	private static final int BUTTON = 18;

	private enum Kind { GOODS, SELL, NOTICES }

	/** @param stall null for everything that a small trader has */
	private record Page(Kind kind, Stall stall) {
	}

	private TradePayloads.Show show;
	private final Vec3 where;
	private Page page;
	private int scroll;
	/** The id of a good, the slot of a thing, or -1. */
	private int picked = -1;
	/** An animal's entity id, or -1. */
	private int beast = -1;
	private String notice = "";
	/** True once the player has said that they want to sell something dear. */
	private boolean isSure;

	private TradeScreen(TradePayloads.Show show, Vec3 where) {
		super(Component.literal(show.title()));
		this.show = show;
		this.where = where;
		page = show.trader() < 0 ? new Page(Kind.NOTICES, null) : new Page(Kind.GOODS, show.stall());
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TradePayloads.Show.TYPE, (show, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof TradeScreen open && open.show.trader() == show.trader()) {
				open.refresh(show);
			} else if (client.gui.screen() == null && show.answer().isEmpty()) {
				client.gui.setScreen(new TradeScreen(show, client.player.position()));
			}
		});
	}

	private void refresh(TradePayloads.Show next) {
		show = next;
		isSure = false;
		if (page.kind == Kind.GOODS && good() == null || page.kind == Kind.SELL && bid() == null) {
			picked = -1;
		}
		if (show.beasts().stream().noneMatch(b -> b.entityId() == beast)) {
			beast = -1;
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, length() - ROWS));
	}

	/** Ends the trade if the trader dies or is left behind. */
	@Override
	public void tick() {
		Entity trader = minecraft.level == null || show.trader() < 0 ? null : minecraft.level.getEntity(show.trader());
		if (minecraft.player == null || !minecraft.player.isAlive() || show.trader() >= 0 && (trader == null || !trader.isAlive() || trader.distanceTo(minecraft.player) > REACH)
			|| show.trader() < 0 && minecraft.player.position().distanceTo(where) > REACH) {
			onClose();
		}
	}

	private void act(Deal deal, int id, int count, int price, String of) {
		ClientPlayNetworking.send(new TradePayloads.Act(show.trader(), deal, id, count, price, of));
	}

	private void open(Page next) {
		page = next;
		scroll = 0;
		picked = -1;
		beast = -1;
		isSure = false;
	}

	/** For tests, which cannot click. */
	void openForTest(boolean sell, Stall stall) {
		open(sell ? new Page(Kind.SELL, null) : new Page(stall == null ? Kind.NOTICES : Kind.GOODS, stall));
	}

	/** For tests. Picks the first thing there is. */
	void pickForTest() {
		if (page.kind == Kind.GOODS) {
			picked = goods().getFirst().id();
		} else if (page.kind == Kind.SELL) {
			picked = show.bids().stream().filter(b -> b.refusal().isEmpty()).findFirst().orElseThrow().slot();
		} else {
			notice = show.notices().getFirst().id();
		}
	}

	/** For tests. Picks a notice by its place on the board. */
	void pickForTest(int at) {
		notice = show.notices().get(at).id();
	}

	TradePayloads.Show shownForTest() {
		return show;
	}

	// --- Drawing ---------------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		tabs(graphics);
		Look.panel(graphics, left, top, false);
		int x = left + MARGIN, y = top + 12;
		String title = show.title() + (page.kind == Kind.SELL ? ": selling" : page.kind == Kind.NOTICES ? ": notices" : page.stall == null ? "" : ": " + page.stall.title().toLowerCase(java.util.Locale.ROOT));
		heading(graphics, title, x, y, Look.WIDTH - 2 * MARGIN);
		switch (page.kind) {
			case GOODS -> drawGoods(graphics);
			case SELL -> drawPack(graphics);
			case NOTICES -> drawNotices(graphics);
		}
		foot(graphics);
	}

	private void tabs(GuiGraphicsExtractor graphics) {
		List<Page> pages = new ArrayList<>();
		if (show.trader() >= 0) {
			if (show.stall() == null) {
				pages.add(new Page(Kind.GOODS, null));
			} else {
				Stall.ALL.forEach(stall -> pages.add(new Page(Kind.GOODS, stall)));
			}
			pages.add(new Page(Kind.SELL, null));
		}
		pages.add(new Page(Kind.NOTICES, null));
		for (int i = 0; i < pages.size(); i++) {
			Page each = pages.get(i);
			String name = each.kind == Kind.SELL ? "Sell" : each.kind == Kind.NOTICES ? "Notice board" : each.stall == null ? "Goods" : each.stall.title();
			tab(graphics, i, pages.size(), name, icon(each), each.equals(page), () -> open(each));
		}
	}

	private static ItemStack icon(Page page) {
		return switch (page.kind) {
			case SELL -> new ItemStack(Mint.item(Coins.Coin.GOLD));
			case NOTICES -> new ItemStack(Items.OAK_SIGN);
			case GOODS -> new ItemStack(page.stall == null ? Items.CHEST : switch (page.stall) {
				case FOOD -> Items.BREAD;
				case ANIMALS -> Items.LEAD;
				case METALS -> Items.IRON_INGOT;
				case ARMS -> Items.IRON_SWORD;
				case MATERIALS -> Items.OAK_LOG;
				case RARITIES -> Items.ENDER_PEARL;
			});
		};
	}

	/** What the trader just said, or something about the prices, and the player's purse below it. */
	private void foot(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + FOOT;
		graphics.fill(x, y - 1, x + Look.WIDTH - 2 * MARGIN, y, Look.HIGHLIGHT);
		String words = !show.answer().isEmpty() ? show.answer() : !show.note().isEmpty() ? show.note()
			: page.kind == Kind.SELL ? "The more you sell in a day, the less you get for more." : "";
		text(graphics, cut(words, Look.WIDTH - 2 * MARGIN), x, y + 3, show.answer().isEmpty() ? Look.FAINT : Look.GOLD);
		text(graphics, "Purse:", x, y + 13, Look.FAINT);
		CoinText.draw(graphics, font, Money.of(minecraft.player), x + 34, y + 13, Look.INK);
	}

	private String cut(String words, int width) {
		return font.width(words) <= width ? words : font.plainSubstrByWidth(words, width - 6) + "...";
	}

	private List<TradePayloads.Good> goods() {
		return show.goods().stream().filter(g -> page.stall == null || g.stall() == page.stall).toList();
	}

	private TradePayloads.Good good() {
		return show.goods().stream().filter(g -> g.id() == picked).findFirst().orElse(null);
	}

	private TradePayloads.Bid bid() {
		return show.bids().stream().filter(b -> b.slot() == picked).findFirst().orElse(null);
	}

	private int length() {
		return page.kind == Kind.GOODS ? goods().size() : page.kind == Kind.NOTICES ? show.notices().size() : 0;
	}

	/** Shows where in a long list the player is. */
	private void bar(GuiGraphicsExtractor graphics, int x, int size) {
		if (size <= ROWS) {
			return;
		}
		int height = ROW * ROWS, y = top + LIST_TOP, thumb = height * ROWS / size;
		graphics.fill(x, y, x + 2, y + height, Look.BAR_BACK);
		int at = y + (height - thumb) * scroll / (size - ROWS);
		graphics.fill(x, at, x + 2, at + thumb, Look.GOLD);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, length() - ROWS));
		return true;
	}

	/** One line of a list. True if the mouse is on it. */
	private boolean row(GuiGraphicsExtractor graphics, int x, int y, int width, boolean isPicked, Runnable pick) {
		boolean over = hovered(graphics, x, y, width, ROW);
		if (isPicked || over) {
			graphics.fill(x, y, x + width, y + ROW, Look.HIGHLIGHT);
		}
		if (isPicked) {
			graphics.fill(x, y, x + 1, y + ROW, Look.GOLD);
		}
		clickable(x, y, width, ROW, pick);
		return over;
	}

	// --- Buying ----------------------------------------------------------------------------------------------------------

	private void drawGoods(GuiGraphicsExtractor graphics) {
		List<TradePayloads.Good> goods = goods();
		int x = left + MARGIN, purse = Money.of(minecraft.player);
		if (goods.isEmpty()) {
			lines(graphics, "Everything is sold. There will be new goods in a few days.", x, top + LIST_TOP + 2, LIST, Look.FAINT);
		}
		for (int i = 0; i < ROWS && scroll + i < goods.size(); i++) {
			TradePayloads.Good good = goods.get(scroll + i);
			int y = top + LIST_TOP + i * ROW;
			boolean over = row(graphics, x, y, LIST - 6, good.id() == picked, () -> picked = good.id());
			graphics.item(good.one(), x + 3, y);
			String count = "x" + good.count();
			int price = Haggle.cost(good.ask(), 1), wide = CoinText.width(font, price);
			CoinText.draw(graphics, font, price, x + LIST - 9 - wide, y + 4, price <= purse ? Look.INK : Look.BAD);
			text(graphics, cut(nameOf(good), LIST - 38 - wide - font.width(count)), x + 22, y + 4, colorOf(good.one()));
			text(graphics, count, x + LIST - 14 - wide - font.width(count), y + 4, Look.FAINT);
			if (over && good.name().isEmpty() && hovered(graphics, x, y, 20, ROW)) {
				graphics.setTooltipForNextFrame(font, good.one(), graphics.mouseX(), graphics.mouseY());
			}
		}
		bar(graphics, x + LIST - 4, goods.size());
		TradePayloads.Good good = good();
		if (good == null) {
			if (!goods.isEmpty()) {
				lines(graphics, "Pick something to see what it costs.", x + LIST + 10, top + LIST_TOP + 2, PICKED, Look.FAINT);
			}
			return;
		}
		int y = drawPicked(graphics, good.one(), nameOf(good), good.name().isEmpty());
		text(graphics, good.count() == 1 ? "The only one" : good.count() + " for sale", x + LIST + 10, y, Look.FAINT);
		LinkedHashSet<Integer> counts = new LinkedHashSet<>(good.one().getMaxStackSize() == 1 || !good.name().isEmpty() ? List.of(1, good.count()) : List.of(1, 8, 32, good.count()));
		counts.removeIf(count -> count > good.count());
		y = top + FOOT - 6 - BUTTON * counts.size();
		for (int count : counts) {
			int cost = Haggle.cost(good.ask(), count);
			deal(graphics, "Buy " + (count == good.count() && count > 1 ? "all" : count), cost, y, cost <= purse, () -> act(Deal.BUY, good.id(), count, cost, ""));
			y += BUTTON;
		}
	}

	/** As in Minecraft's own tooltips. */
	private static int colorOf(ItemStack stack) {
		return switch (stack.getRarity()) {
			case COMMON -> Look.INK;
			case UNCOMMON -> 0xffffff80;
			case RARE -> 0xff80ffff;
			case EPIC -> 0xffff9cff;
		};
	}

	private static String nameOf(TradePayloads.Good good) {
		ItemEnchantments spells = good.one().getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
		if (spells.size() == 1) {
			var spell = spells.entrySet().iterator().next();
			return Enchantment.getFullname(spell.getKey(), spell.getIntValue()).getString();
		}
		return good.name().isEmpty() ? good.one().getHoverName().getString() : good.name();
	}

	/** The thing that was picked, with everything Minecraft says about it as long as the mouse is on it. @return the y below it */
	private int drawPicked(GuiGraphicsExtractor graphics, ItemStack stack, String name, boolean hasTooltip) {
		int x = left + MARGIN + LIST + 10, y = top + LIST_TOP;
		graphics.outline(x, y, 20, 20, Look.FAINT);
		graphics.item(stack, x + 2, y + 2);
		if (hasTooltip && hovered(graphics, x, y, PICKED, 20)) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
		}
		List<FormattedCharSequence> words = font.split(Component.literal(name), PICKED - 25);
		int line = y + (words.size() == 1 ? 6 : 1);
		for (FormattedCharSequence each : words.subList(0, Math.min(4, words.size()))) {
			graphics.text(font, each, x + 25, line, Look.INK, true);
			line += 9;
		}
		return Math.max(y + 24, line + 3);
	}

	/** A button with a price on its right side. */
	private void deal(GuiGraphicsExtractor graphics, String label, int copper, int y, boolean works, Runnable action) {
		int x = left + MARGIN + LIST + 10;
		button(graphics, "", x, y, PICKED, works ? action : () -> { });
		text(graphics, label, x + 5, y + 4, works ? Look.INK : Look.FAINT);
		CoinText.draw(graphics, font, copper, x + PICKED - 5 - CoinText.width(font, copper), y + 4, works ? Look.INK : Look.BAD);
	}

	// --- Selling ---------------------------------------------------------------------------------------------------------

	private int payFor(TradePayloads.Bid bid, int count) {
		return bid.isRare() ? (int) (bid.bid() * count + 1e-6) : Haggle.pay(bid.bid() * count, show.sold(), show.hall());
	}

	private void drawPack(GuiGraphicsExtractor graphics) {
		Inventory things = minecraft.player.getInventory();
		int x = left + MARGIN, y = top + LIST_TOP;
		for (TradePayloads.Bid bid : show.bids()) {
			// Whoever wears something has to take it off first.
			if (bid.slot() >= Inventory.INVENTORY_SIZE || things.getItem(bid.slot()).isEmpty()) {
				continue;
			}
			int row = bid.slot() < 9 ? 3 : bid.slot() / 9 - 1, sx = x + bid.slot() % 9 * SLOT, sy = y + row * SLOT + (row == 3 ? 4 : 0);
			slot(graphics, bid, things.getItem(bid.slot()), sx, sy);
		}
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			int row = slot < 9 ? 3 : slot / 9 - 1;
			graphics.outline(x + slot % 9 * SLOT, y + row * SLOT + (row == 3 ? 4 : 0), SLOT, SLOT, slot == picked ? Look.GOLD : Look.HIGHLIGHT);
		}
		y += 4 * SLOT + 10;
		if (show.beasts().isEmpty()) {
			lines(graphics, "Lead an animal here to sell it. Shift-click sells a stack at once.", x, y, LIST - 8, Look.FAINT);
		}
		for (TradePayloads.Beast each : show.beasts().subList(0, Math.min(4, show.beasts().size()))) {
			row(graphics, x, y, LIST - 6, each.entityId() == beast, () -> {
				beast = each.entityId();
				picked = -1;
				isSure = false;
			});
			text(graphics, cut(each.name().isEmpty() ? each.kind() : each.name() + ", " + each.kind().toLowerCase(java.util.Locale.ROOT), LIST - 60), x + 5, y + 4, Look.INK);
			CoinText.draw(graphics, font, each.pay(), x + LIST - 11 - CoinText.width(font, each.pay()), y + 4, Look.INK);
			y += ROW;
		}
		drawSale(graphics, things);
	}

	private void slot(GuiGraphicsExtractor graphics, TradePayloads.Bid bid, ItemStack stack, int x, int y) {
		graphics.item(stack, x + 1, y + 1);
		graphics.itemDecorations(font, stack, x + 1, y + 1);
		if (!bid.refusal().isEmpty() || payFor(bid, stack.getCount()) == 0) {
			graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xb0202024);
		}
		clickable(x, y, SLOT, SLOT, () -> {
			picked = bid.slot();
			beast = -1;
			isSure = false;
			int pay = payFor(bid, stack.getCount());
			if (minecraft.hasShiftDown() && !bid.isDear() && bid.refusal().isEmpty() && pay > 0) {
				act(Deal.SELL, bid.slot(), stack.getCount(), pay, "");
			}
		});
		if (hovered(graphics, x, y, SLOT, SLOT)) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
		}
	}

	private void drawSale(GuiGraphicsExtractor graphics, Inventory things) {
		int x = left + MARGIN + LIST + 10;
		TradePayloads.Beast led = show.beasts().stream().filter(b -> b.entityId() == beast).findFirst().orElse(null);
		if (led != null) {
			int y = lines(graphics, led.name().isEmpty() ? led.kind() : led.name(), x, top + LIST_TOP + 2, PICKED, Look.INK);
			if (isSure) {
				lines(graphics, "You will not see it again.", x, y + 4, PICKED, Look.BAD);
			}
			boolean asks = !led.name().isEmpty() && !isSure;
			deal(graphics, isSure ? "Yes, sell" : "Sell", led.pay(), top + FOOT - 6 - BUTTON, led.pay() > 0, asks ? () -> isSure = true : () -> act(Deal.SELL_BEAST, led.entityId(), 1, led.pay(), ""));
			return;
		}
		TradePayloads.Bid bid = bid();
		ItemStack stack = bid == null ? ItemStack.EMPTY : things.getItem(bid.slot());
		if (stack.isEmpty()) {
			lines(graphics, "Pick something to see what you would get for it.", x, top + LIST_TOP + 2, PICKED, Look.FAINT);
			return;
		}
		int y = drawPicked(graphics, stack, stack.getHoverName().getString(), true);
		if (!bid.refusal().isEmpty()) {
			lines(graphics, bid.refusal(), x, y, PICKED, Look.BAD);
			return;
		}
		if (payFor(bid, stack.getCount()) == 0) {
			lines(graphics, "Not worth a single copper here today.", x, y, PICKED, Look.BAD);
			return;
		}
		if (isSure) {
			lines(graphics, "It is a good piece. Really sell it?", x, y, PICKED, Look.BAD);
		} else if (bid.isRare()) {
			lines(graphics, "They never tire of finds like this.", x, y, PICKED, Look.FAINT);
		}
		LinkedHashSet<Integer> counts = new LinkedHashSet<>(List.of(1, Math.max(1, stack.getCount() / 2), stack.getCount()));
		counts.removeIf(count -> payFor(bid, count) == 0);
		y = top + FOOT - 6 - BUTTON * counts.size();
		for (int count : counts) {
			int pay = payFor(bid, count);
			String label = isSure ? "Yes, sell" : "Sell " + (count == stack.getCount() && count > 1 ? "all" : count);
			deal(graphics, label, pay, y, true, bid.isDear() && !isSure ? () -> isSure = true : () -> act(Deal.SELL, bid.slot(), count, pay, ""));
			y += BUTTON;
		}
	}

	// --- The board -------------------------------------------------------------------------------------------------------

	private void drawNotices(GuiGraphicsExtractor graphics) {
		List<Notice> notices = show.notices();
		int x = left + MARGIN;
		if (notices.isEmpty()) {
			lines(graphics, "Nobody here needs help at the moment.", x, top + LIST_TOP + 2, TITLES, Look.FAINT);
			return;
		}
		for (int i = 0; i < ROWS && scroll + i < notices.size(); i++) {
			Notice each = notices.get(scroll + i);
			int y = top + LIST_TOP + i * ROW;
			row(graphics, x, y, TITLES - 6, each.id().equals(notice), () -> notice = each.id());
			Look.diamond(graphics, x + 7, y + 7, each.state() == Notice.State.TAKEN ? Look.GOOD : each.state() == Notice.State.NEWS ? Look.FAINT : Look.GOLD);
			text(graphics, cut(each.title(), TITLES - 24), x + 15, y + 4, Look.INK);
		}
		bar(graphics, x + TITLES - 4, notices.size());
		x += TITLES + 10;
		Notice open = notices.stream().filter(n -> n.id().equals(notice)).findFirst().orElse(null);
		if (open == null) {
			lines(graphics, "Pick a notice to read it. What you promise goes into your journal.", x, top + LIST_TOP + 2, TEXT, Look.FAINT);
			return;
		}
		int y = lines(graphics, open.title(), x, top + LIST_TOP, TEXT, Look.GOLD) + 2;
		y = lines(graphics, open.text(), x, y, TEXT, Look.INK) + 2;
		if (!open.pay().isEmpty()) {
			lines(graphics, "Pay: " + open.pay() + ".", x, y, TEXT, Look.GOLD);
		}
		if (open.state() == Notice.State.OPEN) {
			button(graphics, open.id().startsWith("job:hire") ? "I want this job" : "I promise to do it", x, top + FOOT - 6 - BUTTON, TEXT, () -> act(Deal.PROMISE, 0, 1, 0, open.id()));
		} else if (open.state() == Notice.State.TAKEN) {
			text(graphics, "You promised to do this.", x, top + FOOT - 6 - BUTTON + 4, Look.GOOD);
		}
	}
}
