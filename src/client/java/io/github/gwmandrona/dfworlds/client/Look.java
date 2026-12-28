package io.github.gwmandrona.dfworlds.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Carved stone with a gold border. The sheet comes from tools/make_ui_textures.py. */
final class Look {
	static final int INK = 0xffe8e4d8;
	static final int FAINT = 0xff9c9ca6;
	static final int BAD = 0xffe06a4a;
	static final int GOOD = 0xff8fce6a;
	static final int HIGHLIGHT = 0x30ffffff;
	static final int GOLD = 0xffd8ac44;
	static final int BAR_BACK = 0xff18181c;

	static final int WIDTH = 316;
	static final int HEIGHT = 204;
	static final int TALK_HEIGHT = 122;
	static final int TAB = 28;
	private static final int SHEET = 512;
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("dfworlds", "textures/gui/slab.png");

	private Look() {
	}

	static void panel(GuiGraphicsExtractor graphics, int x, int y, boolean spine) {
		blit(graphics, x, y, 0, 0, WIDTH, HEIGHT);
		if (spine) {
			blit(graphics, x + WIDTH / 2 - 6, y + 6, 320, 64, 12, HEIGHT - 12);
		}
	}

	/** @param height at least {@link #TALK_HEIGHT}. The middle of the stone is drawn again and again to fill it. */
	static void talk(GuiGraphicsExtractor graphics, int x, int y, int height) {
		int upper = TALK_HEIGHT - 20;
		blit(graphics, x, y, 0, 208, WIDTH, upper);
		int middle = TALK_HEIGHT - 42;
		while (height > 2 * TALK_HEIGHT - 40) {
			blit(graphics, x, y + upper, 0, 208 + 20, WIDTH, middle);
			y += middle;
			height -= middle;
		}
		int lower = height - upper;
		blit(graphics, x, y + upper, 0, 208 + TALK_HEIGHT - lower, WIDTH, lower);
	}

	static void tab(GuiGraphicsExtractor graphics, int x, int y, boolean selected) {
		blit(graphics, x, y, selected ? 352 : 320, 0, TAB, TAB);
	}

	/** A smaller slab, made of the corners of the large one. Both sides should be 4 more than a multiple of 8. */
	static void frame(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		int w = width / 2, h = height / 2;
		blit(graphics, x, y, 0, 0, w, h);
		blit(graphics, x + w, y, WIDTH - w, 0, w, h);
		blit(graphics, x, y + h, 0, HEIGHT - h, w, h);
		blit(graphics, x + w, y + h, WIDTH - w, HEIGHT - h, w, h);
	}

	static void diamond(GuiGraphicsExtractor graphics, int x, int y, int color) {
		for (int row = -4; row <= 4; row++) {
			int half = 4 - Math.abs(row);
			graphics.fill(x - half, y + row, x + half + 1, y + row + 1, BAR_BACK);
		}
		for (int row = -3; row <= 3; row++) {
			int half = 3 - Math.abs(row);
			graphics.fill(x - half, y + row, x + half + 1, y + row + 1, color);
		}
	}

	/** A triangle that points down. */
	static void spike(GuiGraphicsExtractor graphics, int x, int y, int color) {
		for (int grown = 1; grown >= 0; grown--) {
			for (int row = -grown; row < 4 + grown; row++) {
				int half = Math.min(3, 3 - row) + grown;
				graphics.fill(x - half, y - 2 + row, x + half + 1, y - 1 + row, grown == 1 ? BAR_BACK : color);
			}
		}
	}

	/** A small triangle that points up, 5 pixels wide. */
	static void rise(GuiGraphicsExtractor graphics, int x, int y, int color) {
		for (int row = 0; row < 3; row++) {
			graphics.fill(x + 2 - row, y + row, x + 3 + row, y + row + 1, color);
		}
	}

	/** @param way 1 points to the right and -1 to the left */
	static void arrow(GuiGraphicsExtractor graphics, int x, int y, int way, int color) {
		for (int column = 0; column < 3; column++) {
			int cx = x + way * (column - 1);
			graphics.fill(cx, y - 2 + column, cx + 1, y + 3 - column, color);
		}
	}

	private static void blit(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height) {
		graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x, y, u, v, width, height, SHEET, SHEET);
	}
}
