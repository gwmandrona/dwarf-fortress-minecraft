package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import java.util.Optional;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.WorldStem;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** What the mod adds to Minecraft's own screens for making and opening worlds. */
public final class WorldPicker {
	private static final ResourceKey<WorldPreset> PRESET =
		ResourceKey.create(Registries.WORLD_PRESET, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "dwarf_fortress"));
	/** The button beside the world type opens this. */
	public static final PresetEditor EDITOR = (parent, settings) -> new WorldPickScreen(parent,
		settings.selectedDimensions().overworld() instanceof DfChunkGenerator generator ? generator.exportName() : "");

	private WorldPicker() {
	}

	public static boolean isOurs(Optional<ResourceKey<WorldPreset>> preset) {
		return preset.filter(PRESET::equals).isPresent();
	}

	public static boolean isOurs(WorldCreationUiState state) {
		Holder<WorldPreset> preset = state.getWorldType().preset();
		return preset != null && isOurs(preset.unwrapKey());
	}

	/** Whoever installs the mod wants to play in its worlds, so those come first. The others are a click away. */
	public static void suggest(Screen screen) {
		if (screen instanceof CreateWorldScreen creating) {
			WorldCreationUiState state = creating.getUiState();
			state.getNormalPresetList().stream().filter(type -> type.preset() != null && isOurs(type.preset().unwrapKey())).findFirst()
				.ifPresent(state::setWorldType);
		}
	}

	/** Another version of the mod would make another world from the same number, and the copy stays in the game it belongs to. So this one gets a new world. */
	public static void renew(CreateWorldScreen screen) {
		if (screen.getUiState().getSettings().selectedDimensions().overworld() instanceof DfChunkGenerator generator && ExportLibrary.isNew(generator.exportName()) && !DfWorldsMod.library().has(generator.exportName())) {
			choose(screen, ExportLibrary.newName(ExportLibrary.numberOf(generator.exportName())));
		}
	}

	/** Makes the new world out of this export. */
	static void choose(CreateWorldScreen parent, String export) {
		parent.getUiState().updateDimensions((registries, dimensions) ->
			dimensions.replaceOverworldGenerator(registries, DfChunkGenerator.of(registries.lookupOrThrow(Registries.BIOME), export)));
	}

	/** Without its export, a saved game has no land. Says so instead of letting the game crash. Empty if all is well. */
	public static Optional<Screen> whyNot(WorldStem stem, Runnable back) {
		if (!(stem.worldDataAndGenSettings().genSettings().dimensions().overworld() instanceof DfChunkGenerator generator)) {
			return Optional.empty();
		}
		String problem = generator.problem();
		return problem.isEmpty() ? Optional.empty()
			: Optional.of(new AlertScreen(back, Component.translatable("selectWorld.dfworlds.gone.title"), Component.literal(problem)));
	}
}
