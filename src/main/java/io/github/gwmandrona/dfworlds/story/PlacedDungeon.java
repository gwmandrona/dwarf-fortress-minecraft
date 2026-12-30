package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Delve;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Spot;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** A dungeon at its place in the world. Safe to share between threads. */
public final class PlacedDungeon {
	private record Piece(BlockPos pos, Brick brick) {}

	private record Drawn(List<Spot> spots, Map<Long, List<Piece>> chunks) {}

	private final Dungeon dungeon;
	private final Look look;
	private final BlockPos middle;
	/** Large, and only needed while somebody is near. */
	private SoftReference<Drawn> drawn = new SoftReference<>(null);

	/** @param middle of the building above, at its floor */
	PlacedDungeon(Dungeon dungeon, Look look, BlockPos middle) {
		this.dungeon = dungeon;
		this.look = look;
		this.middle = middle;
	}

	public Dungeon dungeon() { return dungeon; }

	public int site() { return dungeon.site(); }

	public BlockPos middle() { return middle; }

	public BlockPos at(int x, int y, int z) { return middle.offset(x, y, z); }

	public BlockPos at(Spot spot) { return at(spot.x(), spot.y(), spot.z()); }

	public List<Spot> spots() { return drawn().spots; }

	/** Everything of one kind. */
	public List<Spot> spots(Spot.Kind kind) { return spots().stream().filter(s -> s.kind() == kind).toList(); }

	/** What is at this block, or null. */
	Spot spotAt(BlockPos pos) {
		for (Spot spot : spots()) if (at(spot).equals(pos)) return spot;
		return null;
	}

	/** True within its walls, or so many blocks from them. */
	public boolean contains(BlockPos pos, double margin) {
		int x = pos.getX() - middle.getX(), z = pos.getZ() - middle.getZ(), reach = dungeon.reach() + (int) margin;
		return Math.abs(x) <= reach && Math.abs(z) <= reach && dungeon.contains(x, pos.getY() - middle.getY(), z, margin);
	}

	/** The number of the room that this is in, or -1. */
	int roomAt(double x, double y, double z) { return dungeon.roomAt(x - middle.getX() - 0.5, y - middle.getY(), z - middle.getZ() - 0.5, 0.5); }

	private synchronized Drawn drawn() {
		Drawn all = drawn.get();
		if (all != null) return all;
		Delve.Carving carving = Delve.draw(dungeon, look);
		Map<Long, List<Piece>> chunks = new HashMap<>();
		carving.drawing().each((x, y, z, brick) -> {
			BlockPos pos = at(x, y, z);
			chunks.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), k -> new ArrayList<>()).add(new Piece(pos, brick));
		});
		all = new Drawn(carving.spots(), chunks);
		drawn = new SoftReference<>(all);
		return all;
	}

	/** Hands out what lies in one chunk, air first. */
	void lay(long chunk, BiConsumer<BlockPos, BlockState> out) {
		List<Piece> here = drawn().chunks.getOrDefault(chunk, List.of());
		for (Piece piece : here) if (piece.brick.isAir()) Masonry.put(look, piece.brick, piece.pos, out);
		for (Piece piece : here) if (!piece.brick.isAir()) Masonry.put(look, piece.brick, piece.pos, out);
	}

	/** The same for all of it, for tests and pictures. */
	void lay(BiConsumer<BlockPos, BlockState> out) { List.copyOf(drawn().chunks.keySet()).forEach(chunk -> lay(chunk, out)); }
}
