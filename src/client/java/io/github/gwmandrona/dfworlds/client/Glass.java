package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.HudText;
import io.github.gwmandrona.dfworlds.ui.HudView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

/** The look of the screen during play: dark glass with thin lines in the colors of the stone screens. */
final class Glass {
	static final int PANE = 0xb40e0f14;
	/** The empty part of a bar. */
	static final int TROUGH = 0xc0050507;
	static final int EDGE = 0x38ffffff;

	private Glass() {
	}

	static void pane(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		// Missing corners make it look a little rounder.
		graphics.fill(x + 1, y, x + width - 1, y + 1, PANE);
		graphics.fill(x, y + 1, x + width, y + height - 1, PANE);
		graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, PANE);
	}

	/** A pane with a line of color down its left side. */
	static void row(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
		graphics.fill(x, y, x + width, y + height, PANE);
		graphics.fill(x, y, x + 2, y + height, color);
	}

	/** A bar with a lighter upper edge. */
	static void bar(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float share, int color) {
		graphics.fill(x, y, x + width, y + height, TROUGH);
		fillBar(graphics, x, y, width, height, share, color);
	}

	static void fillBar(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float share, int color) {
		// Whoever has a little left should see that.
		int filled = share <= 0 ? 0 : Math.max(1, Math.round(Math.min(1, share) * width));
		graphics.fillGradient(x, y, x + filled, y + height, color, ARGB.scaleRGB(color, 0.72F));
		if (height > 3) {
			graphics.fill(x, y, x + filled, y + 1, 0x40ffffff);
		}
	}

	/** A line that is brightest in the middle and gone at both ends. */
	static void fadingLine(GuiGraphicsExtractor graphics, int middle, int y, int half, int color) {
		for (int from = -half; from < half; from += 2) {
			graphics.fill(middle + from, y, middle + from + 2, y + 1, faded(color, 1 - Math.abs(from + 1) / (float) half));
		}
	}

	static int colorOf(HudView.Mood mood) {
		return switch (mood) {
			case GOOD -> Look.GOOD;
			case PLAIN -> Look.FAINT;
			case NOTABLE -> Look.GOLD;
			case BAD -> Look.BAD;
		};
	}

	static int faded(int color, float alpha) {
		return ARGB.color(Math.round(ARGB.alpha(color) * Math.clamp(alpha, 0, 1)), color);
	}

	// --- Small print -------------------------------------------------------------------------------------------------

	private static Font font() {
		return Minecraft.getInstance().font;
	}

	private static float scale() {
		return HudText.smallPrint(Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** The width of a panel at either side. Where small print is as large as any other, it needs more room, if the window has it. */
	static int panelWidth(GuiGraphicsExtractor graphics, int width) {
		int room = graphics.guiWidth() / 2 - CompassBar.HALF - 2 * MiniMap.GAP;
		return scale() < 1 ? width : Math.clamp(room, width, width * 4 / 3);
	}

	/** How wide the words are in small print. */
	static int widthOf(String words) {
		return (int) Math.ceil(font().width(words) * scale());
	}

	/** How far apart lines of small print are. */
	static int lineHeight() {
		return (int) Math.ceil(9 * scale()) + 1;
	}

	static void small(GuiGraphicsExtractor graphics, String words, int x, int y, int color) {
		small(graphics, Component.literal(words).getVisualOrderText(), x, y, color);
	}

	private static void small(GuiGraphicsExtractor graphics, FormattedCharSequence words, int x, int y, int color) {
		if (ARGB.alpha(color) < 8) {
			return;
		}
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale());
		graphics.text(font(), words, 0, 0, color, true);
		graphics.pose().popMatrix();
	}

	/** Small print in at most this many lines. Returns the y below it. */
	static int small(GuiGraphicsExtractor graphics, String words, int x, int y, int width, int most, int color) {
		for (FormattedCharSequence line : lines(words, width, most)) {
			small(graphics, line, x, y, color);
			y += lineHeight();
		}
		return y;
	}

	static int countLines(String words, int width, int most) {
		return lines(words, width, most).size();
	}

	private static List<FormattedCharSequence> lines(String words, int width, int most) {
		int room = (int) (width / scale());
		List<FormattedCharSequence> lines = words.isEmpty() ? List.of() : font().split(Component.literal(words), room);
		if (lines.size() <= most) {
			return lines;
		}
		// One line, or the first ones and as much of the rest as fits.
		String rest = words;
		List<FormattedCharSequence> kept = new java.util.ArrayList<>();
		for (int i = 1; i < most; i++) {
			String line = font().getSplitter().plainHeadByWidth(rest, room, net.minecraft.network.chat.Style.EMPTY);
			int space = line.lastIndexOf(' ');
			line = space > 0 ? line.substring(0, space) : line;
			kept.add(Component.literal(line).getVisualOrderText());
			rest = rest.substring(line.length()).stripLeading();
		}
		kept.add(Component.literal(clip(rest, room)).getVisualOrderText());
		return kept;
	}

	/** @param room in pixels of the full-sized font */
	static String clip(String words, int room) {
		return font().width(words) <= room ? words : font().plainSubstrByWidth(words, room - font().width("...")).stripTrailing() + "...";
	}
}
