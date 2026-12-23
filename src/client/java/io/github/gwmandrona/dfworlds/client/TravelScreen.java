package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.travel.TravelPayloads;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Shows the player moving across the map until they arrive. It also hides the land while it is still loading. */
final class TravelScreen extends StoneScreen {
	private static final int MAP = Look.HEIGHT - 2 * MARGIN + 2;
	/** Never keeps a player from seeing what attacks them for longer than this. */
	private static final int LONGEST_LOADING = 30;
	/** If the server never answers, the player can go on playing. */
	private static final int LONGEST_JOURNEY = 1400;

	private final TravelPayloads.Underway journey;
	private final WorldSketch map;
	private SketchTexture texture;
	private int ticks;
	private int arrivedAt = -1;

	/** @param map may be null */
	TravelScreen(TravelPayloads.Underway journey, WorldSketch map) {
		super(Component.literal("On the way"));
		this.journey = journey;
		this.map = map;
	}

	void arrive() {
		arrivedAt = ticks;
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void tick() {
		ticks++;
		boolean loaded = arrivedAt >= 0 && minecraft.player != null && minecraft.level != null
			&& minecraft.level.hasChunk(minecraft.player.getBlockX() >> 4, minecraft.player.getBlockZ() >> 4) && ticks > arrivedAt + 5;
		if (loaded || arrivedAt >= 0 && ticks > arrivedAt + LONGEST_LOADING || ticks > LONGEST_JOURNEY) {
			onClose();
		}
	}

	@Override
	public void removed() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, false);
		int x = left + MARGIN - 1;
		int y = top + MARGIN - 1;
		int tx = x + MAP + 9;
		int width = left + Look.WIDTH - MARGIN - tx;
		heading(graphics, "On the way", tx, y + 1, width);
		lines(graphics, "To " + journey.name(), tx, y + 17, width, Look.INK);
		if (map == null) {
			return;
		}
		if (texture == null) {
			texture = new SketchTexture(map);
		}
		graphics.fill(x - 1, y - 1, x + MAP + 1, y + MAP + 1, Look.INK);
		graphics.blit(GuiPipeline.TEXTURED, texture.location(), x, y, 0, 0, MAP, MAP, map.width(), map.height(), map.width(), map.height());
		RouteLine.draw(graphics, journey.path(), blockX -> x + map.pointX(blockX, MAP), blockZ -> y + map.pointY(blockZ, MAP));
		if (!journey.path().isEmpty()) {
			// If the land takes longer to load, the player waits just before the end.
			TravelView.Point here = RouteLine.at(journey.path(), Math.min(0.97, ticks / (double) journey.ticks()));
			graphics.blit(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("textures/map/decorations/player.png"),
				x + map.pointX(here.x(), MAP) - 4, y + map.pointY(here.z(), MAP) - 4, 0, 0, 8, 8, 8, 8);
		}
	}
}
