package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.CompassStrip;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A strip along the top of the screen with the directions, the player's promises and pinned places, and the enemies they know of. */
final class CompassBar {
	private static final int HALF = 100;
	private static final int TOP = 3;
	private static final int HEIGHT = 15;
	/** How far down boss bars move to make room for the strip and the words below it. */
	static final int ROOM = 28;

	private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
	/** Something this close to the middle gets its name shown, in degrees. */
	private static final double FACING = 7;
	/** Leaves space at both ends for what is behind the player. */
	private static final int TRACK = HALF - 7;
	private static final int LONGEST_NAME = 150;
	/** Within this many blocks, being above or below matters more than the way there. */
	private static final double BENEATH = 24;
	private static final int FLOOR = 6;

	private CompassBar() {
	}

	/** Remembers what is closest to the middle while the marks are drawn. */
	private static final class Faced {
		private double turn = FACING;
		private String name = "";
		private int color;
	}

	static void draw(GuiGraphicsExtractor graphics, List<CompassMark> marks, List<Sighting> sightings) {
		Minecraft client = Minecraft.getInstance();
		Font font = client.font;
		int middle = graphics.guiWidth() / 2;
		Look.strip(graphics, middle - HALF, TOP, 2 * HALF, HEIGHT);
		double yaw = client.player.getViewYRot(graphics.partialTicks());
		for (int degrees = 0; degrees < 360; degrees += 15) {
			double turn = CompassStrip.wrap(degrees - yaw);
			if (CompassStrip.isBeside(turn)) {
				continue;
			}
			int x = middle + CompassStrip.offset(turn, TRACK);
			if (degrees % 45 == 0) {
				String name = NAMES[degrees / 45];
				graphics.text(font, name, x - font.width(name) / 2, TOP + 4, degrees % 90 == 0 ? Look.INK : Look.FAINT, true);
			} else {
				graphics.fill(x, TOP + 6, x + 1, TOP + 9, Look.FAINT);
			}
		}

		Vec3 here = client.player.getPosition(graphics.partialTicks());
		Faced faced = new Faced();
		for (CompassMark mark : marks) {
			mark(graphics, middle, yaw, new Vec3(mark.x() + 0.5, mark.y(), mark.z() + 0.5).subtract(here), mark.name(), 0xff000000 | mark.rgb(), false, faced);
		}
		// Farthest first, so whoever is nearest ends up on top.
		for (Sighting sighting : sightings.reversed()) {
			Entity entity = sighting.kind() == Sighting.Kind.ENEMY ? client.level.getEntity(sighting.entityId()) : null;
			if (entity != null) {
				mark(graphics, middle, yaw, entity.getPosition(graphics.partialTicks()).subtract(here), entity.getName().getString(), Look.BAD, true, faced);
			}
		}
		if (!faced.name.isEmpty()) {
			graphics.centeredText(font, faced.name, middle, TOP + HEIGHT + 2, faced.color);
		}
	}

	private static void mark(GuiGraphicsExtractor graphics, int middle, double yaw, Vec3 way, String name, int color, boolean enemy, Faced faced) {
		double turn = CompassStrip.turn(yaw, way.x, way.z);
		int y = TOP + HEIGHT / 2;
		if (CompassStrip.isBeside(turn)) {
			Look.arrow(graphics, middle + (turn > 0 ? HALF - 3 : 2 - HALF), y, turn > 0 ? 1 : -1, color);
			return;
		}
		int x = middle + CompassStrip.offset(turn, TRACK);
		if (enemy) {
			Look.spike(graphics, x, y, color);
		} else {
			Look.diamond(graphics, x, y, color);
		}
		if (Math.abs(turn) <= faced.turn) {
			faced.turn = Math.abs(turn);
			faced.color = color;
			faced.name = describe(name, way);
		}
	}

	private static String describe(String name, Vec3 way) {
		Font font = Minecraft.getInstance().font;
		String shown = font.width(name) <= LONGEST_NAME ? name : font.plainSubstrByWidth(name, LONGEST_NAME - 6) + "...";
		double distance = Math.hypot(way.x, way.z);
		String height = distance > BENEATH || Math.abs(way.y) < FLOOR ? "" : way.y > 0 ? ", above you" : ", below you";
		return shown + ", " + Math.round(distance) + (Math.round(distance) == 1 ? " block" : " blocks") + height;
	}
}
