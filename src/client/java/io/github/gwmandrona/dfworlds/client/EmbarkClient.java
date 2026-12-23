package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Shows a new player the embark screen, and brings it back until they have set out. Then opens the journal on its page for newcomers. */
final class EmbarkClient {
	/** Null if there is nothing to choose. */
	private static EmbarkScreen open;

	private EmbarkClient() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(EmbarkPayloads.Offer.TYPE, (offer, context) -> {
			boolean showing = open != null && context.client().gui.screen() == open;
			open = new EmbarkScreen(offer, open);
			if (showing) {
				context.client().gui.setScreen(open);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(EmbarkPayloads.Done.TYPE, (done, context) -> {
			if (open != null && context.client().gui.screen() == open) {
				context.client().gui.setScreen(null);
			}
			open = null;
			DfWorldsClient.openJournal(JournalScreen.Tab.FIRST_STEPS);
		});
		ClientPlayNetworking.registerGlobalReceiver(EmbarkPayloads.Introduce.TYPE, (introduce, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen journal) {
				journal.firstSteps().setIntroduction(introduce.introduction());
			}
		});
		// The world may still be loading when the offer comes, and the pause menu may have been in the way.
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (open != null && client.player != null && client.gui.screen() == null) {
				client.gui.setScreen(open);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> open = null));
	}
}
