package io.github.gwmandrona.dfworlds.machine;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Power, pumps, gates, traps and hauling. Called once when the mod starts. */
public final class MachineModule {
	/** As often as redstone itself changes. */
	private static final int LINK_TICKS = 2;
	private static final int SHOW_TICKS = 10;

	/** Puts a loaded trap on a floor, where nobody has built anything. It belongs to no one. */
	public static void setTrap(ServerLevel level, BlockPos pos, boolean weapons) {
		if (!level.getBlockState(pos).isAir()) return;
		level.setBlockAndUpdate(pos, (weapons ? Machines.WEAPON_TRAP : Machines.STONE_TRAP).defaultBlockState());
		if (!(level.getBlockEntity(pos) instanceof TrapBlockEntity trap)) return;
		for (int i = 0; i < 2; i++) trap.load(new ItemStack(weapons ? Items.STONE_SWORD : Items.COBBLESTONE));
	}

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
