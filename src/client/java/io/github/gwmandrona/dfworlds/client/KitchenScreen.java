package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.kitchen.Boon;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.kitchen.Fare;
import io.github.gwmandrona.dfworlds.kitchen.Ingredient;
import io.github.gwmandrona.dfworlds.kitchen.Kitchen;
import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads;
import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads.Deed;
import io.github.gwmandrona.dfworlds.kitchen.MealItem;
import io.github.gwmandrona.dfworlds.kitchen.Recipe;
import io.github.gwmandrona.dfworlds.kitchen.Serving;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A cooking pot, and the recipes that a player knows. */
final class KitchenScreen extends StoneScreen {
	private static final int SLOT = 18, ROW = 16, ROWS = 11;
	private static final int LIST_TOP = 28, LIST = 9 * SLOT, SIDE = Look.WIDTH - 2 * MARGIN - LIST - 12;

	enum Page { POT, COOKBOOK }

	private static List<Recipe> known = List.of();

	/** Null if the player only reads the cookbook. */
	private KitchenPayloads.Pot pot;
	private Page page;
	private Recipe chosen;
	private int scroll;

	private KitchenScreen(KitchenPayloads.Pot pot) {
		super(Component.literal("Cooking"));
		this.pot = pot;
		page = pot == null ? Page.COOKBOOK : Page.POT;
	}

