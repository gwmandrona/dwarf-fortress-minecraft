package io.github.gwmandrona.dfworlds.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.client.WorldPicker;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Minecraft's list of world types with a page of settings is fixed, so this adds the mod's wherever the list is read. */
@Mixin(WorldCreationUiState.class)
abstract class WorldCreationUiStateMixin {
	@WrapOperation(method = {"getPresetEditor", "updatePresetLists"},
		at = @At(value = "INVOKE", target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	@SuppressWarnings("unchecked")
	private Object dfworlds$addEditor(Map<?, ?> editors, Object preset, Operation<Object> original) {
		return preset instanceof Optional<?> key && WorldPicker.isOurs((Optional) key) ? WorldPicker.EDITOR : original.call(editors, preset);
	}
}
