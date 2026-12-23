package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Treatment;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.injury.Wounds;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/** The journal's page about the player's wounds. It is always up to date, because the game keeps the client informed. */
final class WoundsPage {
	private static final int FIGURE_SCALE = 5;
	private static final int BUTTON = 40;
	private static final int ROW = 40;

	private WoundsPage() {
	}

	static void draw(JournalScreen journal, GuiGraphicsExtractor graphics, int x, int y, int width) {
		Player player = Minecraft.getInstance().player;
		if (player == null) {
			return;
		}
		Wounds wounds = Injuries.of(player);
		journal.heading(graphics, "Your body", x, y + 1, width);
		WoundFigure.draw(graphics, wounds, x + (width - WoundFigure.WIDTH * FIGURE_SCALE) / 2, y + 19, FIGURE_SCALE);
		int ly = y + 19 + WoundFigure.HEIGHT * FIGURE_SCALE + 8;
		ly = journal.lines(graphics, "To treat a wound: 1 wool, 2 string or 2 paper. A broken bone also takes 2 sticks.", x, ly, width, Look.INK) + 3;
		journal.lines(graphics, "Beds and town healers help.", x, ly, width, Look.FAINT);

		x = x + Look.WIDTH - 24 - width;
		journal.heading(graphics, "Wounds", x, y + 1, width);
		y += 18;
		if (wounds.isEmpty()) {
			journal.lines(graphics, "You have none.", x, y, width, Look.FAINT);
			return;
		}
		for (Wound wound : wounds.list()) {
			String title = Character.toUpperCase(wound.title().charAt(0)) + wound.title().substring(1);
			journal.text(graphics, title, x, y, wound.treated() ? Look.GOLD : Look.BAD);
			journal.text(graphics, wound.effect(), x, y + 10, Look.INK);
			String when = wound.healsWhen();
			journal.text(graphics, Character.toUpperCase(when.charAt(0)) + when.substring(1), x, y + 20, Look.FAINT);
			if (!wound.treated() && Treatment.canTreat(player, wound)) {
				journal.button(graphics, "Treat", x + width - BUTTON, y + 18, BUTTON,
					() -> ClientPlayNetworking.send(new Treatment.Request(wound.part(), wound.kind())));
			}
			y += ROW;
		}
	}
}