	static void register() {
		MealItem.time = () -> Minecraft.getInstance().level == null ? -1 : Cookery.clock(Minecraft.getInstance().level);
		ClientPlayNetworking.registerGlobalReceiver(KitchenPayloads.Book.TYPE, (sent, context) -> {
			known = sent.recipes();
			Minecraft client = context.client();
			if (sent.opens() && !(client.gui.screen() instanceof KitchenScreen)) client.gui.setScreen(new KitchenScreen(null));
		});
		ClientPlayNetworking.registerGlobalReceiver(KitchenPayloads.Pot.TYPE, (sent, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof KitchenScreen open && open.pot != null && open.pot.pos().equals(sent.pos())) open.pot = sent;
			else if (sent.opens() && client.gui.screen() == null) client.gui.setScreen(new KitchenScreen(sent));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> known = List.of()));
	}

	/** Asks for the cookbook, which opens once it arrives. */
	static void openBook() { send(BlockPos.ZERO, Deed.BOOK, 0, ""); }

	private static void send(BlockPos pos, Deed deed, int number, String recipe) {
		if (ClientPlayNetworking.canSend(KitchenPayloads.Act.TYPE)) ClientPlayNetworking.send(new KitchenPayloads.Act(pos, deed, number, recipe));
	}

	private void act(Deed deed, int number) { send(pot == null ? BlockPos.ZERO : pot.pos(), deed, number, ""); }

	@Override
	public void removed() {
		if (pot != null) act(Deed.LEAVE, 0);
		super.removed();
	}

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive() || pot != null && (!minecraft.player.position().closerThan(Vec3.atCenterOf(pot.pos()), 8) || !minecraft.level.getBlockState(pot.pos()).is(Cookery.POT))) onClose();
	}

	/** For tests, which cannot click. */
	void openForTest(Page next, int recipe) {
		page = next;
		chosen = recipe < 0 || recipe >= known.size() ? null : known.get(recipe);
	}

	KitchenPayloads.Pot potForTest() { return pot; }

	void actForTest(Deed deed, int number, String recipe) { send(pot.pos(), deed, number, recipe); }

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		if (pot != null) {
			tab(graphics, 0, 2, "Pot", new ItemStack(Cookery.POT_ITEM), page == Page.POT, () -> page = Page.POT);
			tab(graphics, 1, 2, "Cookbook", new ItemStack(Cookery.PAGE), page == Page.COOKBOOK, () -> page = Page.COOKBOOK);
		}
		Look.panel(graphics, left, top, false);
		heading(graphics, page == Page.POT ? "Cooking pot" : "Your cookbook", left + MARGIN, top + 12, Look.WIDTH - 2 * MARGIN);
		if (page == Page.POT) drawPot(graphics);
		else drawBook(graphics);
	}

	// --- The pot ---------------------------------------------------------------------------------------------------------

	private void drawPot(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP;
		drawPack(graphics, x, y);
		y += 4 * SLOT + 12;
		text(graphics, "In the pot", x, y, Look.FAINT);
		y += 11;
		for (int i = 0; i < Kitchen.MOST; i++) {
			int at = i;
			box(graphics, i < pot.parts().size() ? pot.parts().get(i) : ItemStack.EMPTY, x + i * SLOT, y, Look.FAINT, "Two to five things. Each makes one serving, and the same twice is fine.", () -> act(Deed.TAKE_OUT, at));
		}
		Look.arrow(graphics, x + 5 * SLOT + 10, y + 5, 1, pot.work() > 0 ? Look.GOLD : Look.FAINT);
		box(graphics, pot.made(), x + 6 * SLOT + 8, y, pot.made().isEmpty() ? Look.FAINT : Look.GOOD, "What comes out.", () -> act(Deed.COLLECT, 0));
		y += SLOT + 7;
		graphics.fill(x, y, x + LIST, y + 5, Look.BAR_BACK);
		graphics.fill(x, y, x + Math.round(LIST * pot.work()), y + 5, Look.GOLD);
		y += 11;
		if (pot.work() > 0) text(graphics, "It cooks.", x, y + 4, Look.GOLD);
		else if (!pot.made().isEmpty()) button(graphics, "Take it out", x, y, LIST, () -> act(Deed.COLLECT, 0));
		else if (pot.parts().size() >= Kitchen.LEAST) button(graphics, "Cook", x, y, LIST, () -> act(Deed.COOK, 0));
		lines(graphics, pot.word().isEmpty() ? "Click on food to put it in. What is dark is no use here." : pot.word(), x, y + 21, LIST, pot.word().isEmpty() ? Look.FAINT : Look.GOLD);
		drawExpected(graphics, x + LIST + 12, top + LIST_TOP);
	}

	private void drawExpected(GuiGraphicsExtractor graphics, int x, int y) {
		ItemStack shown = pot.made().isEmpty() ? pot.expected() : pot.made();
		Serving serving = Serving.in(shown).orElse(null);
		if (serving == null) {
			lines(graphics, "Put in two things or more, and you will see what becomes of them. Three that are good for the same make it stronger. Recipes make the best dishes.", x, y, SIDE, Look.FAINT);
			return;
		}
		graphics.item(shown, x, y);
		int right = lines(graphics, serving.dish().title(), x + 20, y, SIDE - 20, serving.dish().recipe().isEmpty() ? Look.INK : Look.GOLD);
		y = Math.max(y + 18, right) + 4;
		text(graphics, shown.getCount() + " servings", x, y, Look.FAINT);
		text(graphics, serving.dish().minutes() + " minutes", x, y + 10, Look.FAINT);
		y = drawBoons(graphics, serving.dish().boons(), x, y + 24);
		lines(graphics, (serving.dish().style().isHot() ? "Best while hot. " : "") + "Fresh for " + serving.dish().style().days() + " days.", x, y, SIDE, Look.FAINT);
	}

	private int drawBoons(GuiGraphicsExtractor graphics, Map<Boon, Integer> boons, int x, int y) {
		for (Map.Entry<Boon, Integer> each : boons.entrySet()) {
			y = lines(graphics, each.getKey().title(each.getValue()), x, y, SIDE, Look.GOOD);
			y = lines(graphics, each.getKey().effect(each.getValue()), x, y, SIDE, Look.INK) + 4;
		}
		return y;
	}

	/** Everything the player carries. What nobody cooks with is dark. */
	private void drawPack(GuiGraphicsExtractor graphics, int x, int y) {
		Inventory things = minecraft.player.getInventory();
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			int row = slot < 9 ? 3 : slot / 9 - 1, sx = x + slot % 9 * SLOT, sy = y + row * SLOT + (row == 3 ? 4 : 0), number = slot;
			graphics.outline(sx, sy, SLOT, SLOT, Look.HIGHLIGHT);
			ItemStack stack = things.getItem(slot);
			if (stack.isEmpty()) continue;
			graphics.item(stack, sx + 1, sy + 1);
			graphics.itemDecorations(font, stack, sx + 1, sy + 1);
			if (Cookery.ingredientOf(stack) == null) graphics.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xb0202024);
			else clickable(sx, sy, SLOT, SLOT, () -> act(Deed.PUT, number));
			if (hovered(graphics, sx, sy, SLOT, SLOT)) tooltip(graphics, stack);
		}
	}

	private void tooltip(GuiGraphicsExtractor graphics, ItemStack stack) {
		Ingredient part = Cookery.ingredientOf(stack);
		if (part == null) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
			return;
		}
		String fare = part.fare().title();
		List<Component> words = new ArrayList<>(List.of(stack.getHoverName(), Component.literal("Counts as " + fare).withColor(Look.FAINT & 0xffffff),
			Component.literal(part.boon().title() + ", " + part.boon().plan()).withColor(Look.GOOD & 0xffffff)));
		graphics.setTooltipForNextFrame(font, words, Optional.empty(), graphics.mouseX(), graphics.mouseY());
	}

	private void box(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int edge, String hint, Runnable click) {
		graphics.fill(x, y, x + SLOT, y + SLOT, 0x60000000);
		graphics.outline(x, y, SLOT, SLOT, edge);
		if (!stack.isEmpty()) {
			graphics.item(stack, x + 1, y + 1);
			graphics.itemDecorations(font, stack, x + 1, y + 1);
			clickable(x, y, SLOT, SLOT, click);
		}
		if (!hovered(graphics, x, y, SLOT, SLOT)) return;
		if (stack.isEmpty()) graphics.setTooltipForNextFrame(font, font.split(Component.literal(hint), 180), graphics.mouseX(), graphics.mouseY());
		else tooltip(graphics, stack);
	}

	// --- The cookbook ----------------------------------------------------------------------------------------------------

	private void drawBook(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP;
		if (known.isEmpty()) {
			lines(graphics, "You know no recipes yet. Cooks in towns teach them, old pages have them, and sometimes you can taste how a dish is made. If you put the right things into a pot by chance, you find out as well.", x, y, LIST, Look.FAINT);
			return;
		}
		for (int i = 0; i < ROWS && scroll + i < known.size(); i++) {
			Recipe each = known.get(scroll + i);
			int row = y + i * ROW;
			if (each == chosen || hovered(graphics, x, row, LIST, ROW)) graphics.fill(x, row, x + LIST, row + ROW, Look.HIGHLIGHT);
			if (each == chosen) graphics.fill(x, row, x + 1, row + ROW, Look.GOLD);
			String title = font.width(each.title()) <= LIST - 10 ? each.title() : font.plainSubstrByWidth(each.title(), LIST - 18) + "...";
			text(graphics, title, x + 6, row + 4, each.site() >= 0 ? Look.GOLD : Look.INK);
			clickable(x, row, LIST, ROW, () -> chosen = each);
		}
		if (known.size() > ROWS) text(graphics, "Scroll for more", x, y + ROWS * ROW + 4, Look.FAINT);
		int side = x + LIST + 12;
		if (chosen == null) {
			lines(graphics, "Pick a dish to see what goes into it. Golden ones are the pride of one town.", side, y, SIDE, Look.FAINT);
			return;
		}
		y = lines(graphics, chosen.title(), side, y, SIDE, Look.GOLD) + 4;
		for (int i = 0; i < chosen.needs().size(); i++) {
			String need = chosen.needs().get(i);
			int sx = side + i * SLOT;
			graphics.outline(sx, y, SLOT, SLOT, Look.FAINT);
			graphics.item(sample(need), sx + 1, y + 1);
			// Any of a kind will do.
			if (Recipe.isOpen(need)) text(graphics, "*", sx + 12, y + 1, Look.GOLD);
			if (hovered(graphics, sx, y, SLOT, SLOT)) graphics.setTooltipForNextFrame(Recipe.isOpen(need) ? Component.literal(Fare.valueOf(need).any()) : sample(need).getHoverName(), graphics.mouseX(), graphics.mouseY());
		}
		y += SLOT + 5;
		List<String> open = chosen.needs().stream().filter(Recipe::isOpen).distinct().map(n -> Fare.valueOf(n).any()).toList();
		if (!open.isEmpty()) y = lines(graphics, "* " + String.join(", ", open), side, y, SIDE, Look.FAINT) + 4;
		y = drawBoons(graphics, chosen.boons(), side, y);
		if (y < top + Look.HEIGHT - 70) lines(graphics, chosen.note(), side, y, SIDE, Look.FAINT);
		if (pot != null && pot.work() == 0) {
			button(graphics, "Fill the pot", side, top + Look.HEIGHT - 34, SIDE, () -> {
				send(pot.pos(), Deed.FILL, 0, chosen.key());
				page = Page.POT;
			});
		}
	}

	private static ItemStack sample(String need) {
		return Alchemy.stackOf(Recipe.isOpen(need) ? Ingredient.ALL.stream().filter(i -> i.fare().name().equals(need)).findFirst().orElseThrow().item() : need);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (page == Page.COOKBOOK) scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, known.size() - ROWS));
		return true;
	}
}
