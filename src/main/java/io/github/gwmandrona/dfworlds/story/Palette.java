package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.Locale;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The materials each people builds with. */
public record Palette(Block foundation, Block floor, Block wall, Block corner, Block roof, Block door, Block overgrown, Block rubble) {
	private static final Palette DWARF = new Palette(Blocks.COBBLESTONE, Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS,
		Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.SPRUCE_DOOR, Blocks.MOSSY_STONE_BRICKS, Blocks.COBBLESTONE);
	private static final Palette HUMAN = new Palette(Blocks.COBBLESTONE, Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS,
		Blocks.OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.OAK_DOOR, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE);
	private static final Palette ELF = new Palette(Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.BIRCH_PLANKS,
		Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_DOOR, Blocks.MOSS_BLOCK, Blocks.COARSE_DIRT);
	private static final Palette GOBLIN = new Palette(Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS,
		Blocks.CHISELED_POLISHED_BLACKSTONE, Blocks.BLACKSTONE, Blocks.DARK_OAK_DOOR, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE);

	/** The builder of a site, or the likely one if the export does not say. */
	public static Palette of(StoryLevel level, StoryLevel.PlacedSite place) {
		String race = level.history().entity(place.site().civId()).map(Entity::race).orElse("").toUpperCase(Locale.ROOT);
		return switch (race) {
			case "DWARF" -> DWARF;
			case "ELF" -> ELF;
			case "GOBLIN" -> GOBLIN;
			case "HUMAN" -> HUMAN;
			default -> switch (place.site().type().toLowerCase(Locale.ROOT)) {
				case "fortress", "mountain halls", "hillocks" -> DWARF;
				case "forest retreat" -> ELF;
				case "dark fortress", "dark pits" -> GOBLIN;
				default -> HUMAN;
			};
		};
	}

	public BlockState state(Builder.Part part) {
		return switch (part) {
			case AIR -> Blocks.AIR.defaultBlockState();
			case FOUNDATION -> foundation.defaultBlockState();
			case FLOOR -> floor.defaultBlockState();
			case WALL -> wall.defaultBlockState();
			case CORNER -> corner.defaultBlockState();
			case WINDOW -> Blocks.GLASS.defaultBlockState();
			case ROOF -> roof.defaultBlockState();
			// Facing is the way a person looks as they walk in from the south.
			case DOOR -> door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
			case IRON_DOOR -> Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
			case BUTTON_NORTH -> Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING, Direction.NORTH);
			case BUTTON_SOUTH -> Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING, Direction.SOUTH);
			case LADDER -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST);
			case LIGHT -> Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
			case BED -> Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
			case TABLE -> Blocks.CRAFTING_TABLE.defaultBlockState();
			case BOOKCASE -> Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(ChiseledBookShelfBlock.FACING, Direction.EAST);
			case LECTERN_NORTH -> Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH);
			case LECTERN_SOUTH -> Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH);
			case SHELF -> Blocks.BOOKSHELF.defaultBlockState();
			case ALTAR -> Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
			case GRAVE -> Blocks.SMOOTH_STONE.defaultBlockState();
			case BARREL -> Blocks.BARREL.defaultBlockState();
			case ENGRAVING -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
			case RUBBLE -> rubble.defaultBlockState();
			case SCORCHED -> Blocks.BASALT.defaultBlockState();
			case OVERGROWN -> overgrown.defaultBlockState();
			case CLOTH -> Blocks.WOOL.brown().defaultBlockState();
			case CAMPFIRE -> Blocks.CAMPFIRE.defaultBlockState();
			case CANDLE -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true);
			case LAMP -> Blocks.SHROOMLIGHT.defaultBlockState();
			case STEP_NORTH -> step(Direction.NORTH);
			case STEP_EAST -> step(Direction.EAST);
			case STEP_SOUTH -> step(Direction.SOUTH);
			case STEP_WEST -> step(Direction.WEST);
		};
	}

	private static BlockState step(Direction rises) {
		return Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, rises);
	}
}
