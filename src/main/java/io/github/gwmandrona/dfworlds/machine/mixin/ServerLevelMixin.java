package io.github.gwmandrona.dfworlds.machine.mixin;

import io.github.gwmandrona.dfworlds.machine.Links;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.WritableLevelData;
import org.spongepowered.asm.mixin.Mixin;

/** Lets the signal of a lever arrive wherever a mechanism leads. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin extends Level {
	private ServerLevelMixin(WritableLevelData data, ResourceKey<Level> dimension, RegistryAccess registries, Holder<DimensionType> type, boolean client, int updates) {
		super(data, dimension, registries, type, client, updates);
	}

	@Override
	public boolean hasNeighborSignal(BlockPos pos) {
		return super.hasNeighborSignal(pos) || Links.isOn((ServerLevel) (Object) this, pos);
	}
}
