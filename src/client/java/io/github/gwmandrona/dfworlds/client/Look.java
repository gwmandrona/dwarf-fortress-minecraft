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

	/** @param height from {@link #TALK_HEIGHT} to almost twice that. The middle of the stone is drawn twice to fill it. */
	static void talk(GuiGraphicsExtractor graphics, int x, int y, int height) {
		int upper = TALK_HEIGHT - 20;
		blit(graphics, x, y, 0, 208, WIDTH, upper);
		int lower = height - upper;
		blit(graphics, x, y + upper, 0, 208 + TALK_HEIGHT - lower, WIDTH, lower);
	}

	static void tab(GuiGraphicsExtractor graphics, int x, int y, boolean selected) {
		blit(graphics, x, y, selected ? 352 : 320, 0, TAB, TAB);
	}

	private static void blit(GuiGraphicsExtractor graphics, int x, int y, int u, int v, int width, int height) {
		graphics.blit(GuiPipeline.TEXTURED, TEXTURE, x, y, u, v, width, height, SHEET, SHEET);
	}
}
