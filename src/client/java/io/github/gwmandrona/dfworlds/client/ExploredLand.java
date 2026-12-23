package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.MapTile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * The land the player has walked through, as the mini-map draws it. It grows a few chunks at a time around the player, and
 * is saved in tiles. Only the tiles near the player are in memory.
 */
final class ExploredLand implements AutoCloseable {
	/** In chunks. */
	private static final int SIGHT = 5;
	private static final int CHUNKS_PER_TICK = 2;
	/** Someone this far below the open sky is in a cave or a hall, and sees nothing of the land above. */
	private static final int UNDERGROUND = 10;
	private static final int UPLOAD_TICKS = 10;
	private static final int SAVE_TICKS = 600;
	/** In tiles. The mini-map never reaches farther than one. */
	private static final int KEPT = 2;

	/** The chunks around the player, nearest first. */
	private static final List<int[]> AROUND = around();

	private static final class Loaded {
		private final MapTile tile;
		private boolean unsaved;
		private boolean changed = true;
		/** Null until the tile is first shown. */
		private TextureResources texture;

		private Loaded(MapTile tile) {
			this.tile = tile;
		}
	}

	private record Spot(int x, int z) {
	}

	private final Path folder;
	private final Map<Spot, Loaded> tiles = new HashMap<>();
	/** Writes one after the other, so an older version never replaces a newer one. */
	private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);
	private int next;
	private int ticks;
	private boolean underground;

	ExploredLand(Path folder) {
		this.folder = folder;
	}

	private static List<int[]> around() {
		List<int[]> chunks = new ArrayList<>();
		for (int x = -SIGHT; x <= SIGHT; x++) {
			for (int z = -SIGHT; z <= SIGHT; z++) {
				if (x * x + z * z <= SIGHT * SIGHT + 1) {
					chunks.add(new int[] {x, z});
				}
			}
		}
		chunks.sort(Comparator.comparingInt(c -> c[0] * c[0] + c[1] * c[1]));
		return chunks;
	}

	/** True while the player is too deep to see the land. */
	boolean isUnderground() {
		return underground;
	}

	/** True if this block is on the map. */
	boolean knows(int x, int z) {
		return tile(MapTile.indexOf(x), MapTile.indexOf(z)).tile.get(x, z) != 0;
	}

	void tick(ClientLevel level, LocalPlayer player) {
		ticks++;
		ChunkPos here = player.chunkPosition();
		if (level.getChunkSource().getChunkNow(here.x(), here.z()) != null) {
			// Leaves count as sky, or every forest would be a cave.
			underground = player.getBlockY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, player.getBlockX(), player.getBlockZ()) - UNDERGROUND
				&& !isUnderTree(level, player);
			if (!underground) {
				for (int i = 0; i < CHUNKS_PER_TICK; i++) {
					int[] offset = AROUND.get(next);
					next = (next + 1) % AROUND.size();
					LevelChunk chunk = level.getChunkSource().getChunkNow(here.x() + offset[0], here.z() + offset[1]);
					if (chunk != null) {
						draw(level, chunk);
					}
				}
			}
		}
		if (ticks % UPLOAD_TICKS == 0) {
			tiles.forEach((spot, loaded) -> {
				if (loaded.changed && loaded.texture != null) {
					upload(loaded);
				}
			});
		}
		if (ticks % SAVE_TICKS == 0) {
			tidy(MapTile.indexOf(player.getBlockX()), MapTile.indexOf(player.getBlockZ()));
		}
	}

	private static boolean isUnderTree(ClientLevel level, LocalPlayer player) {
		return level.canSeeSky(player.blockPosition().above()) || level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			player.getBlockX(), player.getBlockZ()) - UNDERGROUND <= player.getBlockY();
	}

	/** Colors one chunk as Minecraft's own maps do: by the block on top, lighter where the land rises to the north. */
	private void draw(ClientLevel level, LevelChunk chunk) {
		int west = chunk.getPos().getMinBlockX(), north = chunk.getPos().getMinBlockZ();
		Loaded loaded = tile(MapTile.indexOf(west), MapTile.indexOf(north));
		LevelChunk beyond = level.getChunkSource().getChunkNow(chunk.getPos().x(), chunk.getPos().z() - 1);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int dx = 0; dx < 16; dx++) {
			int before = beyond == null ? Integer.MIN_VALUE : top(level, beyond, pos.set(west + dx, 0, north - 1));
			for (int dz = 0; dz < 16; dz++) {
				int x = west + dx, z = north + dz;
				int height = top(level, chunk, pos.set(x, 0, z));
				BlockState state = chunk.getBlockState(pos);
				MapColor color = state.getMapColor(level, pos);
				if (color != MapColor.NONE) {
					int checker = x + z & 1;
					MapColor.Brightness light = color == MapColor.WATER ? waterLight(depth(level, chunk, pos), checker)
						: landLight(before == Integer.MIN_VALUE ? 0 : height - before, checker);
					if (loaded.tile.set(x, z, color.getPackedId(light))) {
						loaded.changed = true;
						loaded.unsaved = true;
					}
				}
				before = height;
			}
		}
	}

	/** Moves the position down to the highest block that has a color, and returns its height. */
	private static int top(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos) {
		pos.setY(chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()));
		while (pos.getY() > level.getMinY() && chunk.getBlockState(pos).getMapColor(level, pos) == MapColor.NONE) {
			pos.setY(pos.getY() - 1);
		}
		return pos.getY();
	}

	private static int depth(ClientLevel level, LevelChunk chunk, BlockPos.MutableBlockPos pos) {
		int depth = 0;
		// Deeper water does not get any darker.
		while (depth < 10 && pos.getY() > level.getMinY() && !chunk.getBlockState(pos).getFluidState().isEmpty()) {
			pos.setY(pos.getY() - 1);
			depth++;
		}
		return depth;
	}

	private static MapColor.Brightness waterLight(int depth, int checker) {
		double dark = depth * 0.1 + checker * 0.2;
		return dark < 0.5 ? MapColor.Brightness.HIGH : dark > 0.9 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
	}

	private static MapColor.Brightness landLight(int rise, int checker) {
		double light = rise * 0.8 + (checker - 0.5) * 0.4;
		return light > 0.6 ? MapColor.Brightness.HIGH : light < -0.6 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
	}

	/** The texture of a tile, for the mini-map to draw. */
	Identifier texture(int tileX, int tileZ) {
		Loaded loaded = tile(tileX, tileZ);
		Identifier location = location(tileX, tileZ);
		if (loaded.texture == null) {
			try (NativeImage image = image(loaded.tile)) {
				loaded.texture = TextureResources.from2dImage(() -> "Explored land " + tileX + ", " + tileZ, image);
			}
			loaded.changed = false;
			Minecraft.getInstance().getTextureManager().registerProvider(location, new ExternalTextureProvider(loaded.texture));
		}
		return location;
	}

	private static Identifier location(int tileX, int tileZ) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "explored/" + tileX + "_" + tileZ);
	}

	private static void upload(Loaded loaded) {
		try (NativeImage image = image(loaded.tile)) {
			image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), loaded.texture.texture());
		}
		loaded.changed = false;
	}

	private static NativeImage image(MapTile tile) {
		NativeImage image = new NativeImage(MapTile.SIZE, MapTile.SIZE, false);
		for (int z = 0; z < MapTile.SIZE; z++) {
			for (int x = 0; x < MapTile.SIZE; x++) {
				// Transparent where nothing is known.
				image.setPixel(x, z, MapColor.getColorFromPackedId(tile.get(x, z)));
			}
		}
		return image;
	}

	private Loaded tile(int x, int z) {
		return tiles.computeIfAbsent(new Spot(x, z), this::read);
	}

	private Path file(Spot spot) {
		return folder.resolve(spot.x + "_" + spot.z + ".tile");
	}

	private Loaded read(Spot spot) {
		// The tile may have been put away a moment ago.
		writing.join();
		Path file = file(spot);
		if (Files.exists(file)) {
			try {
				return new Loaded(MapTile.unpack(Files.readAllBytes(file)));
			} catch (IOException e) {
				DfWorldsMod.LOGGER.warn("Could not read {}, so that land has to be explored again", file, e);
			}
		}
		return new Loaded(new MapTile());
	}

	private void write(Spot spot, Loaded loaded) {
		if (!loaded.unsaved) {
			return;
		}
		loaded.unsaved = false;
		byte[] packed = loaded.tile.pack();
		Path file = file(spot);
		writing = writing.thenRunAsync(() -> {
			try {
				Files.createDirectories(folder);
				Path unfinished = file.resolveSibling(file.getFileName() + ".new");
				Files.write(unfinished, packed);
				Files.move(unfinished, file, StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException e) {
				DfWorldsMod.LOGGER.warn("Could not save {}", file, e);
			}
		});
	}

	/** Saves what is new, and puts away what is far from the player. */
	private void tidy(int tileX, int tileZ) {
		for (Iterator<Map.Entry<Spot, Loaded>> each = tiles.entrySet().iterator(); each.hasNext();) {
			Map.Entry<Spot, Loaded> entry = each.next();
			Spot spot = entry.getKey();
			write(spot, entry.getValue());
			if (Math.max(Math.abs(spot.x - tileX), Math.abs(spot.z - tileZ)) > KEPT) {
				release(spot, entry.getValue());
				each.remove();
			}
		}
	}

	private static void release(Spot spot, Loaded loaded) {
		if (loaded.texture != null) {
			Minecraft.getInstance().getTextureManager().release(location(spot.x, spot.z));
			loaded.texture.close();
		}
	}

	/** Saves everything before it returns, because the game may be about to end. */
	@Override
	public void close() {
		tiles.forEach((spot, loaded) -> {
			write(spot, loaded);
			release(spot, loaded);
		});
		tiles.clear();
		writing.join();
	}
}
