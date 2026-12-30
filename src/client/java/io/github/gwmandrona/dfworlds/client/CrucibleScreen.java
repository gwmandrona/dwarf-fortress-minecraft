package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.smithing.Addition;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Deed;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.smithing.Trait;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** A crucible, and what the player knows about the soft metals of this world and what they become together. */
final class CrucibleScreen extends StoneScreen {
	private static final int SLOT = 18, ROW = 16, LINES = 10;
	private static final int LIST_TOP = 28, LIST = 9 * SLOT, SIDE = Look.WIDTH - 2 * MARGIN - LIST - 12;
	private static final int SIZE = Addition.values().length;
	/** From belonging together to driving each other out. */
	private static final int[] BONDS = {Look.FAINT, Look.GOLD, Look.GOOD, 0xffe8a03c, Look.BAD};
	private static final String[] BOND_WORDS = {"You do not know yet", "Belong together", "Get on well", "Do not like each other", "Drive each other out"};

	enum Page { POT, METALS, MADE }

	private static CruciblePayloads.Known known;

	/** Null if the player only reads their notes. */
	private CruciblePayloads.Pot pot;
	private Page page;
	private Addition chosen = Addition.COPPER;
	private int scroll;

	private CrucibleScreen(CruciblePayloads.Pot pot) {
		super(Component.literal("Crucible"));
		this.pot = pot;
		page = pot == null ? Page.METALS : Page.POT;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CruciblePayloads.Known.TYPE, (sent, context) -> {
			known = sent;
			Minecraft client = context.client();
			if (sent.opens() && !(client.gui.screen() instanceof CrucibleScreen)) {
				client.gui.setScreen(new CrucibleScreen(null));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(CruciblePayloads.Pot.TYPE, (sent, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof CrucibleScreen open && open.pot != null && open.pot.pos().equals(sent.pos())) {
				open.pot = sent;
			} else if (sent.opens() && client.gui.screen() == null && known != null) {
				client.gui.setScreen(new CrucibleScreen(sent));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> known = null));
	}

	private void act(Deed deed, int number) {
		if (ClientPlayNetworking.canSend(CruciblePayloads.Act.TYPE)) {
			ClientPlayNetworking.send(new CruciblePayloads.Act(pot == null ? BlockPos.ZERO : pot.pos(), deed, number));
		}
	}

	@Override
	public void removed() {
		if (pot != null) {
			act(Deed.LEAVE, 0);
		}
		super.removed();
	}

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive()
				|| pot != null && (!minecraft.player.position().closerThan(Vec3.atCenterOf(pot.pos()), 8) || !minecraft.level.getBlockState(pot.pos()).is(Metals.CRUCIBLE))) {
			onClose();
		}
	}

	private void open(Page next) {
		page = next;
		scroll = 0;
	}

	/** For tests, which cannot click. */
	void openForTest(Page next, Addition metal) {
		open(next);
		chosen = metal;
	}

	void actForTest(Deed deed, int number) {
		act(deed, number);
	}

	CruciblePayloads.Pot potForTest() {
		return pot;
	}

