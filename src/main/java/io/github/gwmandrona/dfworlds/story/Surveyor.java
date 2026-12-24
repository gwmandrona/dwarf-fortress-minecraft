package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.fortress.Cell;
import io.github.gwmandrona.dfworlds.fortress.Room;
import io.github.gwmandrona.dfworlds.fortress.RoomUse;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.fortress.Survey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Looks over what a player has built, and tells what every room is. */
final class Surveyor {
	/** Whatever is lower than this lies on the floor and does not fill the space, such as a carpet. */
	private static final double FLAT = 0.4;

	/**
	 * What stands around a bell.
	 *
	 * @param crops every plant in the fields, ripe or not
	 * @param beds  indoors or out
	 */
	record Layout(List<Room> rooms, List<BlockPos> crops, int beds) {
		List<Room> all(RoomUse use) {
			return rooms.stream().filter(r -> r.uses().contains(use)).toList();
		}

		/** Every place to work or rest that rooms of this kind have. */
		List<Room.Furnishing> places(RoomUse use) {
			return all(use).stream().flatMap(r -> r.placesFor(use).stream()).toList();
		}
	}

	private Surveyor() {
	}

	/** Empty while part of the place is not loaded. */
	static Optional<Layout> survey(ServerLevel level, BlockPos middle, int reach) {
		if (!level.hasChunksAt(middle.getX() - reach, middle.getZ() - reach, middle.getX() + reach, middle.getZ() + reach)) return Optional.empty();
		List<Spot> furniture = new ArrayList<>();
		List<BlockPos> crops = new ArrayList<>();
		int beds = 0;
		for (int cx = middle.getX() - reach >> 4; cx <= middle.getX() + reach >> 4; cx++) {
			for (int cz = middle.getZ() - reach >> 4; cz <= middle.getZ() + reach >> 4; cz++) {
				LevelChunk chunk = level.getChunk(cx, cz);
				LevelChunkSection[] sections = chunk.getSections();
				for (int i = 0; i < sections.length; i++) {
					if (sections[i].hasOnlyAir() || !sections[i].maybeHas(state -> kindOf(state) != null || state.getBlock() instanceof CropBlock)) continue;
					int minY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
					for (int at = 0; at < 4096; at++) {
						int x = at & 15, y = at >> 8, z = at >> 4 & 15;
						BlockState state = sections[i].getBlockState(x, y, z);
						boolean crop = state.getBlock() instanceof CropBlock;
						if (!crop && kindOf(state) == null) continue;
						BlockPos pos = new BlockPos((cx << 4) + x, minY + y, (cz << 4) + z);
						if (Math.abs(pos.getX() - middle.getX()) > reach || Math.abs(pos.getZ() - middle.getZ()) > reach) continue;
						if (crop) {
							crops.add(pos);
							continue;
						}
						Cell cell = cellAt(level, pos);
						if (cell == Cell.BED) beds++;
						if (cell.isFurniture()) furniture.add(new Spot(pos.getX(), pos.getY(), pos.getZ()));
					}
				}
			}
		}
		return Optional.of(new Layout(Survey.of(furniture, (x, y, z) -> cellAt(level, new BlockPos(x, y, z))), crops, beds));
	}

	private static Cell cellAt(ServerLevel level, BlockPos pos) {
		// Nothing is built out there, and looking would load it.
		if (!level.isLoaded(pos)) return Cell.OPEN;
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return Cell.OPEN;
		Cell kind = kindOf(state);
		if (kind == Cell.SEAT) {
			// The rest are steps and roofs.
			BlockPos above = pos.above();
			return level.getBlockState(pos.below()).isSolid() && level.getBlockState(above).isAir() && !level.canSeeSky(above) ? Cell.SEAT : Cell.WALL;
		}
		if (kind != null) return kind;
		if (state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES)) return Cell.DOOR;
		if (state.is(Blocks.LADDER)) return Cell.OPEN;
		VoxelShape shape = state.getCollisionShape(level, pos);
		return shape.isEmpty() || shape.bounds().maxY < FLAT ? Cell.OPEN : Cell.WALL;
	}

	/** The furniture this block is, or null. */
	private static Cell kindOf(BlockState state) {
		if (state.getBlock() instanceof BedBlock) return state.getValue(BedBlock.PART) == BedPart.HEAD ? Cell.BED : Cell.OPEN;
		if (state.getBlock() instanceof StairBlock) return state.getValue(StairBlock.HALF) == Half.BOTTOM ? Cell.SEAT : null;
		if (state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock) return Cell.CHEST;
		if (state.is(Blocks.SMOKER) || state.is(Blocks.FURNACE) || state.is(BlockTags.CAMPFIRES)) return Cell.STOVE;
		if (state.is(BlockTags.CAULDRONS) || state.is(Blocks.BREWING_STAND)) return Cell.STILL;
		if (state.is(Blocks.BLAST_FURNACE) || state.is(BlockTags.ANVIL) || state.is(Blocks.SMITHING_TABLE)) return Cell.FORGE;
		if (state.is(Blocks.STONECUTTER)) return Cell.SAW;
		if (state.is(Blocks.CRAFTING_TABLE)) return Cell.BENCH;
		if (state.is(Blocks.GRINDSTONE)) return Cell.WHETSTONE;
		return null;
	}
}
