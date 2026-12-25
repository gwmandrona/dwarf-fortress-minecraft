package io.github.gwmandrona.dfworlds.client;

import com.google.common.collect.Ordering;
import io.github.gwmandrona.dfworlds.ui.HudText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.util.ARGB;
import net.minecraft.world.effect.MobEffectInstance;

/** Status effects with the time they have left: good ones in the upper row, bad ones below, as in Minecraft. */
final class EffectChips {
	private static final int SIZE = 20, GAP = 2, TOP = 3, ICON = 14;
	/** The ends of the compass are faint enough to be covered this far. */
	private static final int OVER = 14;
	/** Something about to end blinks. */
	private static final int ENDING = 200;

	private EffectChips() {
	}

	/** @param right where the row ends */
	static void draw(GuiGraphicsExtractor graphics, int right) {
		Minecraft client = Minecraft.getInstance();
		if (client.gui.screen() != null && client.gui.screen().showsActiveEffects()) {
			return;
		}
		int height = SIZE + Glass.lineHeight();
		// What does not fit beside the compass goes below.
		int columns = Math.max(2, (right - graphics.guiWidth() / 2 - CompassBar.HALF + OVER) / (SIZE + GAP));
		int good = (int) client.player.getActiveEffects().stream().filter(e -> e.showIcon() && e.getEffect().value().isBeneficial()).count();
		int[] used = {0, (good + columns - 1) / columns * columns};
		for (MobEffectInstance effect : Ordering.natural().reverse().sortedCopy(client.player.getActiveEffects())) {
			if (!effect.showIcon()) {
				continue;
			}
			boolean helps = effect.getEffect().value().isBeneficial();
			int place = used[helps ? 0 : 1]++;
			int x = right - (place % columns + 1) * (SIZE + GAP), y = TOP + place / columns * (height + GAP);
			Glass.pane(graphics, x, y, SIZE, height);
			graphics.fill(x, y + height - 1, x + SIZE, y + height, helps ? Look.GOOD : Look.BAD);
			boolean dim = !effect.isInfiniteDuration() && effect.endsWithin(ENDING) && effect.getDuration() / 6 % 2 == 0;
			graphics.blitSprite(GuiPipeline.TEXTURED, Hud.getMobEffectSprite(effect.getEffect()), x + (SIZE - ICON) / 2, y + 3, ICON, ICON, ARGB.white(dim ? 0.4F : 1));
			// What is given again and again, like a vampire's sight in the dark, has no time worth showing.
			String left = effect.isInfiniteDuration() || effect.isAmbient() ? "" : HudText.timeLeft(effect.getDuration());
			Glass.small(graphics, left, x + (SIZE - Glass.widthOf(left)) / 2 + 1, y + SIZE - 1, Look.INK);
			if (effect.getAmplifier() > 0) {
				String level = String.valueOf(effect.getAmplifier() + 1);
				Glass.small(graphics, level, x + SIZE - 1 - Glass.widthOf(level), y + 2, Look.GOLD);
			}
		}
	}
}
