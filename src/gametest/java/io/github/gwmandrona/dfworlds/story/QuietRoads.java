package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.world.level.gamerules.GameRules;

/** Keeps traders, armies, villains, shortages, winters, festivals, prophets and cults away from tests that have nothing to do with them, and monsters that come out at night away from all tests. The weather stays fair, and new worlds are made from the sample. */
public class QuietRoads implements ModInitializer {
	@Override
	public void onInitialize() {
		// Small, quick to load, and the same for as long as the mod exists.
		DfWorldsMod.startIn(ExportLibrary.SAMPLE);
		// A house would stand in the way of other tests in the same town.
		GrowthScenes.letGuildsBuild(site -> false);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> server.getAllLevels().forEach(level -> {
			level.getGameRules().set(HistoryRules.CARAVANS, false, server);
			level.getGameRules().set(HistoryRules.ARMIES, false, server);
			level.getGameRules().set(HistoryRules.VILLAINS, false, server);
			// The land under a test should not change by itself.
			level.getGameRules().set(HistoryRules.WILD_LANDS, false, server);
			level.getGameRules().set(HistoryRules.SEASONS, false, server);
			level.getGameRules().set(HistoryRules.FESTIVALS, false, server);
			level.getGameRules().set(HistoryRules.FAITHS, false, server);
			level.getGameRules().set(WorldSettings.GREAT_THREAT, false, server);
			level.getGameRules().set(WorldSettings.CULTS, false, server);
			level.getGameRules().set(WorldSettings.CURSED_LANDS, false, server);
			level.getGameRules().set(WorldSettings.PIRATES, false, server);
			level.getGameRules().set(WorldSettings.ALCHEMY, false, server);
			level.getGameRules().set(WorldSettings.PROWLERS, false, server);
			level.getGameRules().set(WorldSettings.NIGHT_CREATURES, false, server);
			level.getGameRules().set(WorldSettings.NIGHT_HUNTERS, false, server);
			level.getGameRules().set(HistoryRules.SHORTAGES, false, server);
			level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
			// Snow on a building site is a change that nobody made.
			level.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
		}));
	}
}
