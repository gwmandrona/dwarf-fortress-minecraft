package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyPayloads;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyPayloads.Deed;
import io.github.gwmandrona.dfworlds.alchemy.Brew;
import io.github.gwmandrona.dfworlds.alchemy.Family;
import io.github.gwmandrona.dfworlds.alchemy.Fire;
import io.github.gwmandrona.dfworlds.alchemy.Form;
import io.github.gwmandrona.dfworlds.alchemy.Grade;
import io.github.gwmandrona.dfworlds.alchemy.Outcome;
import io.github.gwmandrona.dfworlds.alchemy.Rules;
import io.github.gwmandrona.dfworlds.alchemy.Substance;
import io.github.gwmandrona.dfworlds.alchemy.Temper;
import io.github.gwmandrona.dfworlds.alchemy.Trial;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** An alchemist's workplace and notes: the still, every substance, the eight essences, and what was brewed before. */
final class AlchemyScreen extends StoneScreen {
	private static final int SLOT = 18, ROW = 16, ROWS = 9;
	private static final int LIST_TOP = 28, LIST = 9 * SLOT, SIDE = Look.WIDTH - 2 * MARGIN - LIST - 12;
	private static final int GAUGE = 88;
	private static final int UNKNOWN = 0xff55555c;

	enum Page { STILL, SUBSTANCES, ESSENCES, TRIALS }

	private static AlchemyPayloads.Known known;

	/** Null if the player only reads their notes. */
	private AlchemyPayloads.Still still;
	private Page page;
	private Family family = Family.FLOWERS;
	private Substance chosen;
	private int essence;
	private int trial = -1;
	private int scroll;

