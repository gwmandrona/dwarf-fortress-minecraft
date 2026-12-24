package io.github.gwmandrona.dfworlds.story;

import java.util.HashMap;
import java.util.Map;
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
		show(level, story, place, before, before, now);
	}

	/** @param halls the state of the halls until now, which in older saves is not that of the buildings above */
	static void show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind before, SiteFate.Kind halls, SiteFate.Kind now) {
		Map<Halls.Section, StoryLevel.PlacedPlot> plots = new HashMap<>();
		story.plotsOf(place.site().id()).forEach(p -> plots.put(Halls.Section.of(p.plot()), p));
		Map<Halls.Section, Map<BlockPos, BlockState>> built = sections(story, place, before, halls), next = sections(story, place, now, now);
		built.forEach((section, blocks) -> {
			Map<BlockPos, BlockState> changed = next.get(section);
			// Halls that were already in ruins at the export used to have no marks in what everyone shares.
			boolean plain = section.kind() != Halls.Section.Kind.PLOT && !now.ruined()
				// The same goes for towns that were plundered shortly before the export.
				|| before == SiteFate.Kind.PLUNDERED && now == SiteFate.Kind.STANDING;
			if (!isUntouched(level, plots.get(section), blocks, plain ? changed : blocks)) return;
			changed.forEach((pos, state) -> {
				// What grew in a place that stays empty may stay too.
				if (state.equals(blocks.get(pos))) return;
				if (!level.getBlockState(pos).equals(state) && !isFull(level, pos)) level.setBlock(pos, state, QUIETLY);
			});
		});
	}

	private static boolean isFull(ServerLevel level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof Container || level.getBlockEntity(pos) instanceof LecternBlockEntity;
	}

	/** Every block of a site, by section. Written in the same order as {@link TownPlacer#decorate}, because the later one counts. */
	private static Map<Halls.Section, Map<BlockPos, BlockState>> sections(StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind above, SiteFate.Kind halls) {
		Palette palette = Palette.of(story, place);
		Map<BlockPos, Claim> claims = new HashMap<>();
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			if (StoryLevel.carved(place, placed.plot())) continue;
			Halls.Section section = Halls.Section.of(placed.plot());
			TownPlacer.blocks(placed, palette, above, (pos, state) -> claims.put(pos, new Claim(section, state)));
		}
		if (place.plan().underground()) {
			TownPlacer.halls(place, palette, halls, section -> (pos, state) -> claims.put(pos, new Claim(section, state)));
		}
		Map<Halls.Section, Map<BlockPos, BlockState>> sections = new HashMap<>();
		claims.forEach((pos, claim) -> sections.computeIfAbsent(claim.section(), s -> new HashMap<>()).put(pos, claim.state()));
		return sections;
	}

	/** @param placed the plot this is, or null for what everyone shares */
	private static boolean isUntouched(ServerLevel level, StoryLevel.PlacedPlot placed, Map<BlockPos, BlockState> built, Map<BlockPos, BlockState> alsoFine) {
		for (Map.Entry<BlockPos, BlockState> block : built.entrySet()) {
			BlockPos pos = block.getKey();
			BlockState actual = level.getBlockState(pos);
			// Doors open and close, so only the kind of block counts.
			if (actual.is(block.getValue().getBlock()) || actual.is(alsoFine.get(pos).getBlock())) continue;
			boolean nature = block.getValue().isAir() && (actual.canBeReplaced() || growsWild(actual));
			if (!nature && (placed == null || !isStore(placed, pos, actual))) return false;
		}
		return true;
	}

	/** What grows into buildings and stairwells while the land is made. Leaves that a player puts somewhere are marked to stay. */
	private static boolean growsWild(BlockState state) {
		return state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT)
			|| state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
	}

	/** Chests where {@link Stores} and {@link Inhabitants} put them in a ruin, and shop barrels, which outlast the shop. */
	private static boolean isStore(StoryLevel.PlacedPlot placed, BlockPos pos, BlockState actual) {
		// Libraries used to have plain bookshelves, and halls a table.
		if (actual.is(Blocks.CHISELED_BOOKSHELF) || actual.is(Blocks.BOOKSHELF)) return Builder.bookcases(placed.plot()).stream().anyMatch(at -> pos.equals(placed.at(at[0], at[1], at[2])));
		if (actual.is(Blocks.LECTERN) || actual.is(Blocks.CRAFTING_TABLE)) return Builder.lectern(placed.plot()).filter(at -> pos.equals(placed.at(at[0], at[1], at[2]))).isPresent();
		if (actual.is(Blocks.CHEST)) return pos.equals(placed.at(1, 1, -1)) || pos.equals(placed.at(-1, 1, -1));
		return actual.is(Blocks.BARREL) && Builder.barrels(placed.plot()).stream().anyMatch(at -> pos.equals(placed.at(at[0], at[1], at[2])));
	}
}
