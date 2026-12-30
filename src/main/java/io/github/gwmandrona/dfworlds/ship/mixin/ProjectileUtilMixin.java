package io.github.gwmandrona.dfworlds.ship.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Minecraft lets nobody aim at those in the same boat. On the deck of a ship, everyone stands for themselves. */
@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
	@WrapOperation(method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getRootVehicle()Lnet/minecraft/world/entity/Entity;"))
	private static Entity dfworlds$apart(Entity entity, Operation<Entity> root) {
		Entity found = root.call(entity);
		return found instanceof Ship ? entity : found;
	}
}