	private AlchemyScreen(AlchemyPayloads.Still still) {
		super(Component.literal("Alchemy"));
		this.still = still;
		page = still == null ? Page.ESSENCES : Page.STILL;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(AlchemyPayloads.Known.TYPE, (sent, context) -> {
			known = sent;
			Minecraft client = context.client();
			if (sent.opens() && !(client.gui.screen() instanceof AlchemyScreen)) client.gui.setScreen(new AlchemyScreen(null));
		});
		ClientPlayNetworking.registerGlobalReceiver(AlchemyPayloads.Still.TYPE, (sent, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof AlchemyScreen open && open.still != null && open.still.pos().equals(sent.pos())) open.still = sent;
			else if (sent.opens() && client.gui.screen() == null && known != null) client.gui.setScreen(new AlchemyScreen(sent));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> known = null));
	}

	/** Asks for the notes, which open once they arrive. */
	static void openNotes() { send(BlockPos.ZERO, Deed.NOTES, 0, ""); }

	private static void send(BlockPos pos, Deed deed, int number, String item) {
		if (ClientPlayNetworking.canSend(AlchemyPayloads.Act.TYPE)) ClientPlayNetworking.send(new AlchemyPayloads.Act(pos, deed, number, item));
	}

	private void act(Deed deed, int number) { send(still == null ? BlockPos.ZERO : still.pos(), deed, number, ""); }

	@Override
	public void removed() {
		if (still != null) act(Deed.LEAVE, 0);
		super.removed();
	}

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive() || still != null && (!minecraft.player.position().closerThan(net.minecraft.world.phys.Vec3.atCenterOf(still.pos()), 8) || !minecraft.level.getBlockState(still.pos()).is(Alchemy.ALEMBIC))) onClose();
	}

	private void open(Page next) {
		page = next;
		scroll = 0;
	}

	/** For tests, which cannot click. */
	void openForTest(Page next, String item, int chosenEssence) {
		open(next);
		chosen = item.isEmpty() ? null : Substance.of(item);
		if (chosen != null) family = chosen.family();
		essence = chosenEssence;
		trial = known.trials().size() - 1;
	}

	AlchemyPayloads.Still stillForTest() { return still; }

	void actForTest(Deed deed, int number) { act(deed, number); }

	// --- Drawing ---------------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		List<Page> pages = new ArrayList<>(List.of(Page.values()));
		if (still == null) pages.remove(Page.STILL);
		for (int i = 0; i < pages.size(); i++) {
			Page each = pages.get(i);
			tab(graphics, i, pages.size(), titleOf(each), new ItemStack(switch (each) {
				case STILL -> Alchemy.ALEMBIC_ITEM;
				case SUBSTANCES -> Items.POPPY;
				case ESSENCES -> Items.BREWER_POTTERY_SHERD;
				case TRIALS -> Alchemy.PAGE;
			}), each == page, () -> open(each));
		}
		Look.panel(graphics, left, top, false);
		heading(graphics, titleOf(page), left + MARGIN, top + 12, Look.WIDTH - 2 * MARGIN);
		if (known == null) return;
		switch (page) {
			case STILL -> drawStill(graphics);
			case SUBSTANCES -> drawSubstances(graphics);
			case ESSENCES -> drawEssences(graphics);
			case TRIALS -> drawTrials(graphics);
		}
	}

	private static String titleOf(Page page) {
		return switch (page) {
			case STILL -> "Alembic";
			case SUBSTANCES -> "Substances";
			case ESSENCES -> "The eight essences";
			case TRIALS -> "What was brewed";
		};
	}

	private static AlchemyPayloads.Lore lore(int id) { return known.essences().get(id); }

	private static int color(int id) { return id < 0 ? UNKNOWN : 0xff000000 | lore(id).color(); }

	/** The essence that the player knows or suspects in it, or -1. */
	private static int heldBy(Substance substance) { return known.held().getOrDefault(substance.item(), known.guesses().getOrDefault(substance.item(), -1)); }

	private static boolean isSure(Substance substance) { return known.held().containsKey(substance.item()); }

	/** A full dot for what is known, and a ring for a guess. */
	private void dot(GuiGraphicsExtractor graphics, Substance substance, int x, int y) {
		int id = heldBy(substance);
		if (id < 0) return;
		graphics.fill(x, y, x + 6, y + 6, 0xff101014);
		graphics.fill(x + 1, y + 1, x + 5, y + 5, color(id));
		if (!isSure(substance)) graphics.fill(x + 2, y + 2, x + 4, y + 4, 0xff101014);
	}

	private String cut(String words, int width) { return font.width(words) <= width ? words : font.plainSubstrByWidth(words, width - 6) + "..."; }

	// --- The still -------------------------------------------------------------------------------------------------------

	private void drawStill(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP;
		drawPack(graphics, x, y);
		y += 4 * SLOT + 10;
		text(graphics, "In the still", x, y, Look.FAINT);
		y += 11;
		for (int i = 0; i < Rules.MOST; i++) {
			int at = i;
			ItemStack part = i < still.parts().size() ? still.parts().get(i) : ItemStack.EMPTY;
			// The first one counts for more, so it is marked.
			box(graphics, part, x + i * SLOT, y, i == 0 ? Look.GOLD : Look.FAINT, i == 0 ? "What goes in first counts a little more." : "Up to four different substances.", () -> act(Deed.TAKE_OUT, at));
		}
		text(graphics, "+", x + 4 * SLOT + 4, y + 5, Look.FAINT);
		box(graphics, still.base(), x + 4 * SLOT + 14, y, Look.FAINT, "What it is boiled with: a glass bottle for a draught, gunpowder for a flask, a slimeball for an oil, honeycomb for a salve.", () -> act(Deed.TAKE_OUT, Rules.MOST));
		Look.arrow(graphics, x + 5 * SLOT + 21, y + 5, 1, still.lit() ? Look.GOLD : Look.FAINT);
		box(graphics, still.made(), x + 6 * SLOT + 14, y, still.made().isEmpty() ? Look.FAINT : Look.GOOD, "What comes out.", () -> act(Deed.COLLECT, 0));
		y += SLOT + 5;
		String words = !still.hunch().isEmpty() ? still.hunch() : still.word();
		lines(graphics, still.lit() || still.word().isEmpty() ? words : still.word(), x, y, LIST, still.word().isEmpty() || still.lit() ? still.sure() ? Look.GOOD : Look.INK : Look.GOLD);
		drawFire(graphics, x + LIST + 12, top + LIST_TOP);
	}

	/** Everything the player carries. What an alchemist has no use for is dark. */
	private void drawPack(GuiGraphicsExtractor graphics, int x, int y) {
		Inventory things = minecraft.player.getInventory();
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			int row = slot < 9 ? 3 : slot / 9 - 1, sx = x + slot % 9 * SLOT, sy = y + row * SLOT + (row == 3 ? 4 : 0), number = slot;
			graphics.outline(sx, sy, SLOT, SLOT, Look.HIGHLIGHT);
			ItemStack stack = things.getItem(slot);
			if (stack.isEmpty()) continue;
			Substance substance = Alchemy.substanceOf(stack);
			graphics.item(stack, sx + 1, sy + 1);
			graphics.itemDecorations(font, stack, sx + 1, sy + 1);
			if (substance == null && Form.of(Alchemy.nameOf(stack)) == null) {
				graphics.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0xb0202024);
			} else {
				if (substance != null) dot(graphics, substance, sx + 1, sy + 1);
				clickable(sx, sy, SLOT, SLOT, () -> act(Deed.PUT, number), () -> {
					if (substance != null) act(Deed.TASTE, number);
				});
			}
			if (hovered(graphics, sx, sy, SLOT, SLOT)) tooltip(graphics, stack, substance);
		}
	}

	private void tooltip(GuiGraphicsExtractor graphics, ItemStack stack, Substance substance) {
		if (substance == null) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
			return;
		}
		List<Component> words = new ArrayList<>(List.of(stack.getHoverName(), Component.literal(holds(substance)).withColor(color(heldBy(substance)) & 0xffffff)));
		int nature = known.natures().get(substance.family().ordinal());
		if (nature >= 0) words.add(Component.literal("and a trace of " + lore(nature).name()).withColor(color(nature) & 0xffffff));
		if (substance.potent()) words.add(Component.literal("Potent").withColor(Look.GOLD & 0xffffff));
		if (page == Page.STILL && !isSure(substance)) words.add(Component.literal(known.tastes() > 0 ? "Right-click to taste it (" + known.tastes() + " left today)" : "You tasted enough for today").withColor(Look.FAINT & 0xffffff));
		graphics.setTooltipForNextFrame(font, words, Optional.empty(), graphics.mouseX(), graphics.mouseY());
	}

	private static String holds(Substance substance) {
		int id = heldBy(substance);
		return id < 0 ? "You do not know what it holds" : isSure(substance) ? "Holds " + lore(id).name() : "Perhaps " + lore(id).name();
	}

	private void box(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int edge, String hint, Runnable click) {
		graphics.fill(x, y, x + SLOT, y + SLOT, 0x60000000);
		graphics.outline(x, y, SLOT, SLOT, edge);
		if (!stack.isEmpty()) {
			graphics.item(stack, x + 1, y + 1);
			graphics.itemDecorations(font, stack, x + 1, y + 1);
			Substance substance = Alchemy.substanceOf(stack);
			if (substance != null) dot(graphics, substance, x + 1, y + 1);
			clickable(x, y, SLOT, SLOT, click);
		}
		if (!hovered(graphics, x, y, SLOT, SLOT)) return;
		if (stack.isEmpty()) graphics.setTooltipForNextFrame(font, font.split(Component.literal(hint), 180), graphics.mouseX(), graphics.mouseY());
		else tooltip(graphics, stack, Alchemy.substanceOf(stack));
	}

	/** A tube with the heat, and beside it what the player can do about it. */
	private void drawFire(GuiGraphicsExtractor graphics, int x, int y) {
		int foot = y + GAUGE;
		graphics.fill(x, y, x + 14, foot, 0xff101014);
		graphics.outline(x - 1, y - 1, 16, GAUGE + 2, Look.FAINT);
		if (still.right() >= 0) {
			int high = level(foot, still.right() + still.width()), low = level(foot, still.right() - still.width());
			graphics.fill(x, high, x + 14, low, 0x608fce6a);
			graphics.fill(x, high, x + 14, high + 1, Look.GOOD);
			graphics.fill(x, low - 1, x + 14, low, Look.GOOD);
		}
		int heat = level(foot, still.heat());
		graphics.fillGradient(x + 4, heat, x + 10, foot, still.look() == Fire.Look.SPITS ? 0xffffe07a : 0xffe8963c, 0xffb03020);
		// Where the fire pulls it to.
		int fire = level(foot, still.fire());
		if (still.lit()) {
			graphics.fill(x - 4, fire, x, fire + 1, Look.GOLD);
			graphics.fill(x + 14, fire, x + 18, fire + 1, Look.GOLD);
		}
		int side = x + 24, wide = SIDE - 24;
		text(graphics, "Heat " + Math.round(still.heat()), side, y, Look.INK);
		text(graphics, !still.lit() ? "No fire" : switch (still.look()) {
			case COLD -> "Too cold";
			case STILL -> "Quiet";
			case SIMMERS -> "Simmers well";
			case SPITS -> "It spits!";
		}, side, y + 11, !still.lit() ? Look.FAINT : still.look() == Fire.Look.SPITS ? Look.BAD : still.look() == Fire.Look.SIMMERS ? Look.GOOD : Look.GOLD);
		if (still.lit()) {
			button(graphics, "Bellows", side, y + 26, wide, () -> act(Deed.BELLOWS, 0));
			button(graphics, "Damper", side, y + 45, wide, () -> act(Deed.DAMPER, 0));
			text(graphics, "or scroll", side, y + 65, Look.FAINT);
		} else {
			button(graphics, "Light it", side, y + 26, wide, () -> act(Deed.LIGHT, 0));
		}
		y = foot + 8;
		text(graphics, "Done", x, y, Look.FAINT);
		graphics.fill(x + 28, y + 2, x + SIDE, y + 7, Look.BAR_BACK);
		graphics.fill(x + 28, y + 2, x + 28 + Math.round((SIDE - 28) * still.work()), y + 7, Look.GOLD);
		y += 14;
		if (still.first() >= 0) {
			y = lines(graphics, "The smoke smells of " + lore(still.first()).name() + (still.second() < 0 ? "." : ", and of " + lore(still.second()).name() + "."), x, y, SIDE, color(still.first()));
			if (still.right() < 0) lines(graphics, "Find the heat at which it simmers.", x, y + 3, SIDE, Look.FAINT);
		} else {
			lines(graphics, still.lit() ? "No smoke rises yet." : "Keep the heat where it simmers. Too hot, and it blows up.", x, y, SIDE, Look.FAINT);
		}
	}

	private static int level(int foot, double heat) { return foot - (int) Math.round(Math.clamp(heat, 0, Fire.HOTTEST) * GAUGE / Fire.HOTTEST); }

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (page == Page.STILL && still.lit()) act(scrollY > 0 ? Deed.BELLOWS : Deed.DAMPER, 0);
		if (page == Page.TRIALS) scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, known.trials().size() - ROWS));
		return true;
	}

	// --- Substances ------------------------------------------------------------------------------------------------------

	private void drawSubstances(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP;
		for (Family each : Family.values()) {
			int sx = x + each.ordinal() * (SLOT + 2);
			if (each == family) graphics.fill(sx, y, sx + SLOT, y + SLOT, Look.HIGHLIGHT);
			graphics.outline(sx, y, SLOT, SLOT, each == family ? Look.GOLD : Look.HIGHLIGHT);
			graphics.item(Alchemy.stackOf(each.sign()), sx + 1, y + 1);
			clickable(sx, y, SLOT, SLOT, () -> {
				family = each;
				chosen = null;
			});
			if (hovered(graphics, sx, y, SLOT, SLOT)) graphics.setTooltipForNextFrame(Component.literal(each.title()), graphics.mouseX(), graphics.mouseY());
		}
		y += SLOT + 6;
		text(graphics, family.title(), x, y, Look.GOLD);
		int nature = known.natures().get(family.ordinal());
		y = lines(graphics, nature < 0 ? "All of a kind share a trace of one essence. You do not know which." : "All of them hold a trace of " + lore(nature).name() + ".", x, y + 11, LIST, nature < 0 ? Look.FAINT : color(nature)) + 4;
		List<Substance> all = Substance.ALL.stream().filter(s -> s.family() == family).toList();
		for (int i = 0; i < all.size(); i++) {
			Substance each = all.get(i);
			int sx = x + i % 8 * (SLOT + 2), sy = y + i / 8 * (SLOT + 2);
			graphics.outline(sx, sy, SLOT, SLOT, each == chosen ? Look.GOLD : each.potent() ? 0xff8a6f35 : Look.HIGHLIGHT);
			ItemStack stack = Alchemy.stackOf(each.item());
			graphics.item(stack, sx + 1, sy + 1);
			dot(graphics, each, sx + 1, sy + 1);
			clickable(sx, sy, SLOT, SLOT, () -> chosen = each);
			if (hovered(graphics, sx, sy, SLOT, SLOT)) tooltip(graphics, stack, each);
		}
		lines(graphics, "A full dot is certain, a ring is your guess. Potent things have a gold edge and weigh more.", x, top + Look.HEIGHT - 40, LIST, Look.FAINT);
		drawChosen(graphics, x + LIST + 12, top + LIST_TOP);
	}

	private void drawChosen(GuiGraphicsExtractor graphics, int x, int y) {
		if (chosen == null) {
			lines(graphics, "Pick something to see what you know of it.", x, y, SIDE, Look.FAINT);
			return;
		}
		y = lines(graphics, Alchemy.stackOf(chosen.item()).getHoverName().getString(), x, y, SIDE, Look.INK) + 3;
		y = lines(graphics, holds(chosen) + ".", x, y, SIDE, heldBy(chosen) < 0 ? Look.FAINT : color(heldBy(chosen))) + 3;
		if (isSure(chosen)) {
			if (chosen.potent()) lines(graphics, "It is potent and counts for more.", x, y, SIDE, Look.GOLD);
			return;
		}
		y = lines(graphics, "Pencil in what you think:", x, y + 4, SIDE, Look.FAINT) + 3;
		int guess = known.guesses().getOrDefault(chosen.item(), -1);
		for (int i = 0; i < Rules.ESSENCES; i++) {
			int id = i, row = y + i * 13;
			if (i == guess || hovered(graphics, x, row, SIDE, 12)) graphics.fill(x, row, x + SIDE, row + 12, Look.HIGHLIGHT);
			Look.diamond(graphics, x + 5, row + 5, color(i));
			text(graphics, lore(i).name(), x + 13, row + 2, i == guess ? Look.GOLD : Look.INK);
			clickable(x, row, SIDE, 12, () -> send(BlockPos.ZERO, Deed.GUESS, id == guess ? -1 : id, chosen.item()));
		}
	}

	// --- Essences --------------------------------------------------------------------------------------------------------

	private void drawEssences(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + LIST_TOP, list = 92;
		for (int i = 0; i < Rules.ESSENCES; i++) {
			int id = i, row = y + i * ROW;
			if (i == essence || hovered(graphics, x, row, list, ROW)) graphics.fill(x, row, x + list, row + ROW, Look.HIGHLIGHT);
			if (i == essence) graphics.fill(x, row, x + 1, row + ROW, Look.GOLD);
			Look.diamond(graphics, x + 8, row + 7, color(i));
			text(graphics, lore(i).name(), x + 18, row + 4, Look.INK);
			clickable(x, row, list, ROW, () -> essence = id);
		}
		long facts = known.held().size();
		lines(graphics, "You know " + facts + " of " + Substance.ALL.size() + " substances.", x, y + 8 * ROW + 6, list, Look.FAINT);
		int side = x + list + 12, wide = Look.WIDTH - 2 * MARGIN - list - 12;
		AlchemyPayloads.Lore lore = lore(essence);
		text(graphics, lore.name(), side, y, color(essence));
		y += 13;
		Virtue virtue = lore.virtue() < 0 ? null : Virtue.values()[lore.virtue()];
		y = part(graphics, "When it is strongest", virtue == null ? null : virtue.name(true) + ": " + virtue.effect(true), side, y, wide);
		if (virtue != null) y = lines(graphics, virtue.name(false) + ": " + virtue.effect(false), side, y - 3, wide, Look.BAD) + 3;
		Temper temper = lore.temper() < 0 ? null : Temper.values()[lore.temper()];
		y = part(graphics, "When it is second", temper == null ? null : temper.title() + ": " + (temper.effect(true).equals(temper.effect(false)) ? temper.effect(true) : temper.effect(true) + " Flasks and oils: " + temper.effect(false)), side, y, wide);
		y = part(graphics, "Destroys, and is destroyed by", lore.opposite() < 0 ? null : lore(lore.opposite()).name(), side, y, wide);
		part(graphics, "Boils best at", lore.heat() < 0 ? null : "a heat of " + lore.heat(), side, y, wide);
	}

	private int part(GuiGraphicsExtractor graphics, String title, String words, int x, int y, int width) {
		text(graphics, title, x, y, Look.GOLD);
		return lines(graphics, words == null ? "You do not know yet." : words, x, y + 10, width, words == null ? Look.FAINT : Look.INK) + 3;
	}

	// --- Past brews ------------------------------------------------------------------------------------------------------

	private void drawTrials(GuiGraphicsExtractor graphics) {
		List<Trial> trials = known.trials();
		int x = left + MARGIN, y = top + LIST_TOP;
		if (trials.isEmpty()) {
			lines(graphics, "Nothing yet. Every mixture that you boil is written down here, and so is every old recipe that you read.", x, y, LIST, Look.FAINT);
			return;
		}
		for (int i = 0; i < ROWS && scroll + i < trials.size(); i++) {
			// The newest first.
			int at = trials.size() - 1 - scroll - i, row = y + i * ROW;
			Trial each = trials.get(at);
			if (at == trial || hovered(graphics, x, row, LIST, ROW)) graphics.fill(x, row, x + LIST, row + ROW, Look.HIGHLIGHT);
			if (at == trial) graphics.fill(x, row, x + 1, row + ROW, Look.GOLD);
			Look.diamond(graphics, x + 7, row + 7, each.outcome().first() < 0 ? UNKNOWN : color(each.outcome().first()));
			text(graphics, cut(titleOf(each), LIST - 18), x + 16, row + 4, each.outcome().kind() == Outcome.Kind.BREW ? Look.INK : Look.FAINT);
			clickable(x, row, LIST, ROW, () -> trial = at);
		}
		if (trials.size() > ROWS) text(graphics, "Scroll for more", x, y + ROWS * ROW + 4, Look.FAINT);
		int side = x + LIST + 12;
		if (trial < 0 || trial >= trials.size()) {
			lines(graphics, "Pick one to see how it was made.", side, y, SIDE, Look.FAINT);
			return;
		}
		Trial open = trials.get(trial);
		y = lines(graphics, titleOf(open), side, y, SIDE, Look.GOLD) + 4;
		for (int i = 0; i < open.parts().size(); i++) {
			Substance part = Substance.of(open.parts().get(i));
			ItemStack stack = Alchemy.stackOf(open.parts().get(i));
			graphics.outline(side + i * 20, y, SLOT, SLOT, i == 0 ? Look.GOLD : Look.FAINT);
			graphics.item(stack, side + i * 20 + 1, y + 1);
			if (part != null) dot(graphics, part, side + i * 20 + 1, y + 1);
			if (part != null && hovered(graphics, side + i * 20, y, SLOT, SLOT)) tooltip(graphics, stack, part);
		}
		y += SLOT + 3;
		graphics.item(Alchemy.stackOf(open.form().bases().getFirst()), side + 1, y);
		text(graphics, "for " + (open.form() == Form.OIL ? "an oil" : "a " + open.form().title().toLowerCase(java.util.Locale.ROOT)), side + 21, y + 5, Look.FAINT);
		y += SLOT + 3;
		Outcome end = open.outcome();
		if (end.first() >= 0) y = lines(graphics, (end.kind() == Outcome.Kind.UNSETTLED ? "Equal: " : "Mostly ") + lore(end.first()).name() + (end.second() < 0 ? "" : (end.kind() == Outcome.Kind.UNSETTLED ? " and " : ", then ") + lore(end.second()).name()), side, y, SIDE, Look.INK);
		for (int gone : end.quenched()) y = lines(graphics, lore(gone).name() + " was destroyed.", side, y, SIDE, color(gone));
		if (open.taught()) lines(graphics, "You read this.", side, y, SIDE, Look.FAINT);
		if (still != null && !still.lit()) {
			button(graphics, "Put these in", side, top + Look.HEIGHT - 34, SIDE, () -> {
				act(Deed.REPEAT, trial);
				open(Page.STILL);
			});
		}
	}

	private static String titleOf(Trial trial) {
		Outcome outcome = trial.outcome();
		if (outcome.kind() == Outcome.Kind.INERT) return "Gray water";
		if (outcome.kind() == Outcome.Kind.UNSETTLED) return "It blew up";
		int virtue = lore(outcome.first()).virtue(), temper = outcome.second() < 0 ? -1 : lore(outcome.second()).temper();
		return virtue < 0 ? trial.form().title() : new Brew(trial.form(), Virtue.values()[virtue], temper < 0 ? Optional.empty() : Optional.of(Temper.values()[temper]), Optional.empty(), outcome.strength(), Grade.PLAIN, 0).title();
	}
}
