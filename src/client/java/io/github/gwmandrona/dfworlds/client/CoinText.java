package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.coin.Coins;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** An amount of money as small coins with numbers, for places too narrow for words. */
final class CoinText {
	private static final int COIN = 6, GAP = 5;

	private CoinText() {
	}

	private static List<Coins.Pile> piles(int copper) {
		List<Coins.Pile> piles = Coins.count(copper);
		return piles.isEmpty() ? List.of(new Coins.Pile(Coins.Coin.COPPER, 0)) : piles;
	}

	static int width(Font font, int copper) {
		return piles(copper).stream().mapToInt(p -> COIN + 1 + font.width(String.valueOf(p.count())) + GAP).sum() - GAP;
	}

	static void draw(GuiGraphicsExtractor graphics, Font font, int copper, int x, int y, int color) {
		for (Coins.Pile pile : piles(copper)) {
			int top = y + 1;
			graphics.fill(x + 1, top, x + COIN - 1, top + COIN, PurseChip.rim(pile.coin()));
			graphics.fill(x, top + 1, x + COIN, top + COIN - 1, PurseChip.rim(pile.coin()));
			graphics.fill(x + 1, top + 1, x + COIN - 1, top + COIN - 1, PurseChip.face(pile.coin()));
			String count = String.valueOf(pile.count());
			graphics.text(font, count, x + COIN + 1, y, color, true);
			x += COIN + 1 + font.width(count) + GAP;
		}
	}
}
