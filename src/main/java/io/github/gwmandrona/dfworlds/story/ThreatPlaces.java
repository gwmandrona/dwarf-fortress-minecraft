package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds the footholds and the seat of the great threat, once a player comes near. Each is a floor on a foundation with spires that close over it. What they
 * are made of and how they stand follows from what the threat is. Nothing that a player made is ever replaced.
 */
final class ThreatPlaces {
	/** How far a floor reaches, and how far the slope around it. */
	static final int HOLD = 9, SEAT = 24;
	private static final int SLOPE = 9, CEILING = 26, DEEPEST = 24;
	/** From the middle of the seat to each anchor, on both axes. */
	private static final int ANCHORS = 9;
	/** Blocks around that have to be loaded, and how near a player has to be. */
	static final int NEAR = 112;
	private static final int COLUMNS = 160;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/**
	 * @param lean how far the spires close over the middle, 0 to 1
	 * @param even false if each spire has another height
	 */
	private record Look(List<Block> base, List<Block> floor, List<Block> spire, Block tip, Block trim, double lean, boolean even) {}

	private static Look lookOf(Origin origin) {
		return switch (origin) {
			case BEAST -> new Look(List.of(Blocks.PACKED_MUD, Blocks.COARSE_DIRT), List.of(Blocks.PACKED_MUD, Blocks.COARSE_DIRT, Blocks.PACKED_MUD, Blocks.ROOTED_DIRT, Blocks.BONE_BLOCK), List.of(Blocks.BONE_BLOCK), Blocks.BONE_BLOCK, Blocks.MUD_BRICKS, 0.85, true);
			case DEMON -> new Look(List.of(Blocks.BLACKSTONE, Blocks.BASALT), List.of(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.MAGMA_BLOCK), List.of(Blocks.BLACKSTONE, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN), Blocks.SHROOMLIGHT, Blocks.POLISHED_BLACKSTONE, 0.3, false);
			case SORCERER -> new Look(List.of(Blocks.COBBLED_DEEPSLATE, Blocks.DEEPSLATE), List.of(Blocks.DEEPSLATE_TILES, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.SOUL_SAND, Blocks.DEEPSLATE_TILES), List.of(Blocks.DEEPSLATE_BRICKS, Blocks.DEEPSLATE_TILES), Blocks.SEA_LANTERN, Blocks.POLISHED_DEEPSLATE, 0.55, true);
			case KING -> new Look(List.of(Blocks.STONE_BRICKS, Blocks.COBBLESTONE), List.of(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.GRAVEL), List.of(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS), Blocks.CHISELED_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS, 0, false);
			case GOD -> new Look(List.of(Blocks.CALCITE, Blocks.DIORITE), List.of(Blocks.SMOOTH_QUARTZ, Blocks.CALCITE, Blocks.SMOOTH_QUARTZ, Blocks.POLISHED_DIORITE), List.of(Blocks.QUARTZ_BRICKS), Blocks.GOLD_BLOCK, Blocks.CHISELED_QUARTZ_BLOCK, 0.95, true);
		};
	}

	private record Job(int hold, BlockPos middle, int radius, Look look, int[] next) {}

	private final ServerLevel level;
	private final DoomData data;
	private final Queue<Job> jobs = new ArrayDeque<>();

	ThreatPlaces(ServerLevel level, DoomData data) {
		this.level = level;
		this.data = data;
	}

	static int radiusOf(int hold) { return hold == DoomData.SEAT ? SEAT : HOLD; }

	/** The heart of a foothold, or the altar at the seat. */
	static BlockPos heart(BlockPos middle, int hold) { return middle.above(hold == DoomData.SEAT ? 3 : 2); }

	static BlockPos anchor(BlockPos middle, int index) { return middle.offset(index % 2 == 0 ? -ANCHORS : ANCHORS, 2, index < 2 ? -ANCHORS : ANCHORS); }

	/** Where the threat appears. */
	static BlockPos stand(BlockPos middle) { return middle.offset(0, 1, 7); }

	/** The middle of the floor. It is settled the first time somebody comes near, and never again. */
	BlockPos middleOf(StoryLevel story, int hold, Doom.Spot spot) {
		BlockPos known = data.place(hold);
		if (known != null) return known;
		BlockPos found = null;
		// A player may live there already.
		for (int[] step : new int[][] {{0, 0}, {80, 0}, {0, 80}, {-80, 0}, {0, -80}}) {
			BlockPos here = floorAt(story, spot.x() + step[0], spot.z() + step[1]);
			if (found == null) found = here;
			if (Landscape.isSettled(level, here, radiusOf(hold) + 6) || story.placeAt(here.getX(), here.getZ()).isPresent()) continue;
			found = here;
			break;
		}
		data.place(hold, found);
		return found;
	}

