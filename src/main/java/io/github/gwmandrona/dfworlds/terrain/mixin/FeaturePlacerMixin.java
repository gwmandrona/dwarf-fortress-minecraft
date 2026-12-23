package io.github.gwmandrona.dfworlds.terrain.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets no tree or boulder start in the middle of a street. Saplings that players plant are not made in a region, so they grow. */
@Mixin(FeaturePlacer.class)
abstract class FeaturePlacerMixin {
	@WrapOperation(
		method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/feature/Feature;place(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean dfworlds$keepStreetsClear(Feature feature, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos,
			Operation<Boolean> place) {
		if (level instanceof WorldGenRegion && generator instanceof DfChunkGenerator land && !land.mayStart(feature, pos)) return false;
		return place.call(feature, level, generator, random, pos);
	}
}
