package io.github.gwmandrona.dfworlds.fighting.mixin;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface ArrowInvoker {
	@Invoker("setPierceLevel")
	void dfworlds$pierce(byte enemies);
}
