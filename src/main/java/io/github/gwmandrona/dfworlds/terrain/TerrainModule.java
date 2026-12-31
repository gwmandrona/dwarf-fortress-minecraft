package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelResource;

/** Terrain generation and block mapping. Called once when the mod starts. */
public final class TerrainModule {
	private TerrainModule() {
	}

	public static void init() {
		Identifier id = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "export");
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id, DfChunkGenerator.CODEC);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "underworld"), UnderworldGenerator.CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, id, DfBiomeSource.CODEC);

		// Before the land is needed for the first time.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			DfWorldsMod.library().open(server.getWorldPath(LevelResource.ROOT));
			LevelStem surface = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
			if (surface == null || !(surface.generator() instanceof DfChunkGenerator generator)) return;
			try {
				DfWorldsMod.library().keep(generator.exportName());
			} catch (IOException e) {
				throw new UncheckedIOException("Could not write the new world into the saved game", e);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> DfWorldsMod.library().open(null));

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("dfworld").then(Commands.literal("where").executes(context -> {
				BlockPos pos = BlockPos.containing(context.getSource().getPosition());
				String text = ExportTerrain.of(context.getSource().getLevel())
					.map(export -> export.terrain().describe(export.world(), pos.getX(), pos.getZ()))
					.orElse("This is not one of the worlds of this mod");
				context.getSource().sendSuccess(() -> Component.literal(text), false);
				return 1;
			}))));
	}
}