	/** Before anyone was there, this is where it should be. */
	static BlockPos floorAt(StoryLevel story, int x, int z) { return new BlockPos(x, Math.max(story.ground().at(x, z), story.dry().at(x, z)) + 1, z); }

	boolean isLoaded(BlockPos middle, int radius) {
		for (int x = middle.getX() - radius >> 4; x <= middle.getX() + radius >> 4; x++) {
			for (int z = middle.getZ() - radius >> 4; z <= middle.getZ() + radius >> 4; z++) if (level.getChunkSource().getChunkNow(x, z) == null) return false;
		}
		return true;
	}

	/** Has it stand there soon, if it does not yet and if nothing is in the way. */
	void want(StoryLevel story, Origin origin, int hold, BlockPos middle) {
		int reach = radiusOf(hold) + SLOPE;
		if (data.isBuilt(hold) || jobs.stream().anyMatch(j -> j.hold == hold) || !isLoaded(middle, reach + 1)) return;
		if (level.players().stream().anyMatch(p -> !p.isSpectator() && Math.hypot(p.getX() - middle.getX(), p.getZ() - middle.getZ()) < reach && Math.abs(p.getY() - middle.getY()) < CEILING)) return;
		jobs.add(new Job(hold, middle, radiusOf(hold), lookOf(origin), new int[1]));
	}

	/** For the command, and for tests. */
	void finish(StoryLevel story) { while (!jobs.isEmpty()) work(story, 10_000); }

	void tick(StoryLevel story) { work(story, COLUMNS); }

	private void work(StoryLevel story, int columns) {
		Job job = jobs.peek();
		if (job == null) return;
		int reach = job.radius + SLOPE, side = 2 * reach + 1;
		for (; columns > 0 && job.next[0] < side * side; columns--, job.next[0]++) {
			int dx = job.next[0] % side - reach, dz = job.next[0] / side - reach;
			if (!level.isLoaded(job.middle.offset(dx, 0, dz))) {
				// Begin again when somebody is back.
				jobs.remove();
				return;
			}
			column(story, job, dx, dz);
		}
		if (job.next[0] < side * side) return;
		jobs.remove();
		furnish(story, job);
		data.build(job.hold);
	}

	private static Block pick(List<Block> from, BlockPos pos) { return from.get(Math.floorMod((pos.getX() * 73428767 ^ pos.getZ() * 912931 ^ pos.getY() * 438289) * 0x9E3779B9 >>> 12, from.size())); }

	private boolean isFree(StoryLevel story, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.isAir() || !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0 && !Landscape.isMadeByPeople(state) && !story.isBuilt(pos);
	}

	private void put(StoryLevel story, BlockPos pos, BlockState state) {
		if (isFree(story, pos) && !level.getBlockState(pos).equals(state)) level.setBlock(pos, state, QUIET);
	}

