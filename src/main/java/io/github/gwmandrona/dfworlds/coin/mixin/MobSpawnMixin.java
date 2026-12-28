package io.github.gwmandrona.dfworlds.coin.mixin;

import io.github.gwmandrona.dfworlds.coin.Loot;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Minecraft forgets where a mob came from. */
@Mixin(Mob.class)
abstract class MobSpawnMixin {
	@Inject(method = "finalizeSpawn", at = @At("HEAD"))
	private void dfworlds$rememberSpawner(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData group, CallbackInfoReturnable<SpawnGroupData> result) {
		if (reason == EntitySpawnReason.SPAWNER || reason == EntitySpawnReason.TRIAL_SPAWNER || reason == EntitySpawnReason.SPAWN_ITEM_USE) {
			Loot.markWorthless((Mob) (Object) this);
		}
	}
}
