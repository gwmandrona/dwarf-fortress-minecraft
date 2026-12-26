package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.husbandry.AnimalPayloads;
import io.github.gwmandrona.dfworlds.husbandry.CageBlockEntity;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.world.entity.Entity;

/** Giving orders to an animal. Works like a conversation. */
final class AnimalScreen extends TalkScreen {
	private static final int LARGEST = 46;

	private final AnimalPayloads.Show animal;

	private AnimalScreen(AnimalPayloads.Show animal) {
		super(new TalkView(animal.entityId(), animal.name(), animal.kind(), animal.words(), animal.replies()), reply -> act(animal, reply));
		this.animal = animal;
	}

	static void register() {
		CageRenderer.register();
		MachineRenderer.register();
		ClientPlayNetworking.registerGlobalReceiver(AnimalPayloads.Show.TYPE, (show, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() == null || client.gui.screen() instanceof AnimalScreen) {
				client.gui.setScreen(new AnimalScreen(show));
			}
		});
	}

	private static void act(AnimalPayloads.Show animal, TalkView.Reply reply) {
		if (!reply.id().equals(TalkView.FAREWELL)) {
			ClientPlayNetworking.send(new AnimalPayloads.Act(animal.entityId(), animal.cage(), reply.id()));
		}
		if (reply.id().equals(TalkView.FAREWELL) || reply.id().equals("open") || reply.id().equals("ride") || reply.id().equals("free.sure")) {
			Minecraft.getInstance().gui.setScreen(null);
		}
	}

	private Entity body() {
		if (minecraft.level == null) {
			return null;
		}
		return animal.entityId() >= 0 ? minecraft.level.getEntity(animal.entityId())
			: minecraft.level.getBlockEntity(animal.cage()) instanceof CageBlockEntity cage ? cage.shown() : null;
	}

	@Override
	protected boolean isWithinReach() {
		return minecraft.player.isAlive() && (animal.entityId() >= 0 ? super.isWithinReach() : body() != null && minecraft.player.blockPosition().closerThan(animal.cage(), TALKING_DISTANCE));
	}

	@Override
	protected void portrait(GuiGraphicsExtractor graphics, int y) {
		Entity body = body();
		if (body == null) {
			return;
		}
		// The largest ones have to fit in the frame, too.
		int scale = (int) Math.min(LARGEST, 44 / Math.max(body.getBbWidth() * 1.3F, body.getBbHeight()));
		graphics.enableScissor(left + 12, y + 1, left + 10 + PORTRAIT, top + panelHeight - 12);
		portraitOf(graphics, body, y, scale);
		graphics.disableScissor();
	}

	private void portraitOf(GuiGraphicsExtractor graphics, Entity body, int y, int scale) {
		EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, left + 12, y + 14, left + 10 + PORTRAIT, y + 84, scale, 0.0625F, body);
	}
}