	private void column(StoryLevel story, Job job, int dx, int dz) {
		double away = Math.hypot(dx, dz);
		if (away > job.radius + SLOPE) return;
		int x = job.middle.getX() + dx, z = job.middle.getZ() + dz, floor = job.middle.getY();
		int ground = Math.max(story.ground().at(x, z), story.dry().at(x, z)), out = (int) Math.ceil(away - job.radius);
		boolean inside = out <= 0;
		// The slope meets the land from above or from below, whichever is nearer.
		int top = inside ? floor : Math.clamp(ground, floor - 2 * out, floor + 2 * out);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = Math.max(Math.min(ground, top) - 1, top - DEEPEST); y <= top; y++) {
			pos.set(x, y, z);
			if (inside) put(story, pos, pick(y == top ? job.look.floor : job.look.base, pos).defaultBlockState());
			else if (y > ground || y == top && ground > top) put(story, pos, pick(job.look.base, pos).defaultBlockState());
		}
		if (inside || ground > top) for (int y = top + 1; y <= floor + CEILING; y++) put(story, pos.set(x, y, z), Blocks.AIR.defaultBlockState());
	}

	private void furnish(StoryLevel story, Job job) {
		boolean seat = job.hold == DoomData.SEAT;
		BlockState trim = job.look.trim.defaultBlockState();
		BlockPos middle = job.middle;
		int count = seat ? 8 : 4 + Math.floorMod(job.hold, 3);
		for (int i = 0; i < count; i++) spire(story, job, Math.PI * 2 * (i + 0.5) / count, i, seat);
		// Steps up to the altar.
		for (int step = seat ? 2 : 1; step >= 1; step--) {
			int wide = seat ? 6 - 2 * step : 1;
			for (int dx = -wide; dx <= wide; dx++) {
				for (int dz = -wide; dz <= wide; dz++) if (Math.abs(dx) + Math.abs(dz) < 2 * wide || !seat) put(story, middle.offset(dx, step, dz), step == 1 || Math.max(Math.abs(dx), Math.abs(dz)) == wide ? trim : pick(job.look.floor, middle.offset(dx, step, dz)).defaultBlockState());
			}
		}
		if (!seat) {
			level.setBlock(heart(middle, job.hold), DoomModule.HEART.defaultBlockState(), QUIET);
			return;
		}
		level.setBlock(heart(middle, job.hold), Blocks.LODESTONE.defaultBlockState(), QUIET);
		throne(story, middle.offset(0, 1, -11), trim);
		for (int i = 0; i < 4; i++) {
			BlockPos anchor = anchor(middle, i);
			put(story, anchor.below(), trim);
			level.setBlock(anchor, anchorState(data.isLit(i)), QUIET);
		}
	}

	static BlockState anchorState(boolean lit) { return (lit ? Blocks.SEA_LANTERN : Blocks.CRYING_OBSIDIAN).defaultBlockState(); }

	void light(BlockPos middle, int anchor, boolean lit) { if (level.isLoaded(anchor(middle, anchor))) level.setBlock(anchor(middle, anchor), anchorState(lit), Block.UPDATE_ALL); }

	private void throne(StoryLevel story, BlockPos foot, BlockState trim) {
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 1; dz++) put(story, foot.offset(dx, 0, dz), trim);
		for (int y = 1; y <= 7; y++) for (int dx = -1; dx <= 1; dx++) if (y < 6 || dx == 0) put(story, foot.offset(dx, y, -2), trim);
		for (int side = -2; side <= 2; side += 4) for (int y = 1; y <= 2; y++) put(story, foot.offset(side, y, -1), trim);
		put(story, foot.offset(0, 1, -1), Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
	}

	private void spire(StoryLevel story, Job job, double angle, int index, boolean seat) {
		Look look = job.look;
		int tall = (seat ? 18 : 9) + (look.even ? 0 : Math.floorMod(index * 7 + job.hold * 5, seat ? 8 : 5) - (seat ? 6 : 3));
		double from = job.radius - (seat ? 3 : 2), lean = look.lean * (seat ? 14 : 5);
		for (int y = 1; y <= tall; y++) {
			double up = y / (double) tall, out = from - lean * up * up, thick = (seat ? 2.1 : 1.3) * (1 - 0.7 * up);
			double cx = Math.cos(angle) * out, cz = Math.sin(angle) * out;
			for (int dx = (int) Math.floor(cx - thick); dx <= Math.ceil(cx + thick); dx++) {
				for (int dz = (int) Math.floor(cz - thick); dz <= Math.ceil(cz + thick); dz++) {
					// The middle block is always there, or thin tips would have gaps.
					if (Math.hypot(dx - cx, dz - cz) > thick && (dx != Math.round(cx) || dz != Math.round(cz))) continue;
					BlockPos pos = job.middle.offset(dx, y, dz);
					put(story, pos, (y == tall ? look.tip : pick(look.spire, pos)).defaultBlockState());
				}
			}
		}
	}

	/** Without what fed it, it falls apart: the heart is gone, and so are the tops of the spires. */
	void crumble(Origin origin, int hold, BlockPos middle) {
		int radius = radiusOf(hold);
		if (data.isBroken(hold) || !data.isBuilt(hold) || !isLoaded(middle, radius)) return;
		Look look = lookOf(origin);
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				int left = 2 + Math.floorMod((dx / 3 * 31 + dz / 3 * 17) * 0x9E3779B9 >>> 9, 5);
				for (int y = left; y <= CEILING; y++) {
					BlockPos pos = middle.offset(dx, y, dz);
					BlockState state = level.getBlockState(pos);
					if (state.is(DoomModule.HEART) || Math.hypot(dx, dz) > 2.5 && (look.spire.contains(state.getBlock()) || state.is(look.tip))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIET);
				}
			}
		}
		if (level.getBlockState(heart(middle, hold)).is(DoomModule.HEART)) level.removeBlock(heart(middle, hold), false);
		level.sendParticles(ParticleTypes.EXPLOSION, middle.getX(), middle.getY() + 4, middle.getZ(), 30, radius / 2.0, 3, radius / 2.0, 0);
		level.playSound(null, middle, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3, 0.5F);
		data.breakDown(hold);
	}
}
