package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.scar.Scar;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** A {@link Scar} with every one of its blocks at its place in the world. Safe to share between threads. */
final class Battleground {
	/** How much the ground may fall under something wide. More than this, and it is left out. */
	private static final int STEEPEST = 4;

	/** One thing that stands there. {@code at} is the ground under its middle. */
	record Placed(ScarPlan.Piece piece, BlockPos at, Map<BlockPos, BlockState> blocks) {}

	private final Scar scar;
	private final List<Placed> pieces = new ArrayList<>();
	private final Map<Long, List<Placed>> byChunk = new LinkedHashMap<>();
	/** Columns with something in them, or next to something. */
	private final Set<Long> columns = new HashSet<>();

	Battleground(Scar scar, List<ScarPlan.Piece> plan, SurfaceHeight ground, SurfaceHeight dry) {
		this.scar = scar;
		for (ScarPlan.Piece piece : plan) place(piece, ground, dry).ifPresent(placed -> {
			pieces.add(placed);
			placed.blocks.keySet().forEach(pos -> {
				List<Placed> here = byChunk.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), k -> new ArrayList<>());
				if (here.isEmpty() || here.getLast() != placed) here.add(placed);
				for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) columns.add(column(pos.getX() + dx, pos.getZ() + dz));
			});
		});
	}

	private static long column(int x, int z) { return ChunkPos.pack(x, z); }

	private static Rotation rotation(Scar scar) {
		return switch (scar.side()) {
			case NORTH -> Rotation.CLOCKWISE_180;
			case WEST -> Rotation.CLOCKWISE_90;
			case EAST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	private Optional<Placed> place(ScarPlan.Piece piece, SurfaceHeight ground, SurfaceHeight dry) {
		int x = scar.x() + scar.turnX(piece.x(), piece.z()), z = scar.z() + scar.turnZ(piece.x(), piece.z()), y = ground.at(x, z);
		Set<Long> under = new HashSet<>();
		boolean[] bad = {false};
		piece.drawing().each((dx, dy, dz, brick) -> {
			int atX = x + scar.turnX(dx, dz), atZ = z + scar.turnZ(dx, dz);
			if (!under.add(column(atX, atZ))) return;
			int here = ground.at(atX, atZ);
			if (dry.at(atX, atZ) > here || Math.abs(here - y) > STEEPEST) bad[0] = true;
		});
		if (bad[0]) return Optional.empty();
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Masonry.lay(piece.look(), piece.drawing(), (dx, dy, dz) -> {
			int atX = x + scar.turnX(dx, dz), atZ = z + scar.turnZ(dx, dz);
			return new BlockPos(atX, (piece.follows() ? ground.at(atX, atZ) : y) + dy, atZ);
		}, rotation(scar), blocks::put);
		if (!piece.follows()) {
			// Where the ground falls away, what stands low gets something to stand on.
			BlockState earth = Masonry.state(piece.look(), Brick.of(Stuff.EARTH)), grass = Masonry.state(piece.look(), Brick.of(Stuff.TURF));
			Map<BlockPos, BlockState> footing = new LinkedHashMap<>();
			blocks.forEach((pos, state) -> {
				if (state.isAir() || pos.getY() < y || pos.getY() > y + 1) return;
				int here = ground.at(pos.getX(), pos.getZ());
				for (int down = Math.min(pos.getY(), y + 1) - 1; down > here; down--) footing.putIfAbsent(pos.atY(down), down == y ? grass : earth);
			});
			footing.forEach(blocks::putIfAbsent);
		}
		return Optional.of(new Placed(piece, new BlockPos(x, y, z), Map.copyOf(blocks)));
	}

	Scar scar() { return scar; }

	List<Placed> pieces() { return pieces; }

	/** Hands out all that falls into this chunk. */
	void lay(ChunkPos chunk, BiConsumer<BlockPos, BlockState> out) {
		for (Placed placed : byChunk.getOrDefault(chunk.pack(), List.of())) {
			placed.blocks.forEach((pos, state) -> {
				if (state.isAir() && pos.getX() >> 4 == chunk.x() && pos.getZ() >> 4 == chunk.z()) out.accept(pos, state);
			});
			placed.blocks.forEach((pos, state) -> {
				if (!state.isAir() && pos.getX() >> 4 == chunk.x() && pos.getZ() >> 4 == chunk.z()) out.accept(pos, state);
			});
		}
	}

	/** True in and right beside everything that stands here. */
	boolean covers(int x, int z) { return columns.contains(column(x, z)); }

	/** What has a block here. */
	Optional<Placed> at(BlockPos pos) {
		return byChunk.getOrDefault(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), List.of()).stream()
			.filter(p -> p.blocks.containsKey(pos) && !p.blocks.get(pos).isAir()).findFirst();
	}

	/** Where this figure lies unburied. */
	Optional<Placed> remainsOf(int figure) {
		return pieces.stream().filter(p -> p.piece.who() == figure && isUnburied(p.piece)).findFirst();
	}

	static boolean isUnburied(ScarPlan.Piece piece) { return piece.who() >= 0 && piece.sort() != ScarPlan.Sort.GRAVE; }
}
