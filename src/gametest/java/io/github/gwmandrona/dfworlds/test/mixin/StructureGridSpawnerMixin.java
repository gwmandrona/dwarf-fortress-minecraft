package io.github.gwmandrona.dfworlds.test.mixin;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.StructureGridSpawner;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the in-game tests of one environment away from what those before them left behind. Minecraft puts them a few blocks
 * further on, where old floors hang overhead and old mobs join the fight. The order is random, so such failures come and go.
 */
@Mixin(StructureGridSpawner.class)
abstract class StructureGridSpawnerMixin {
	private static final int APART = 1024;

	@Shadow @Final @Mutable
	private Function<ResourceKey<Level>, BlockPos> firstTestNorthWestCorner;
	@Shadow @Final
	private Map<ResourceKey<Level>, ?> grids;

	@Inject(method = "onBatchStart", at = @At("RETURN"))
	private void dfworlds$startFarAway(MinecraftServer server, CallbackInfo info) {
		Function<ResourceKey<Level>, BlockPos> before = firstTestNorthWestCorner;
		firstTestNorthWestCorner = dimension -> before.apply(dimension).offset(0, 0, APART);
		grids.clear();
		// A test that fails leaves its players. In the towns that many tests share, they draw raids and hold up the rest.
		List.copyOf(server.getPlayerList().getPlayers()).forEach(server.getPlayerList()::remove);
	}
}