	// --- Drawing ---------------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		List<Page> pages = new ArrayList<>(List.of(Page.values()));
		if (pot == null) {
			pages.remove(Page.POT);
		}
		for (int i = 0; i < pages.size(); i++) {
			Page each = pages.get(i);
			ItemStack icon = switch (each) {
				case POT -> new ItemStack(Metals.CRUCIBLE);
				case METALS -> new ItemStack(Metals.item("bismuth_ingot"));
				case MADE -> new ItemStack(Items.WRITABLE_BOOK);
			};
			tab(graphics, i, pages.size(), titleOf(each), icon, each == page, () -> open(each));
		}
		Look.panel(graphics, left, top, false);
		heading(graphics, titleOf(page), left + MARGIN, top + 12, Look.WIDTH - 2 * MARGIN);
		if (known == null) {
			return;
		}
		switch (page) {
			case POT -> drawPot(graphics);
			case METALS -> drawMetals(graphics);
			case MADE -> drawMade(graphics);
		}
	}

	private static String titleOf(Page page) {
		return switch (page) {
			case POT -> "Crucible";
			case METALS -> "The eight soft metals";
			case MADE -> "Alloys you made";
		};
	}

	private static String capital(String word) {
		return word.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + word.substring(1);
	}

	private static ItemStack bar(Addition addition) {
		return new ItemStack(Cast.itemOf(addition.bar()));
	}

	private static Addition additionOf(ItemStack stack) {
		for (Addition addition : Addition.values()) {
			if (Cast.of(stack) == null && stack.is(Cast.itemOf(addition.bar()))) {
				return addition;
			}
		}
		return null;
	}

	// --- The pot ---------------------------------------------------------------------------------------------------------

	private void drawPot(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP;
		drawPack(graphics, x, y);
		y += 4 * SLOT + 10;
		text(graphics, "In the crucible", x, y, Look.FAINT);
		y += 11;
		box(graphics, 0, x, y, Look.GOLD, "The hard metal: up to 16 bars of bronze, silver, iron, steel or platinum.");
		text(graphics, "+", x + SLOT + 4, y + 5, Look.FAINT);
		box(graphics, 1, x + SLOT + 14, y, Look.FAINT, "A soft metal. One bar is enough for four of the hard one.");
		box(graphics, 2, x + 2 * SLOT + 16, y, Look.FAINT, "A second soft metal, or more of the first.");
		Look.arrow(graphics, x + 3 * SLOT + 24, y + 5, 1, pot.melts() ? Look.GOLD : Look.FAINT);
		box(graphics, 3, x + 4 * SLOT + 18, y, pot.things().get(3).isEmpty() ? Look.FAINT : Look.GOOD, "What comes out.");
		y += SLOT + 6;
		boolean hasWord = !pot.word().isEmpty();
		lines(graphics, hasWord ? pot.word() : pot.hunch(), x, y, LIST, hasWord ? Look.GOLD : pot.warns() ? Look.BAD : Look.INK);

		int side = x + LIST + 12, row = top + LIST_TOP;
		text(graphics, pot.hot() ? "It is hot" : "It is cold", side, row, pot.hot() ? 0xffe8963c : Look.FAINT);
		row += 12;
		if (!pot.hot()) {
			row = lines(graphics, "Set it on lava, magma, a fire or a burning furnace.", side, row, SIDE, Look.FAINT) + 4;
		}
		if (pot.melts()) {
			text(graphics, "Melting", side, row, Look.INK);
			graphics.fill(side, row + 11, side + SIDE, row + 17, Look.BAR_BACK);
			graphics.fill(side, row + 11, side + Math.round(SIDE * pot.progress()), row + 17, 0xffe8963c);
			row += 24;
		} else {
			button(graphics, "Melt it", side, row, SIDE, () -> act(Deed.MELT, 0));
			row += 24;
		}
		for (int place = 1; place <= 2; place++) {
			Addition addition = additionOf(pot.things().get(place));
			if (addition != null) {
				Trait trait = known.trait(addition);
				row = lines(graphics, capital(addition.title()) + ": " + (trait == null ? "unknown" : trait.title()), side, row, SIDE, trait == null ? Look.FAINT : Look.INK) + 2;
			}
		}
		Addition first = additionOf(pot.things().get(1)), second = additionOf(pot.things().get(2));
		if (first != null && second != null && first != second) {
			int bond = known.distance(first, second);
			lines(graphics, BOND_WORDS[bond] + ".", side, row + 2, SIDE, BONDS[bond]);
		}
	}

	/** Everything the player carries. What does not belong in a crucible is dark. */
	private void drawPack(GuiGraphicsExtractor graphics, int x, int y) {
		Inventory things = minecraft.player.getInventory();
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			int row = slot < 9 ? 3 : slot / 9 - 1, sx = x + slot % 9 * SLOT, sy = y + row * SLOT + (row == 3 ? 4 : 0), number = slot;
			graphics.outline(sx, sy, SLOT, SLOT, Look.HIGHLIGHT);
			ItemStack stack = things.getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}
			graphics.item(stack, sx + 1, sy + 1);
			graphics.itemDecorations(font, stack, sx + 1, sy + 1);
			Metal metal = Cast.of(stack) != null ? null : Cast.metalOf(stack);
			if (additionOf(stack) == null && (metal == null || !metal.takesAdditions())) {
				graphics.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xb0202024);
			} else {
				clickable(sx, sy, SLOT, SLOT, () -> act(Deed.PUT, number));
			}
			if (hovered(graphics, sx, sy, SLOT, SLOT)) {
				graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
			}
		}
	}

	private void box(GuiGraphicsExtractor graphics, int place, int x, int y, int edge, String hint) {
		ItemStack stack = pot.things().get(place);
		graphics.fill(x, y, x + SLOT, y + SLOT, 0x60000000);
		graphics.outline(x, y, SLOT, SLOT, edge);
		if (!stack.isEmpty()) {
			graphics.item(stack, x + 1, y + 1);
			graphics.itemDecorations(font, stack, x + 1, y + 1);
			clickable(x, y, SLOT, SLOT, () -> act(Deed.TAKE_OUT, place));
		}
		if (hovered(graphics, x, y, SLOT, SLOT)) {
			if (stack.isEmpty()) {
				graphics.setTooltipForNextFrame(font, font.split(Component.literal(hint), 180), graphics.mouseX(), graphics.mouseY());
			} else {
				graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
			}
		}
	}

	// --- What is known ---------------------------------------------------------------------------------------------------

	private void drawMetals(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP, list = 118;
		for (Addition each : Addition.values()) {
			int row = y + each.ordinal() * (ROW + 2);
			if (each == chosen || hovered(graphics, x, row, list, ROW + 1)) {
				graphics.fill(x, row, x + list, row + ROW + 1, Look.HIGHLIGHT);
			}
			if (each == chosen) {
				graphics.fill(x, row, x + 1, row + ROW + 1, Look.GOLD);
			}
			Trait trait = known.trait(each);
			graphics.item(bar(each), x + 3, row);
			text(graphics, capital(each.title()), x + 22, row + 4, Look.INK);
			text(graphics, trait == null ? "?" : trait.title(), x + 66, row + 4, trait == null ? Look.FAINT : Look.GOLD);
			clickable(x, row, list, ROW + 1, () -> chosen = each);
		}
		int side = x + list + 10, wide = Look.WIDTH - 2 * MARGIN - list - 10;
		Trait trait = known.trait(chosen);
		if (trait == null) {
			y = lines(graphics, "You do not know what " + chosen.title() + " does. Melt a little of it into a hard metal, or ask a smith.", side, y, wide, Look.FAINT) + 5;
		} else {
			y = lines(graphics, "On a weapon: " + trait.words(false, 1).toLowerCase(java.util.Locale.ROOT) + ".", side, y, wide, Look.INK) + 2;
			y = lines(graphics, "On armor: " + trait.words(true, 1).toLowerCase(java.util.Locale.ROOT) + ".", side, y, wide, Look.INK) + 5;
		}
		drawRing(graphics, side, y, wide);
	}

	/** All eight in a circle once their order is known, and in a row of pairs until then. */
	private void drawRing(GuiGraphicsExtractor graphics, int x, int y, int width) {
		List<Addition> order = order();
		int radius = 41, middleX = x + width / 2, middleY = Math.max(y + radius + 9, top + Look.HEIGHT - radius - 23);
		for (int i = 0; i < SIZE; i++) {
			// Those whose place is not known yet simply stand in the order of the list.
			Addition each = order == null ? Addition.values()[i] : order.get(i);
			double angle = 2 * Math.PI * i / SIZE - Math.PI / 2;
			int cx = middleX + (int) Math.round(Math.cos(angle) * radius), cy = middleY + (int) Math.round(Math.sin(angle) * radius);
			int bond = each == chosen ? -1 : known.distance(chosen, each);
			graphics.outline(cx - 10, cy - 10, 20, 20, bond < 0 ? Look.INK : BONDS[bond]);
			if (bond != 0) {
				graphics.fill(cx - 9, cy - 9, cx + 9, cy + 9, bond < 0 ? 0x50ffffff : BONDS[bond] & 0x40ffffff);
			}
			graphics.item(bar(each), cx - 8, cy - 8);
			clickable(cx - 10, cy - 10, 20, 20, () -> chosen = each);
			if (hovered(graphics, cx - 10, cy - 10, 20, 20)) {
				graphics.setTooltipForNextFrame(Component.literal(bond < 0 ? capital(each.title()) : capital(chosen.title()) + " and " + each.title() + ": " + BOND_WORDS[bond].toLowerCase(java.util.Locale.ROOT)),
					graphics.mouseX(), graphics.mouseY());
			}
		}
		text(graphics, order == null ? "Order" : "The ring", middleX - font.width(order == null ? "Order" : "The ring") / 2, middleY - 8, order == null ? Look.FAINT : Look.GOLD);
		if (order == null) {
			text(graphics, "unknown", middleX - font.width("unknown") / 2, middleY + 2, Look.FAINT);
		}
	}

	/** The way they stand around the ring, or null as long as the player cannot know. */
	private static List<Addition> order() {
		List<Addition> order = new ArrayList<>(List.of(Addition.COPPER));
		while (order.size() < SIZE) {
			Addition last = order.getLast(), next = null;
			for (Addition each : Addition.values()) {
				if (known.distance(last, each) == 1 && !order.contains(each)) {
					next = each;
					break;
				}
			}
			if (next == null) {
				return null;
			}
			order.add(next);
		}
		return order;
	}

	private void drawMade(GuiGraphicsExtractor graphics) {
		List<String> made = known.made();
		int x = left + MARGIN, y = top + LIST_TOP, wide = Look.WIDTH - 2 * MARGIN;
		if (made.isEmpty()) {
			lines(graphics, "Nothing yet. Every alloy that you melt is written down here.", x, y, wide, Look.FAINT);
			return;
		}
		for (int i = 0; i < 2 * LINES && scroll * 2 + i < made.size(); i++) {
			// The newest first.
			String name = made.get(made.size() - 1 - scroll * 2 - i);
			boolean isTrue = name.contains("wrought ");
			int cx = x + i % 2 * (wide / 2), cy = y + i / 2 * 15;
			Look.diamond(graphics, cx + 5, cy + 4, isTrue ? Look.GOLD : Look.FAINT);
			text(graphics, name, cx + 14, cy + 1, isTrue ? Look.GOLD : Look.INK);
		}
		if (made.size() > 2 * LINES) {
			text(graphics, "Scroll for more", x, y + LINES * 15 + 2, Look.FAINT);
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (page == Page.MADE) {
			scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, (known.made().size() + 1) / 2 - LINES));
		}
		return true;
	}
}
