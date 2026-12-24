package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.FortressPayloads;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Asks for the name of a new place, after the player rang its bell. */
final class FoundingScreen extends StoneScreen {
	private final FortressPayloads.Offer offer;
	private EditBox name;

	private FoundingScreen(FortressPayloads.Offer offer) {
		super(Component.literal("Found a fortress"));
		this.offer = offer;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FortressPayloads.Offer.TYPE, (offer, context) -> {
			if (context.client().gui.screen() == null) {
				context.client().gui.setScreen(new FoundingScreen(offer));
			}
		});
	}

	@Override
	protected void init() {
		super.init();
		String before = name == null ? offer.names().isEmpty() ? "" : offer.names().getFirst() : name.getValue();
		name = new EditBox(font, 0, 0, PAGE, 16, Component.literal("Name"));
		name.setMaxLength(FortressPayloads.LONGEST_NAME);
		name.setHint(Component.literal("Name"));
		name.setValue(before);
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(name);
		setFocused(name);
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, true);
		int x = left + MARGIN, y = top + MARGIN;
		heading(graphics, "Found a place here?", x, y + 1, PAGE);
		y = lines(graphics, offer.settlers() + " " + offer.people() + " would come to live around this bell.", x, y + 18, PAGE, Look.INK) + 6;
		y = lines(graphics, "They bring bread, ale and seeds for a few days. After that they live by what you build and what they make.", x, y, PAGE, Look.INK) + 6;
		lines(graphics, "The world will know of it: people will tell of it, and enemies will come for it.", x, y, PAGE, Look.FAINT);

		x = left + Look.WIDTH - MARGIN - PAGE;
		y = top + MARGIN;
		heading(graphics, "Its name", x, y + 1, PAGE);
		name.setPosition(x, y + 17);
		name.extractRenderState(graphics);
		y += 40;
		for (String each : offer.names()) {
			boolean over = hovered(graphics, x, y - 2, PAGE, 12);
			if (each.equals(name.getValue())) {
				graphics.fill(x - 2, y - 2, x + PAGE + 2, y + 10, Look.HIGHLIGHT);
			}
			text(graphics, each, x + 2, y, over ? Look.GOLD : Look.INK);
			clickable(x, y - 2, PAGE, 12, () -> name.setValue(each));
			y += 13;
		}
		int bottom = top + Look.HEIGHT - MARGIN - 16, half = PAGE / 2 - 2;
		button(graphics, "Found it", x, bottom, half, this::found);
		button(graphics, "Not now", x + PAGE - half, bottom, half, this::onClose);
	}

	private void found() {
		if (name.getValue().isBlank()) {
			return;
		}
		ClientPlayNetworking.send(new FortressPayloads.Found(offer.bell(), name.getValue()));
		onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation()) {
			found();
			return true;
		}
		return super.keyPressed(event);
	}
}
