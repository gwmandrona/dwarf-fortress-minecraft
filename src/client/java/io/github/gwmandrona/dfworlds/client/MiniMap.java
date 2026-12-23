package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.MapTile;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The explored land around the player, in the corner of the screen. North is up, as on the world map. */
final class MiniMap {
	/** The engraved border repeats every 8 pixels, and this size makes its halves meet. */
	private static final int FRAME = 92;
	private static final int BORDER = 7;
	private static final int INNER = FRAME - 2 * BORDER;
	private static final int GAP = 3;
	/** How much of the right side of the screen it takes. */
	static final int ROOM = FRAME + GAP;

	private static final int UNKNOWN = 0xff1c1c20;
	private static final int SHADE = 0x90101014;
	private static final int EDGE = 0xff18181c;
	/** Not white, which is the player. */
	private static final int PERSON = 0xff7cc4e8;
	private static final Identifier PLAYER = Identifier.withDefaultNamespace("textures/map/decorations/player.png");

	private MiniMap() {
	}

	static void draw(GuiGraphicsExtractor graphics, ExploredLand land, AdventurerHud.Zoom zoom, List<CompassMark> marks, List<Sighting> sightings) {
		Minecraft client = Minecraft.getInstance();
		LocalPlayer player = client.player;
		int left = graphics.guiWidth() - ROOM, top = GAP;
		Look.frame(graphics, left, top, FRAME, FRAME);
		int x0 = left + BORDER, y0 = top + BORDER;
		graphics.fill(x0, y0, x0 + INNER, y0 + INNER, UNKNOWN);
		graphics.enableScissor(x0, y0, x0 + INNER, y0 + INNER);

		Vec3 here = player.getPosition(graphics.partialTicks());
		float scale = 1F / zoom.blocksPerPixel;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x0 + INNER / 2F, y0 + INNER / 2F);
		int reach = INNER / 2 * zoom.blocksPerPixel;
		int west = MapTile.indexOf((int) Math.floor(here.x) - reach), east = MapTile.indexOf((int) Math.floor(here.x) + reach);
		int north = MapTile.indexOf((int) Math.floor(here.z) - reach), south = MapTile.indexOf((int) Math.floor(here.z) + reach);
		for (int tx = west; tx <= east; tx++) {
			for (int tz = north; tz <= south; tz++) {
				graphics.pose().pushMatrix();
				// Moving by parts of a block keeps the map from jerking along.
				graphics.pose().scale(scale);
				graphics.pose().translate((float) (tx * (double) MapTile.SIZE - here.x), (float) (tz * (double) MapTile.SIZE - here.z));
				graphics.blit(GuiPipeline.TEXTURED, land.texture(tx, tz), 0, 0, 0, 0, MapTile.SIZE, MapTile.SIZE, MapTile.SIZE, MapTile.SIZE);
				graphics.pose().popMatrix();
			}
		}
		if (land.isUnderground()) {
			graphics.fill(-INNER / 2, -INNER / 2, INNER / 2, INNER / 2, SHADE);
		}
		for (CompassMark mark : marks) {
			at(graphics, mark.x() + 0.5 - here.x, mark.z() + 0.5 - here.z, scale, () -> Look.diamond(graphics, 0, 0, 0xff000000 | mark.rgb()));
		}
		// Farthest first, so whoever is nearest ends up on top.
		for (Sighting sighting : sightings.reversed()) {
			Entity entity = client.level.getEntity(sighting.entityId());
			if (entity != null) {
				Vec3 there = entity.getPosition(graphics.partialTicks());
				at(graphics, there.x - here.x, there.z - here.z, scale, () -> dot(graphics, color(sighting.kind())));
			}
		}
		graphics.pose().pushMatrix();
		graphics.pose().rotate((float) Math.toRadians(player.getViewYRot(graphics.partialTicks()) + 180));
		graphics.blit(GuiPipeline.TEXTURED, PLAYER, -4, -4, 0, 0, 8, 8, 8, 8);
		graphics.pose().popMatrix();
		graphics.pose().popMatrix();
		graphics.disableScissor();
		graphics.centeredText(client.font, "N", left + FRAME / 2, y0 + 1, Look.INK);
	}

	private static int color(Sighting.Kind kind) {
		return switch (kind) {
			case PERSON -> PERSON;
			case COMPANION -> Look.GOOD;
			case ENEMY -> Look.BAD;
		};
	}

	private static void at(GuiGraphicsExtractor graphics, double dx, double dz, float scale, Runnable draw) {
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) dx * scale, (float) dz * scale);
		draw.run();
		graphics.pose().popMatrix();
	}

	private static void dot(GuiGraphicsExtractor graphics, int color) {
		graphics.fill(-2, -2, 3, 3, EDGE);
		graphics.fill(-1, -1, 2, 2, color);
	}
}
