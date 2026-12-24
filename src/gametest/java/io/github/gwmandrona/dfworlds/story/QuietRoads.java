package io.github.gwmandrona.dfworlds.story;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** Keeps traders and villains away from tests that have nothing to do with them. */
public class QuietRoads implements ModInitializer {
	@Override
	public void onInitialize() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> server.getAllLevels().forEach(level ->
			{
				level.getGameRules().set(HistoryRules.CARAVANS, false, server);
				level.getGameRules().set(HistoryRules.VILLAINS, false, server);
			}));
	}
}
