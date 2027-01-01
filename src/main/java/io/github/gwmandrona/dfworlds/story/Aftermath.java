package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Drawing;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Wears down or repairs a town that already stands. A building, a room in the rock or a stretch of passage changes only if
 * every block of it is still as the mod built it, so whatever a player built or altered stays. Containers and lecterns are never touched.
 */
final class Aftermath {
	/** No drops, and no neighbours falling off before their own turn. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	/** A block, and the section that decides about it. */
	private record Claim(Halls.Section section, BlockState state) {}

	private Aftermath() {}

	static void show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind before, SiteFate.Kind now) {
		show(level, story, place, before, now, placed -> before, placed -> now);
	}

	/**
	 * The same for a town where not every building is in the same state.
	 *
	 * @param before how the passages and the great hall look, if there are any
	 * @param was    how a building looks
	 */
	static void show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind before, SiteFate.Kind now,
			Function<StoryLevel.PlacedPlot, SiteFate.Kind> was, Function<StoryLevel.PlacedPlot, SiteFate.Kind> is) {
		Map<Halls.Section, StoryLevel.PlacedPlot> plots = new HashMap<>();
		story.plotsOf(place.site().id()).forEach(p -> plots.put(sectionOf(p), p));
		Map<Halls.Section, Map<BlockPos, BlockState>> built = sections(story, place, before, was), next = sections(story, place, now, is);
		built.forEach((section, blocks) -> {
			Map<BlockPos, BlockState> changed = next.get(section);
			StoryLevel.PlacedPlot placed = plots.get(section);
			SiteFate.Kind old = placed == null ? before : was.apply(placed), current = placed == null ? now : is.apply(placed);
			// Halls that were already in ruins at the export used to have no marks in what everyone shares.
			boolean plain = placed == null && !current.ruined()
				// The same goes for towns that were plundered shortly before the export.
				|| old == SiteFate.Kind.PLUNDERED && current == SiteFate.Kind.STANDING;
			if (!isUntouched(level, placed, blocks, plain ? changed : blocks)) return;
			changed.forEach((pos, state) -> {
				// What grew in a place that stays empty may stay too.
				if (state.equals(blocks.get(pos))) return;
				if (!level.getBlockState(pos).equals(state) && !isFull(level, pos)) level.setBlock(pos, state, QUIETLY);
			});
		});
	}

	private static Halls.Section sectionOf(StoryLevel.PlacedPlot placed) {
		return placed.place().plan().underground() && !StoryLevel.isCarved(placed) && placed.plot().use() != TownPlan.Use.GATE
			? Halls.Section.cottage(placed.plot()) : Halls.Section.of(placed.plot());
	}

	private static boolean isFull(ServerLevel level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof Container || level.getBlockEntity(pos) instanceof LecternBlockEntity;
	}

	/** Every block of a site, by section. Written in the same order as {@link TownPlacer#decorate}, because the later one counts. */
	private static Map<Halls.Section, Map<BlockPos, BlockState>> sections(StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind shared,
			Function<StoryLevel.PlacedPlot, SiteFate.Kind> looks) {
		Palette palette = Palette.of(story, place);
		Map<BlockPos, Claim> claims = new HashMap<>();
		// Rooms in the rock that do not look like the passages before them.
		Map<Halls.Section, SiteFate.Kind> others = new HashMap<>();
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			Halls.Section section = sectionOf(placed);
			SiteFate.Kind look = looks.apply(placed);
			if (StoryLevel.isCarved(placed)) {
				if (look != shared) others.put(section, look);
				continue;
			}
			TownPlacer.blocks(placed, palette, look, (pos, state) -> claims.put(pos, new Claim(section, state)));
		}
		if (place.plan().underground()) {
			TownPlacer.halls(place, palette, shared, section -> (pos, state) -> claims.put(pos, new Claim(section, state)));
			for (SiteFate.Kind look : Set.copyOf(others.values())) {
				Map<BlockPos, Claim> all = new HashMap<>();
				TownPlacer.halls(place, palette, look, section -> (pos, state) -> all.put(pos, new Claim(section, state)));
				claims.values().removeIf(claim -> others.get(claim.section()) == look);
				all.forEach((pos, claim) -> {
					if (others.get(claim.section()) == look) claims.put(pos, claim);
				});
			}
		}
		Map<Halls.Section, Map<BlockPos, BlockState>> sections = new HashMap<>();
		claims.forEach((pos, claim) -> sections.computeIfAbsent(claim.section(), s -> new HashMap<>()).put(pos, claim.state()));
		return sections;
	}

	/** @param placed the plot this is, or null for what everyone shares */
	private static boolean isUntouched(ServerLevel level, StoryLevel.PlacedPlot placed, Map<BlockPos, BlockState> built, Map<BlockPos, BlockState> alsoFine) {
		return obstacle(level, placed, built, alsoFine) == null;
	}

	/** What keeps a building from wearing down, for tests to name, or null. */
	static String obstacle(ServerLevel level, StoryLevel story, StoryLevel.PlacedPlot placed, SiteFate.Kind look) {
		Map<BlockPos, BlockState> built = sections(story, placed.place(), look, p -> look).get(sectionOf(placed));
		BlockPos pos = obstacle(level, placed, built, built);
		return pos == null ? null : level.getBlockState(pos) + " instead of " + built.get(pos) + " at " + pos.toShortString();
	}

	private static BlockPos obstacle(ServerLevel level, StoryLevel.PlacedPlot placed, Map<BlockPos, BlockState> built, Map<BlockPos, BlockState> alsoFine) {
		for (Map.Entry<BlockPos, BlockState> block : built.entrySet()) {
			BlockPos pos = block.getKey();
			BlockState actual = level.getBlockState(pos);
			// Doors open and close, so only the kind of block counts.
			if (actual.is(block.getValue().getBlock()) || actual.is(alsoFine.getOrDefault(pos, block.getValue()).getBlock())) continue;
			if (isGround(actual) && isGround(block.getValue())) continue;
			boolean nature = block.getValue().isAir() && (actual.canBeReplaced() || growsWild(actual));
			if (!nature && (placed == null || !isStore(placed, pos, actual))) return pos;
		}
		return null;
	}

	/** Grass spreads and withers by itself, and feet turn a field to earth. */
	private static boolean isGround(BlockState state) {
		return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.MYCELIUM) || state.is(Blocks.PODZOL);
	}

	/** What grows into buildings and stairwells while the land is made, and mushrooms, which spread into dark rooms by themselves. Leaves that a player puts somewhere are marked to stay. */
	private static boolean growsWild(BlockState state) {
		return state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT) || state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM)
			|| state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
	}

	/** Chests where {@link Stores} and {@link Inhabitants} put them in a ruin, and shop barrels, which outlast the shop. */
	private static boolean isStore(StoryLevel.PlacedPlot placed, BlockPos pos, BlockState actual) {
		// Libraries used to have plain bookshelves, and halls a table.
		if (actual.is(Blocks.CHISELED_BOOKSHELF) || actual.is(Blocks.BOOKSHELF)) return Builder.bookcases(placed.plot()).stream().anyMatch(at -> pos.equals(placed.at(at[0], at[1], at[2])));
		if (actual.is(Blocks.LECTERN) || actual.is(Blocks.CRAFTING_TABLE)) return Builder.lectern(placed.plot()).filter(at -> pos.equals(placed.at(at[0], at[1], at[2]))).isPresent();
		if (placed.plot().look() != null && actual.hasBlockEntity() && !actual.is(Blocks.CHEST)) {
			// Whatever holds things stays behind when a house falls.
			int east = pos.getX() - placed.x(), south = pos.getZ() - placed.z();
			Drawing whole = StoryLevel.isCarved(placed) ? Drawings.room(placed.plot()) : Drawings.whole(placed.plot());
			Brick brick = whole.get(placed.plot().ownX(east, south), pos.getY() - placed.floorY(), placed.plot().ownZ(east, south));
			return brick != null && actual.is(Masonry.state(placed.plot().look(), brick).getBlock());
		}
		if (actual.is(Blocks.CHEST)) return pos.equals(placed.at(1, 1, -1)) || pos.equals(placed.at(-1, 1, -1));
		return actual.is(Blocks.BARREL) && Builder.barrels(placed.plot()).stream().anyMatch(at -> pos.equals(placed.at(at[0], at[1], at[2])));
	}
}
