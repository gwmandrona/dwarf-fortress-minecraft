package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.terrain.Block;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Takes pictures of mountains and of every kind of land in a new world, to judge them by eye. The variable
 * DFWORLDS_LAND picks some of them, by the beginning of their names and with commas between.
 */
public class LandClientTest implements FabricClientGameTest {
	/** Chunks to each side that are made before a picture. */
	private static final int SEEN = 11;

	/** Where to stand and what to look at. */
	private record View(String name, int x, int y, int z, int atX, int atY, int atZ) {
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1280, 720));
		String before = DfWorldsMod.startingWorld();
		DfWorldsMod.startIn(Optional.ofNullable(System.getenv("DFWORLDS_LAND_WORLD")).orElse(ExportLibrary.newName(2026)));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setSeed("7");
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 3500",
				"gamerule advance_time false", "gamerule advance_weather false", "gamemode spectator @a"}) {
				game.getServer().runCommand(command);
			}
			context.runOnClient(client -> client.options.renderDistance().set(12));
			context.getInput().pressKey(options -> options.keyToggleGui);
			List<View> views = game.getServer().computeOnServer(server -> {
				List<View> all = views(ExportTerrain.of(server.overworld()).orElseThrow());
				caves(ExportTerrain.of(server.overworld()).orElseThrow().terrain(), all);
				return all;
			});
			String wanted = Optional.ofNullable(System.getenv("DFWORLDS_LAND")).orElse("");
			for (View view : views) {
				if (!wanted.isEmpty() && List.of(wanted.split(",")).stream().noneMatch(view.name::startsWith)) continue;
				game.getServer().runCommand("tp @a %d %d %d facing %d %d %d".formatted(view.x, view.y, view.z, view.atX, view.atY, view.atZ));
				long began = System.nanoTime();
				int made = game.getServer().computeOnServer(server -> {
					int count = 0;
					for (int cz = (view.z >> 4) - SEEN; cz <= (view.z >> 4) + SEEN; cz++) {
						for (int cx = (view.x >> 4) - SEEN; cx <= (view.x >> 4) + SEEN; cx++, count++) server.overworld().getChunk(cx, cz);
					}
					return count;
				});
				DfWorldsMod.LOGGER.info("{}: {} chunks in {} ms", view.name, made, (System.nanoTime() - began) / 1_000_000);
				game.getServer().runCommand(view.name.startsWith("cave") ? "effect give @a minecraft:night_vision infinite 0 true" : "effect clear @a");
				context.waitTicks(160);
				context.takeScreenshot(TestScreenshotOptions.of("land-" + view.name).disableCounterPrefix());
			}
			if (wanted.isEmpty() || wanted.contains("old")) {
				oldPlaces(context, game);
			}
		} finally {
			DfWorldsMod.startIn(before);
		}
	}

	private static List<View> views(ExportTerrain export) {
		DfTerrain terrain = export.terrain();
		List<View> views = new ArrayList<>();
		List<WorldTile> mountains = export.world().tiles().stream().filter(tile -> tile.biome() == Biome.MOUNTAIN && tile.peak() != WorldTile.Peak.VOLCANO)
			.sorted(Comparator.comparingInt(tile -> -tile.elevation())).toList();
		List<WorldTile> seen = new ArrayList<>();
		for (WorldTile tile : mountains) {
			if (seen.size() == 4) break;
			if (seen.stream().anyMatch(other -> Math.hypot(other.x() - tile.x(), other.y() - tile.y()) < 9)) continue;
			seen.add(tile);
			look(terrain, views, "mountain-" + seen.size(), tile, true);
		}
		export.world().tiles().stream().filter(tile -> tile.peak() == WorldTile.Peak.VOLCANO).findFirst().ifPresent(tile -> look(terrain, views, "volcano", tile, true));
		for (Biome biome : Biome.values()) {
			if (biome == Biome.MOUNTAIN || biome.name().startsWith("POOL")) continue;
			export.world().tiles().stream().filter(tile -> tile.biome() == biome && tile.x() > 1 && tile.y() > 1 && tile.x() < export.world().width() - 2 && tile.y() < export.world().height() - 2)
				.max(Comparator.comparingInt(tile -> alike(export, tile))).ifPresent(tile -> look(terrain, views, biome.name().toLowerCase(Locale.ROOT), tile, false));
		}
		return views;
	}

	/** One roomy cave of every kind, seen along its longest way. */
	private static void caves(DfTerrain terrain, List<View> views) {
		Set<String> seen = new HashSet<>();
		Block[] out = new Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y];
		Block[] along = new Block[out.length];
		for (int k = 0; k < 40_000 && seen.size() < 6; k++) {
			int x = (k * 7919) % 12_000 - 6_000;
			int z = (k * 104_729) % 12_000 - 6_000;
			Column column = terrain.column(x, z);
			terrain.fill(x, z, column, out);
			for (int y = -60; y < column.groundY() - 12; y += 6) {
				String kind = terrain.biomeAt(x, y, z, column);
				if (!kind.contains("cave") && !kind.contains("dark")) kind = "minecraft:common";
				if (seen.contains(kind) || !isOpen(out, y - 2, y + 4)) continue;
				for (int[] way : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int far = 0;
					while (far < 24) {
						terrain.fill(x + way[0] * (far + 2), z + way[1] * (far + 2), terrain.column(x + way[0] * (far + 2), z + way[1] * (far + 2)), along);
						if (!isOpen(along, y, y + 1)) break;
						far += 2;
					}
					if (far >= 16 && seen.add(kind)) {
						views.add(new View("cave-" + kind.substring(10), x, y, z, x + way[0] * far, y - 2, z + way[1] * far));
						break;
					}
				}
			}
		}
	}

	private static boolean isOpen(Block[] column, int from, int to) {
		for (int y = from; y <= to; y++) if (column[y - DfTerrain.MIN_Y] != Block.AIR) return false;
		return true;
	}

	/** Minecraft's own structures, from above, or from inside if they are below ground. */
	private static void oldPlaces(ClientGameTestContext context, TestSingleplayerContext game) {
		for (String name : new String[] {"ruined_portal", "desert_pyramid", "jungle_pyramid", "igloo", "swamp_hut", "shipwreck", "ocean_ruin_warm", "monument",
			"trail_ruins", "mineshaft", "trial_chambers", "ancient_city"}) {
			int[] at = game.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				var kind = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace(name)));
				var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(kind), BlockPos.ZERO, 60, false);
				if (found == null) return null;
				var start = level.getChunk(found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(kind.value());
				var box = start.getPieces().get(start.getPieces().size() / 2).getBoundingBox();
				boolean deep = box.maxY() < level.getSeaLevel() - 25;
				return new int[] {box.getCenter().getX(), box.getCenter().getY(), box.getCenter().getZ(), deep ? 1 : 0};
			});
			DfWorldsMod.LOGGER.info("old place {}: {}", name, Arrays.toString(at));
			if (at == null) continue;
			game.getServer().runCommand("effect give @a minecraft:night_vision infinite 0 true");
			game.getServer().runCommand(at[3] == 1 ? "tp @a %d %d %d facing %d %d %d".formatted(at[0], at[1], at[2], at[0] + 10, at[1] - 1, at[2] + 4)
				: "tp @a %d %d %d facing %d %d %d".formatted(at[0] + 18, at[1] + 20, at[2] + 24, at[0], at[1], at[2]));
			context.waitTicks(300);
			context.takeScreenshot(TestScreenshotOptions.of("land-old-" + name).disableCounterPrefix());
		}
	}

	private static int alike(ExportTerrain export, WorldTile tile) {
		int same = 0;
		for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) same += export.world().tile(tile.x() + x, tile.y() + y).biome() == tile.biome() ? 1 : 0;
		return same;
	}

	/** One from afar and one from the ground. Mountains are seen from the lowest ground around their summit. */
	private static void look(DfTerrain terrain, List<View> views, String name, WorldTile tile, boolean high) {
		int[] at = terrain.centreOf(new Coord(tile.x(), tile.y()));
		if (!high) {
			int target = terrain.column(at[0], at[1]).surfaceY();
			views.add(new View(name + "-far", at[0], highest(terrain, at[0], at[1] + 80, 20) + 24, at[1] + 80, at[0], target - 4, at[1]));
			int ground = highest(terrain, at[0] + 24, at[1] + 30, 2);
			views.add(new View(name + "-near", at[0] + 24, ground + 3, at[1] + 30, at[0] - 10, ground + 1, at[1] - 10));
			return;
		}
		int[] top = {at[0], at[1]};
		for (int dz = -90; dz <= 90; dz += 6) {
			for (int dx = -90; dx <= 90; dx += 6) if (terrain.column(at[0] + dx, at[1] + dz).groundY() > terrain.column(top[0], top[1]).groundY()) top = new int[] {at[0] + dx, at[1] + dz};
		}
		int summit = terrain.column(top[0], top[1]).groundY();
		for (int far : new int[] {180, 80}) {
			int[] best = null;
			for (int k = 0; k < 24; k++) {
				int[] stand = {top[0] + (int) (far * Math.cos(k * Math.PI / 12)), top[1] + (int) (far * Math.sin(k * Math.PI / 12))};
				if (best == null || terrain.column(stand[0], stand[1]).surfaceY() < terrain.column(best[0], best[1]).surfaceY()) best = stand;
			}
			int eye = highest(terrain, best[0], best[1], 8) + (far > 100 ? 26 : 4);
			// High enough to look across the valley, not only up a wall.
			if (far > 100) eye = Math.max(eye, summit - 42);
			views.add(new View(name + (far > 100 ? "-far" : "-near"), best[0], eye, best[1], top[0], far > 100 ? summit - 48 : (eye + 2 * summit) / 3, top[1]));
		}
	}

	private static int highest(DfTerrain terrain, int x, int z, int reach) {
		int best = 0;
		for (int dz = -reach; dz <= reach; dz += 2) for (int dx = -reach; dx <= reach; dx += 2) best = Math.max(best, terrain.column(x + dx, z + dz).surfaceY());
		return best;
	}
}
