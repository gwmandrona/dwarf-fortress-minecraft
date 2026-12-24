package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Terrain generation and block mapping. Called once when the mod starts. */
public final class TerrainModule {
	private TerrainModule() {
	}

	public static void init() {
		Identifier id = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "export");
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, id, DfChunkGenerator.CODEC);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "underworld"), UnderworldGenerator.CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, id, DfBiomeSource.CODEC);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("dfworld").then(Commands.literal("where").executes(context -> {
				BlockPos pos = BlockPos.containing(context.getSource().getPosition());
				String text = ExportTerrain.of(context.getSource().getLevel())
					.map(export -> export.terrain().describe(export.world(), pos.getX(), pos.getZ()))
					.orElse("This world was not made from a Dwarf Fortress export");
				context.getSource().sendSuccess(() -> Component.literal(text), false);
				return 1;
			}))));
	}
}
