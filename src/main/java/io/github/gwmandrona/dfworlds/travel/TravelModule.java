package io.github.gwmandrona.dfworlds.travel;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Fast travel across the world map. Called once when the mod starts. */
public final class TravelModule {
	private TravelModule() {
	}

	public static void init() {
		TravelRules.init();
		TravelPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(TravelPayloads.Ask.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			(ask.setOut() ? Journeys.setOut(player, ask.goal()) : Journeys.plan(player, ask.goal()))
				.filter(view -> !ask.setOut() || !view.problem().isEmpty())
				.ifPresent(view -> ServerPlayNetworking.send(player, new TravelPayloads.Offer(view)));
		});
		ServerTickEvents.END_SERVER_TICK.register(Journeys::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Journeys.forget(handler.player.getUUID()));
	}
}
