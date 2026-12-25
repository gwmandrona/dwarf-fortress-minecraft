package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.CompassStrip;
import io.github.gwmandrona.dfworlds.ui.HudText;
import io.github.gwmandrona.dfworlds.ui.HudView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/** Down the right side of the screen, below the mini-map: where the player is, and where their promises lead. */
final class PlacePanel {
	private static final int GAP = 2, PAD = 5;
	private static final int MOST_GOALS = 3;
	/** The hotbar, and the skills above the corner, need this much of the lower end. */
	private static final int BELOW = 52;

	/** The length of a pointer, and how many of its rows fit in a pixel. */
	private static final int POINTER = 7, FINE = 4;

	private PlacePanel() {
	}

	static void draw(GuiGraphicsExtractor graphics, HudView view, int y) {
		int width = Glass.panelWidth(graphics, MiniMap.FRAME), x = graphics.guiWidth() - MiniMap.GAP - width;
		if (HudOptions.shows(HudOptions.Part.PLACE) && !view.place().name().isEmpty()) {
			y = place(graphics, view.place(), x, y, width);
		}
		if (HudOptions.shows(HudOptions.Part.PROMISES)) {
			goals(graphics, view, x, y, width);
		}
	}

	private static int place(GuiGraphicsExtractor graphics, HudView.Place place, int x, int y, int width) {
		int room = width - 2 * PAD;
		String when = (place.season().isEmpty() ? "" : place.season() + ", ") + HudText.timeOfDay(Minecraft.getInstance().level.getDefaultClockTime()).toLowerCase(java.util.Locale.ROOT);
		int lines = Glass.countLines(place.name(), room, 2) + Glass.countLines(place.about(), room, 2) + Glass.countLines(place.standing(), room, 2) + 1;
		int height = lines * Glass.lineHeight() + 5;
		Glass.pane(graphics, x, y, width, height);
		int at = Glass.small(graphics, place.name(), x + PAD, y + 3, room, 2, Look.GOLD);
		at = Glass.small(graphics, place.about(), x + PAD, at, room, 2, Look.INK);
		at = Glass.small(graphics, place.standing(), x + PAD, at, room, 2, Glass.colorOf(place.mood()));
		Glass.small(graphics, when, x + PAD, at, room, 1, Look.FAINT);
		return y + height + GAP;
	}

	private static void goals(GuiGraphicsExtractor graphics, HudView view, int x, int y, int width) {
		int room = width - 2 * PAD;
		LocalPlayer player = Minecraft.getInstance().player;
		Vec3 here = player.getPosition(graphics.partialTicks());
		List<HudView.Goal> goals = view.goalsFrom(here.x, here.z);
		int shown = 0;
		for (HudView.Goal goal : goals) {
			int height = (Glass.countLines(goal.title(), room, 2) + 1) * Glass.lineHeight() + 5;
			if (shown == MOST_GOALS || y + height > graphics.guiHeight() - BELOW) {
				break;
			}
			Glass.row(graphics, x, y, width, height, goal.done() ? Look.GOOD : Look.GOLD);
			int at = Glass.small(graphics, goal.title(), x + PAD + 1, y + 3, room, 2, Look.INK);
			String way = "";
			if (goal.known()) {
				double dx = goal.x() + 0.5 - here.x, dz = goal.z() + 0.5 - here.z;
				way = HudText.distance(Math.hypot(dx, dz));
				pointer(graphics, x + width - PAD - 3, at + Glass.lineHeight() / 2 - 1, CompassStrip.turn(player.getViewYRot(graphics.partialTicks()), dx, dz));
			}
			String words = goal.done() ? way.isEmpty() ? "Go and tell them" : "Return, " + way : way.isEmpty() ? "Nobody knows where" : way;
			Glass.small(graphics, words, x + PAD + 1, at, goal.done() ? Look.GOOD : Look.FAINT);
			y += height + GAP;
			shown++;
		}
		if (shown > 0 && shown < goals.size()) {
			Glass.small(graphics, "and " + (goals.size() - shown) + " more", x + PAD + 1, y + 1, Look.FAINT);
		}
	}

	/** Points up for what is straight ahead. */
	private static void pointer(GuiGraphicsExtractor graphics, int x, int y, double turn) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().rotate((float) Math.toRadians(turn));
		// Fine rows keep the edges straight at any angle.
		graphics.pose().scale(1F / FINE);
		for (int row = 0; row < POINTER * FINE; row++) {
			int half = row * 3 / 8;
			graphics.fill(-half, row - POINTER * FINE / 2, half + 1, row + 1 - POINTER * FINE / 2, Look.INK);
		}
		graphics.pose().popMatrix();
	}
}
