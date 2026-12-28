package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/** The coins a player carries, in the lower right corner, and for a moment also what they just got or paid. */
final class PurseChip {
	private static final int HEIGHT = 13, MARGIN = 4, COIN = 5;
	/** How long a change stays, in ticks, and how long it fades. */
	private static final int SHOWN = 80, FADING = 20;

	private static int purse = -1;
	private static int change;
	private static int left;

	private PurseChip() {
	}

	static void clear() {
		purse = -1;
		left = 0;
	}

	static void tick(Player player) {
		if (player == null) {
			return;
		}
		int now = Money.of(player);
		if (purse >= 0 && now != purse) {
			// Several coins that are picked up one after the other are one gain.
			change = left > 0 && Integer.signum(change) == Integer.signum(now - purse) ? change + now - purse : now - purse;
			left = SHOWN;
		} else if (left > 0) {
			left--;
		}
		purse = now;
	}

	/** What it takes up of the corner, from the bottom. */
	static int room() {
		return !HudOptions.shows(HudOptions.Part.PURSE) || purse <= 0 && left == 0 ? 0 : MARGIN + HEIGHT + (left > 0 ? Glass.lineHeight() + 2 : 0);
	}

	static void draw(GuiGraphicsExtractor graphics) {
		if (purse <= 0 && left == 0) {
			return;
		}
		List<Coins.Pile> piles = Coins.count(Math.max(0, purse));
		int width = MARGIN - 1 + (piles.isEmpty() ? Glass.widthOf("0") + MARGIN : widthOf(piles));
		int x = graphics.guiWidth() - width - MARGIN, y = graphics.guiHeight() - HEIGHT - MARGIN;
		Glass.pane(graphics, x, y, width, HEIGHT);
		int text = y + (HEIGHT - Glass.lineHeight()) / 2 + 1;
		if (piles.isEmpty()) {
			Glass.small(graphics, "0", x + MARGIN, text, Look.FAINT);
		} else {
			draw(graphics, piles, x + MARGIN, text, 1);
		}
		if (left > 0) {
			List<Coins.Pile> moved = Coins.count(Math.abs(change));
			float alpha = Math.min(1, left / (float) FADING);
			int sign = Glass.widthOf("+") + 2, at = graphics.guiWidth() - MARGIN - widthOf(moved) - sign, above = y - Glass.lineHeight() - 2;
			Glass.small(graphics, change > 0 ? "+" : "-", at, above, Glass.faded(change > 0 ? Look.GOOD : Look.BAD, alpha));
			draw(graphics, moved, at + sign, above, alpha);
		}
	}

	private static int widthOf(List<Coins.Pile> piles) {
		return piles.stream().mapToInt(p -> COIN + 2 + Glass.widthOf(String.valueOf(p.count())) + MARGIN).sum();
	}

	private static void draw(GuiGraphicsExtractor graphics, List<Coins.Pile> piles, int x, int y, float alpha) {
		for (Coins.Pile pile : piles) {
			int dark = Glass.faded(rim(pile.coin()), alpha), light = Glass.faded(face(pile.coin()), alpha), top = y + (Glass.lineHeight() - 1 - COIN) / 2;
			graphics.fill(x + 1, top, x + COIN - 1, top + COIN, dark);
			graphics.fill(x, top + 1, x + COIN, top + COIN - 1, dark);
			graphics.fill(x + 1, top + 1, x + COIN - 1, top + COIN - 1, light);
			Glass.small(graphics, String.valueOf(pile.count()), x + COIN + 2, y, Glass.faded(Look.INK, alpha));
			x += COIN + 2 + Glass.widthOf(String.valueOf(pile.count())) + MARGIN;
		}
	}

	private static int face(Coins.Coin coin) {
		return switch (coin) {
			case COPPER -> 0xffe08a55;
			case SILVER -> 0xffe2e8ee;
			case GOLD -> 0xffffd75a;
		};
	}

	private static int rim(Coins.Coin coin) {
		return switch (coin) {
			case COPPER -> 0xff9a4f28;
			case SILVER -> 0xff8f9aa6;
			case GOLD -> 0xffc08a1e;
		};
	}
}
