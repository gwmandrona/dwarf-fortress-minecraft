package io.github.gwmandrona.dfworlds.machine;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;

/** Power, pumps, gates, traps and hauling. Called once when the mod starts. */
public final class MachineModule {
	/** As often as redstone itself changes. */
	private static final int LINK_TICKS = 2;
	private static final int SHOW_TICKS = 10;

	private MachineModule() {
	}

	/** Has to come before anything asks for a block of the terrain. */
	public static void initBlocks() {
		Machines.init();
	}

	public static void init() {
		Mechanisms.init();
		Hauling.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			Hauling.tick();
			boolean links = server.getTickCount() % LINK_TICKS == 0, show = server.getTickCount() % SHOW_TICKS == 0;
			for (ServerLevel level : server.getAllLevels()) {
				if (links) Links.of(level).tick(level);
				if (show) Mechanisms.show(level);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Mechanisms.forget(handler.getPlayer()));
	}
}
