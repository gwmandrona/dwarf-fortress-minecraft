package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.husbandry.Animals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Animal.class)
abstract class AnimalMixin {
	/** The young of a creature of the caverns is one too, and not a chicken. */
	@Inject(method = "finalizeSpawnChildFromBreeding", at = @At("HEAD"))
	private void dfworlds$takeAfterParents(ServerLevel level, Animal partner, AgeableMob young, CallbackInfo info) {
		if (young != null) {
			Animals.born((Animal) (Object) this, partner, young);
		}
	}
}
