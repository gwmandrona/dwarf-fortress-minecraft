package io.github.gwmandrona.dfworlds.client;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Where the player picks what they want to see during play. */
final class HudScreen extends StoneScreen {
	private static final int ROW = 13, VALUE = 60;

	private String about = "Pick what you want to see while you play. This counts for you alone, in all of your worlds.";

	HudScreen() {
		super(Component.translatable("key.dfworlds.hud"));
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, false);
		int x = left + MARGIN, width = Look.WIDTH - 2 * MARGIN, y = top + MARGIN;
		heading(graphics, "Your screen", x, y, width);
		y += 17;
		for (HudOptions.Part part : HudOptions.Part.values()) {
			boolean shown = HudOptions.shows(part);
			row(graphics, part.title, shown ? "Shown" : "Hidden", shown, part.about, x, y, width, () -> HudOptions.show(part, !shown));
			y += ROW;
		}
		AdventurerHud.Zoom zoom = HudOptions.zoom();
		row(graphics, "Mini-map", zoom == AdventurerHud.Zoom.OFF ? "Hidden" : JournalScreen.capital(zoom.name().toLowerCase(Locale.ROOT)),
			zoom != AdventurerHud.Zoom.OFF, "The land around you, and how much of it. " + AdventurerHud.mapKey().getTranslatedKeyMessage().getString() + " changes it during play.",
			x, y, width, HudOptions::nextZoom);
		y += ROW;
		row(graphics, "Sounds", "Choose", true, "How loud songs, towns, horns and music are, or whether you hear them at all.", x, y, width, () -> minecraft.gui.setScreen(new SoundScreen()));
		y += ROW + 3;
		graphics.fill(x, y, x + width, y + 1, Look.GOLD);
		lines(graphics, about, x, y + 6, width, Look.INK);
	}

	private void row(GuiGraphicsExtractor graphics, String title, String value, boolean shown, String words, int x, int y, int width, Runnable change) {
		if (hovered(graphics, x - 2, y, width + 4, ROW)) {
			about = words;
			graphics.fill(x - 2, y, x + width + 2, y + ROW, Look.HIGHLIGHT);
		}
		text(graphics, title, x, y + 3, shown ? Look.INK : Look.FAINT);
		int at = x + width - VALUE;
		text(graphics, value, at + (VALUE - font.width(value)) / 2, y + 3, shown ? Look.GOLD : Look.FAINT);
		clickable(x - 2, y, width + 4, ROW, change);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (AdventurerHud.hudKey().matches(event)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}
}
