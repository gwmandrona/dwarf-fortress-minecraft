package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Look;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Writes the part of every building that falls inside one chunk, so chunks can generate in any order. */
public final class TownPlacer {
	/** Open space kept above roofs, where hills or trees would otherwise poke through. */
	private static final int HEADROOM = 6;

	private TownPlacer() {}

	public static void decorate(ChunkAccess chunk, StoryLevel level) {
		ChunkWriter land = new ChunkWriter(chunk);
		level.built().scarsIn(chunk.getPos().x(), chunk.getPos().z()).forEach(scar -> level.built().ground(scar).lay(chunk.getPos(), land::set));
		Commons.lay(chunk, level, land::set);
		// All the ground first, because the bank of one house can reach under the roof of the next.
		for (StoryLevel.PlacedPlot placed : level.plotsIn(chunk.getPos())) {
			if (isGraded(placed.plot())) Grading.lay(level, placed, land::covers, land::set);
		}
		for (StoryLevel.PlacedPlot placed : level.plotsIn(chunk.getPos())) {
			ChunkWriter out = new ChunkWriter(chunk);
			place(out, level, placed);
		}
		for (StoryLevel.PlacedPlot placed : level.plotsIn(chunk.getPos())) {
			ChunkWriter out = new ChunkWriter(chunk);
			Doorsteps.blocks(level, placed, out::set);
		}
		// After the building above, because the stair goes through its floor.
		for (PlacedDungeon dungeon : level.dungeonsIn(chunk.getPos())) dungeon.lay(chunk.getPos().pack(), new ChunkWriter(chunk)::set);
		// After the gate, because the stair goes through its floor.
		for (StoryLevel.PlacedSite site : level.hallsIn(chunk.getPos())) {
			ChunkWriter out = new ChunkWriter(chunk);
			Palette palette = Palette.of(level, site);
			ChunkPos pos = chunk.getPos();
			halls(site, palette, SiteFate.lookOf(level.history(), site.site()), pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ(), section -> out::set);
		}
	}

	/** Every block of a site's halls in the given state of repair, each handed to the section it belongs to. */
	static void halls(StoryLevel.PlacedSite site, Palette palette, SiteFate.Kind fate, Function<Halls.Section, BiConsumer<BlockPos, BlockState>> out) {
		halls(site, palette, fate, Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2, out);
	}

	/** Only what is within these bounds has to be handed out. */
	private static void halls(StoryLevel.PlacedSite site, Palette palette, SiteFate.Kind fate, int minX, int minZ, int maxX, int maxZ, Function<Halls.Section, BiConsumer<BlockPos, BlockState>> out) {
		TownPlan plan = site.plan().shownAs(fate);
		Function<Halls.Section, Builder.Sink> sinks = section -> {
			BiConsumer<BlockPos, BlockState> blocks = out.apply(section);
			return (x, y, z, part) -> put(blocks, palette, new BlockPos(site.centerX() + x, site.hallY() + y, site.centerZ() + z), part);
		};
		if (plan.look() == null) {
			Halls.carve(plan, site.gateY() - site.hallY(), sinks);
		} else {
			Look look = plan.look();
			Halls.draw(plan, site.gateY() - site.hallY(), minX - site.centerX(), minZ - site.centerZ(), maxX - site.centerX(), maxZ - site.centerZ(), new Halls.Sinks(sinks, section -> {
				BiConsumer<BlockPos, BlockState> blocks = out.apply(section);
				return (x, y, z, brick) -> Masonry.put(look, brick, new BlockPos(site.centerX() + x, site.hallY() + y, site.centerZ() + z), blocks);
			}));
		}
		site.wayDown().ifPresent(way -> Halls.descend(plan, way, sinks));
	}

	/** Every block of one building in the given state of repair, doors and beds complete. */
	static void blocks(StoryLevel.PlacedPlot placed, Palette palette, SiteFate.Kind fate, BiConsumer<BlockPos, BlockState> out) {
		TownPlan.Plot plot = placed.plot();
		if (plot.look() != null) {
			Masonry.lay(plot.look(), Drawings.of(plot, fate), placed::at, placed.rotation(), out);
			return;
		}
		long seed = placed.place().site().id() * 31L + plot.x() * 1_009L + plot.z();
		Builder.build(plot, fate, seed, (x, y, z, part) -> put(out, palette, placed.at(x, y, z), part));
	}

	private static void put(BiConsumer<BlockPos, BlockState> out, Palette palette, BlockPos pos, Builder.Part part) {
		BlockState state = palette.state(part);
		if (part == Builder.Part.DOOR || part == Builder.Part.IRON_DOOR) {
			out.accept(pos.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		} else if (part == Builder.Part.BED) {
			out.accept(pos.north(), state.setValue(BedBlock.PART, BedPart.HEAD));
		}
		out.accept(pos, state);
	}

	private static boolean isGraded(TownPlan.Plot plot) { return plot.look() != null && plot.look().kind().hasWalls(); }

	private static void place(ChunkWriter out, StoryLevel level, StoryLevel.PlacedPlot placed) {
		TownPlan.Plot plot = placed.plot();
		Palette palette = Palette.of(level, placed.place());
		if (!isGraded(plot) && plot.use() != TownPlan.Use.DEN) prepareGround(out, level, placed, palette);
		blocks(placed, palette, SiteFate.lookOf(level.history(), placed.place().site()), out::set);
	}

	private static void prepareGround(ChunkWriter out, StoryLevel level, StoryLevel.PlacedPlot placed, Palette palette) {
		TownPlan.Plot plot = placed.plot();
		int walls = placed.floorY() + plot.storeys() * Builder.STOREY;
		int roof = walls + Builder.roofHeight(plot);
		for (int dx = -plot.width() / 2; dx <= plot.width() / 2; dx++) {
			for (int dz = -plot.depth() / 2; dz <= plot.depth() / 2; dz++) {
				int x = placed.x() + dx, z = placed.z() + dz;
				if (!out.covers(x, z)) continue;
				int ground = level.ground().at(x, z);
				for (int y = ground; y < placed.floorY(); y++) out.set(new BlockPos(x, y, z), palette.foundation().defaultBlockState());
				for (int y = walls + 1; y <= Math.max(roof, ground) + HEADROOM; y++) out.set(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
			}
		}
	}

	private record ChunkWriter(ChunkAccess chunk) {
		boolean covers(int x, int z) {
			ChunkPos pos = chunk.getPos();
			return x >> 4 == pos.x() && z >> 4 == pos.z();
		}

		void set(BlockPos pos, BlockState state) {
			if (!covers(pos.getX(), pos.getZ()) || chunk.isOutsideBuildHeight(pos)) return;
			chunk.setBlockState(pos, state);
			// Clients draw these only if they have data, which new land does not give them by itself.
			if (state.getBlock() instanceof EntityBlock drawn && (state.getBlock() instanceof AbstractSkullBlock || state.getBlock() instanceof AbstractBannerBlock)) chunk.setBlockEntity(drawn.newBlockEntity(pos, state));
		}
	}
}
