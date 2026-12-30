package io.github.gwmandrona.dfworlds.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** A screen on one slab of carved stone, with the parts that such screens share. */
abstract class StoneScreen extends Screen {
	static final int MARGIN = 12;
	/** The width of one half of the slab. */
	static final int PAGE = Look.WIDTH / 2 - MARGIN - 8;

	private record Hit(int x, int y, int width, int height, Runnable action, Runnable otherAction) {
		boolean contains(double px, double py) {
			return px >= x && px < x + width && py >= y && py < y + height;
		}
	}

	private final List<Hit> hits = new ArrayList<>();
	protected int left;
	protected int top;

	protected StoneScreen(Component title) {
		super(title);
	}

	@Override
	protected void init() {
		left = (width - Look.WIDTH) / 2;
		top = (height - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		hits.clear();
		draw(graphics);
	}

	/** Draws everything, and says again what can be clicked. */
	protected abstract void draw(GuiGraphicsExtractor graphics);

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// What was drawn last is on top.
		for (Hit hit : List.copyOf(hits).reversed()) {
			if (hit.contains(event.x(), event.y())) {
				(event.isRightMouse() ? hit.otherAction() : hit.action()).run();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** Makes a part of the screen clickable until it is drawn again. */
	protected void clickable(int x, int y, int width, int height, Runnable action) {
		clickable(x, y, width, height, action, action);
	}

	/** @param otherAction for the right mouse button */
	protected void clickable(int x, int y, int width, int height, Runnable action, Runnable otherAction) {
		hits.add(new Hit(x, y, width, height, action, otherAction));
	}

	/** The same for something that may reach out of the part of the screen where it can be seen. */
	protected void clickableWithin(int from, int to, int x, int y, int width, int height, Runnable action) {
		int upper = Math.max(from, y), lower = Math.min(to, y + height);
		if (lower > upper) {
			clickable(x, upper, width, lower - upper, action);
		}
	}

	protected static boolean hovered(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		return graphics.mouseX() >= x && graphics.mouseX() < x + width && graphics.mouseY() >= y && graphics.mouseY() < y + height;
	}

	/**
	 * @param index counted from the left
	 * @param count of all tabs. When there are too many to stand side by side, they overlap a little.
	 */
	protected void tab(GuiGraphicsExtractor graphics, int index, int count, String title, ItemStack icon, boolean selected, Runnable open) {
		int x = left + 10 + index * Math.min(Look.TAB + 2, (Look.WIDTH - 20 - Look.TAB) / Math.max(1, count - 1));
		int y = top - Look.TAB + (selected ? 6 : 4);
		Look.tab(graphics, x, y, selected);
		graphics.item(icon, x + 6, y + 6);
		clickable(x, y, Look.TAB, Look.TAB - 4, open);
		if (hovered(graphics, x, y, Look.TAB, Look.TAB - 4)) {
			graphics.setTooltipForNextFrame(Component.literal(title), graphics.mouseX(), graphics.mouseY());
		}
	}

	protected void button(GuiGraphicsExtractor graphics, String label, int x, int y, int width, Runnable action) {
		graphics.fill(x, y, x + width, y + 16, hovered(graphics, x, y, width, 16) ? Look.FAINT : Look.HIGHLIGHT);
		graphics.outline(x, y, width, 16, Look.FAINT);
		text(graphics, label, x + (width - font.width(label)) / 2, y + 4, Look.INK);
		clickable(x, y, width, 16, action);
	}

	protected void heading(GuiGraphicsExtractor graphics, String words, int x, int y, int width) {
		Component bold = Component.literal(words).withStyle(Style.EMPTY.withBold(true));
		graphics.text(font, font.split(bold, width).stream().findFirst().orElse(FormattedCharSequence.EMPTY), x, y, Look.INK, true);
		graphics.fill(x, y + 10, x + width, y + 11, Look.GOLD);
	}

	protected void text(GuiGraphicsExtractor graphics, String words, int x, int y, int color) {
		graphics.text(font, words, x, y, color, true);
	}

	/** Draws wrapped text and returns the y below it. */
	protected int lines(GuiGraphicsExtractor graphics, String words, int x, int y, int width, int color) {
		for (FormattedCharSequence line : font.split(Component.literal(words), width)) {
			graphics.text(font, line, x, y, color, true);
			y += 9;
		}
		return y;
	}
}
