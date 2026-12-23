package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.travel.TravelPayloads;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** The client's side of journeys. */
final class TravelClient {
	/** Where the player set out for and has not arrived yet, or null. After an ambush, the map opens at it. */
	private static TravelView.Goal headingFor;

	private TravelClient() {
	}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(TravelPayloads.Offer.TYPE, (offer, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen journal) {
				journal.setOffer(offer.view());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(TravelPayloads.Underway.TYPE, (underway, context) -> {
			Minecraft client = context.client();
			client.gui.setScreen(new TravelScreen(underway, client.gui.screen() instanceof JournalScreen journal ? journal.drawnMap() : DfWorldsClient.sketch()));
		});
		ClientPlayNetworking.registerGlobalReceiver(TravelPayloads.Arrived.TYPE, (arrived, context) -> {
			if (arrived.there()) {
				headingFor = null;
			}
			if (context.client().gui.screen() instanceof TravelScreen travel) {
				travel.arrive();
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> headingFor = null));
	}

	static TravelView.Goal headingFor() {
		return headingFor;
	}

	static void ask(TravelView.Goal goal) {
		ClientPlayNetworking.send(new TravelPayloads.Ask(goal, false));
	}

	static void setOut(TravelView.Goal goal) {
		headingFor = goal;
		ClientPlayNetworking.send(new TravelPayloads.Ask(goal, true));
	}
}
