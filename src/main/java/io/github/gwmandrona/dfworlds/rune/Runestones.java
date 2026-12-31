package io.github.gwmandrona.dfworlds.rune;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Puts up the runestones of old times: one by each place that history knows, and a few in the wild. It happens while players are too far away to see it, so old worlds get them too. */
final class Runestones {
	/** Which stones there are, and where. A stone that somebody broke does not come back. */
	static final class Placed extends SavedData {
		private static final Codec<Placed> CODEC = Codec.unboundedMap(Codec.STRING, BlockPos.CODEC).fieldOf("stones").codec().xmap(Placed::new, p -> p.stones);
		private static final SavedDataType<Placed> TYPE = new SavedDataType<>(Runes.id("runestones"), () -> new Placed(Map.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
		private final Map<String, BlockPos> stones;

		private Placed(Map<String, BlockPos> stones) { this.stones = new HashMap<>(stones); }

		static Placed of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

		Map<String, BlockPos> stones() { return Map.copyOf(stones); }

		private void put(String key, BlockPos pos) {
			stones.put(key, pos);
			setDirty();
		}
	}

	/** Between these distances from a player, a stone can appear. */
	private static final int UNSEEN = 36, FAR = 110;
	/** How far from the outskirts of a place its stone stands, and how many spots there are to choose from. */
	private static final int APART = 6, SPOTS = 24;
	/** One stone at most in a square of the wild that is so wide, and in so many of a hundred squares. */
	private static final int SQUARE = 320, SHARE = 45, SCATTER = 260;
	/** Nobody's garden. */
	private static final int YARD = 5, STEEP = 1;

	private Runestones() {}

	/** Called every second for each player. */
	static void check(ServerPlayer player) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null) return;
		Placed placed = Placed.of(level);
		int x = player.getBlockX(), z = player.getBlockZ();
		for (StoryLevel.PlacedSite place : story.places()) {
			int ring = ring(place);
			if (place.distance(x, z) > ring + FAR || placed.stones.containsKey("site" + place.site().id())) continue;
			raise(level, story, player, "site" + place.site().id(), new Random(place.site().id() * 6151L), new BlockPos(place.centerX(), 0, place.centerZ()), (spot, random) -> {
				double angle = Math.PI * 2 * random.nextDouble(), far = ring + random.nextInt(APART);
				return new int[] {place.centerX() + (int) (Math.cos(angle) * far * 1.2), place.centerZ() + (int) (Math.sin(angle) * far * 1.2)};
			}, random -> Inscriptions.stone(Runes.script(level), story.history(), place.site(), random));
		}
		for (int east = Math.floorDiv(x - FAR, SQUARE); east <= Math.floorDiv(x + FAR, SQUARE); east++) {
			for (int south = Math.floorDiv(z - FAR, SQUARE); south <= Math.floorDiv(z + FAR, SQUARE); south++) {
				String key = "wild" + east + "," + south;
				Random dice = new Random(east * 341873128712L + south * 132897987541L);
				if (placed.stones.containsKey(key) || dice.nextInt(100) >= SHARE) continue;
				int west = east * SQUARE, north = south * SQUARE;
				raise(level, story, player, key, dice, null, (spot, random) -> new int[] {west + random.nextInt(SCATTER), north + random.nextInt(SCATTER)}, random -> Inscriptions.lonely(Runes.script(level), random));
			}
		}
	}

	private static int ring(StoryLevel.PlacedSite place) { return place.plan().radius() + 2 * APART; }

	/** Tries one spot after the other, so that it is the same whenever somebody comes from the same side. */
	private static void raise(ServerLevel level, StoryLevel story, ServerPlayer near, String key, Random random, BlockPos toward, BiFunction<Integer, Random, int[]> spots, java.util.function.Function<Random, Clue> words) {
		for (int spot = 0; spot < SPOTS; spot++) {
			int[] at = spots.apply(spot, random);
			double far = Math.hypot(at[0] - near.getX(), at[1] - near.getZ());
			if (far > FAR || level.players().stream().anyMatch(p -> Math.hypot(at[0] - p.getX(), at[1] - p.getZ()) < UNSEEN)) continue;
			Optional<BlockPos> pos = ground(level, story, at[0], at[1]);
			if (pos.isEmpty()) continue;
			Direction facing = toward == null ? Direction.from2DDataValue(random.nextInt(4)) : Direction.getApproximateNearest(at[0] - toward.getX(), 0, at[1] - toward.getZ());
			put(level, pos.get(), facing, words.apply(random));
			Placed.of(level).put(key, pos.get());
			return;
		}
	}

	static void put(ServerLevel level, BlockPos pos, Direction facing, Clue clue) {
		level.setBlock(pos.above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
		level.setBlockAndUpdate(pos, Runes.STONE.defaultBlockState().setValue(RunestoneBlock.FACING, facing));
		if (level.getBlockEntity(pos) instanceof RunestoneBlockEntity stone) stone.write(clue);
	}

	/** Where a stone can stand in this column, if that is wild land and even enough. */
	private static Optional<BlockPos> ground(ServerLevel level, StoryLevel story, int x, int z) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return Optional.empty();
		BlockPos pos = new BlockPos(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1, z);
		BlockState floor = chunk.getBlockState(pos.below()), here = chunk.getBlockState(pos), above = chunk.getBlockState(pos.above());
		if (!floor.isFaceSturdy(level, pos.below(), Direction.UP) || floor.is(BlockTags.LOGS) || floor.is(BlockTags.ICE) || Landscape.isMadeByPeople(floor)) return Optional.empty();
		if (!here.canBeReplaced() || !here.getFluidState().isEmpty() || !above.canBeReplaced() || !above.getFluidState().isEmpty()) return Optional.empty();
		if (story.isBuilt(pos) || story.isByStreet(pos) || EverydaySkills.isAnyWorked(chunk) || Landscape.isSettled(level, pos, YARD)) return Optional.empty();
		for (Direction side : Direction.Plane.HORIZONTAL) {
			LevelChunk beside = level.getChunkSource().getChunkNow(x + side.getStepX() >> 4, z + side.getStepZ() >> 4);
			if (beside == null || Math.abs(beside.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + side.getStepX() & 15, z + side.getStepZ() & 15) + 1 - pos.getY()) > STEEP) return Optional.empty();
		}
		return Optional.of(pos);
	}
}
