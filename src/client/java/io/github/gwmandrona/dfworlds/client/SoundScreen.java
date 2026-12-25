package io.github.gwmandrona.dfworlds.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Where the player sets how loud the mod's own sounds are. */
final class SoundScreen extends StoneScreen {
	private static final int ROW = 17, STEP = 14, GAP = 3;
	private static final int BAR = SoundOptions.LOUDEST * (STEP + GAP);

	private String about = "Click a bar to set how loud something is. Click its name to turn it off or on. This counts for you alone, in all of your worlds.";

	SoundScreen() {
		super(Component.translatable("screen.dfworlds.sounds"));
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, false);
		int x = left + MARGIN, width = Look.WIDTH - 2 * MARGIN, y = top + MARGIN;
		heading(graphics, "Sounds", x, y, width);
		y += 17;
		for (SoundOptions.Group group : SoundOptions.Group.values()) {
			row(graphics, group, x, y, width);
			y += ROW;
		}
		y += 3;
		graphics.fill(x, y, x + width, y + 1, Look.GOLD);
		y = lines(graphics, about, x, y + 6, width, Look.INK) + 3;
		lines(graphics, "The sliders under Options, Music & Sounds count as well.", x, y, width, Look.FAINT);
		button(graphics, "Back", x, top + Look.HEIGHT - MARGIN - 16, 60, () -> minecraft.gui.setScreen(new HudScreen()));
	}

	private void row(GuiGraphicsExtractor graphics, SoundOptions.Group group, int x, int y, int width) {
		int step = SoundOptions.step(group);
		if (hovered(graphics, x - 2, y, width + 4, ROW)) {
			about = group.about;
			graphics.fill(x - 2, y, x + width + 2, y + ROW, Look.HIGHLIGHT);
		}
		text(graphics, group.title, x, y + 5, step > 0 ? Look.INK : Look.FAINT);
		int bar = x + width - BAR;
		clickable(x - 2, y, bar - x, ROW, () -> pick(group, step > 0 ? 0 : SoundOptions.LOUDEST));
		if (step == 0) {
			text(graphics, "Off", bar - GAP - 5 - font.width("Off"), y + 5, Look.FAINT);
		}
		for (int i = 1; i <= SoundOptions.LOUDEST; i++) {
			int at = bar + (i - 1) * (STEP + GAP), chosen = i, height = 3 + 2 * i;
			graphics.fill(at, y + ROW - 3 - height, at + STEP, y + ROW - 3, i <= step ? Look.GOLD : Look.BAR_BACK);
			clickable(at, y, STEP + GAP, ROW, () -> pick(group, chosen));
		}
	}

	/** Lets the player hear what they have picked. */
	private static void pick(SoundOptions.Group group, int step) {
		SoundOptions.set(group, step);
		Sounds.sample(group);
	}

	@Override
	public void removed() {
		super.removed();
		Sounds.endSample();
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
