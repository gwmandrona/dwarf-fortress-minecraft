package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.smithing.Veins;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.random.RandomGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Builds a tribe's camp in a cavern that is there already, but never over something a player made. */
final class CampBuilder {
	private static final int ABOVE = 8;
	private static final int BELOW = 5;

	private CampBuilder() {
	}

	/** True if all the ground a camp needs is loaded, and nothing more will grow there by itself. */
	static boolean isLoaded(ServerLevel level, Tribe tribe) {
		int reach = Tribe.RADIUS + 3;
		for (int z = tribe.z() - reach >> 4; z <= tribe.z() + reach >> 4; z++) {
			for (int x = tribe.x() - reach >> 4; x <= tribe.x() + reach >> 4; x++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null || !Veins.isDone(chunk)) {
					return false;
				}
			}
		}
		return true;
	}

	/** False if someone has dug, built or lit something here, or if there is no ground for the fire. */
	static boolean isFree(ServerLevel level, Tribe tribe, DfTerrain terrain) {
		BlockPos fire = new BlockPos(tribe.x(), tribe.floor() + 1, tribe.z());
		// A pool is no trouble, because it is filled in.
		if (!level.getBlockState(fire.below()).isSolidRender() && level.getFluidState(fire.below()).isEmpty()) {
			return false;
		}
		int reach = Tribe.RADIUS + 2;
		for (BlockPos pos : BlockPos.betweenClosed(fire.offset(-reach, -BELOW, -reach), fire.offset(reach, ABOVE, reach))) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir()) {
				continue;
			}
			if (state.hasBlockEntity() && !isWild(state) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOOL) || state.is(BlockTags.DOORS) || state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)
					|| state.is(BlockTags.RAILS) || EverydaySkills.isWorked(level, pos)) {
				return false;
			}
		}
		// The stairs of a mountain hall may come down here.
		return !(level.getChunkSource().getGenerator() instanceof DfChunkGenerator generator)
			|| Camp.of(tribe, terrain).pieces().stream().noneMatch(piece -> generator.keepsOut(at(piece.at()), Blocks.STONE.defaultBlockState()));
	}

	/** Grows in caves by itself, although it holds data as chests do. */
	private static boolean isWild(BlockState state) {
		return state.is(Blocks.SCULK_SENSOR) || state.is(Blocks.SCULK_SHRIEKER) || state.is(Blocks.SCULK_CATALYST) || state.is(Blocks.POTENT_SULFUR);
	}

	static void build(ServerLevel level, Tribe tribe, DfTerrain terrain) {
		Camp camp = Camp.of(tribe, terrain);
		for (Camp.Piece piece : camp.pieces()) {
			BlockPos pos = at(piece.at());
			BlockState state = stateOf(tribe, piece.part());
			// Pools in the moss would put out the fire and flood the huts.
			if (piece.part() != Camp.Part.ROOF && piece.part() != Camp.Part.DOORWAY && !level.getFluidState(pos.below()).isEmpty()) {
				level.setBlock(pos.below(), block(tribe.people().wall()), Block.UPDATE_CLIENTS);
			}
			if (level.getBlockState(pos).is(Blocks.BEDROCK)) {
				continue;
			}
			level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_ALL);
		}
		if (level.getBlockEntity(at(camp.stores())) instanceof BarrelBlockEntity barrel) {
			RandomGenerator random = tribe.random(3);
			for (Barter.Deal deal : Barter.of(tribe)) {
				if (!deal.friends() || random.nextInt(3) == 0) {
					barrel.setItem(random.nextInt(barrel.getContainerSize()), new ItemStack(item(deal.gives()), deal.givesCount()));
				}
			}
		}
	}

	static BlockPos at(Camp.Spot spot) {
		return new BlockPos(spot.x(), spot.y(), spot.z());
	}

	static Item item(String id) {
		return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElseThrow(() -> new IllegalArgumentException("No item " + id));
	}

	private static BlockState stateOf(Tribe tribe, Camp.Part part) {
		boolean deep = tribe.layer() == 2;
		return switch (part) {
			case FIRE -> (deep ? Blocks.SOUL_CAMPFIRE : Blocks.CAMPFIRE).defaultBlockState();
			case FOOTING, WALL -> block(tribe.people().wall());
			case ROOF -> block(tribe.people().roof());
			case MAT -> Blocks.MOSS_CARPET.defaultBlockState();
			case DOORWAY -> Blocks.AIR.defaultBlockState();
			case POST -> Blocks.DARK_OAK_FENCE.defaultBlockState();
			case SIGN -> Blocks.SKELETON_SKULL.defaultBlockState();
			case LAMP -> (deep ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState();
			case STORES -> Blocks.BARREL.defaultBlockState();
			case FRAME -> (deep ? Blocks.STRIPPED_WARPED_STEM : Blocks.STRIPPED_DARK_OAK_LOG).defaultBlockState();
			case THATCH -> (deep ? Blocks.WARPED_SLAB : Blocks.DARK_OAK_SLAB).defaultBlockState();
			case GAP -> (deep ? Blocks.WARPED_FENCE : Blocks.DARK_OAK_FENCE).defaultBlockState();
			case HANGING_LAMP -> (deep ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState().setValue(LanternBlock.HANGING, true);
			case BEDDING -> Blocks.HAY_BLOCK.defaultBlockState();
			case JAR -> Blocks.DECORATED_POT.defaultBlockState();
			case SEAT -> Blocks.DARK_OAK_LOG.defaultBlockState();
		};
	}

	private static BlockState block(String id) {
		return BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id)).orElseThrow(() -> new IllegalArgumentException("No block " + id)).defaultBlockState();
	}
}
