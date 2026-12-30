package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.building.Shape;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.ship.ShipBlocks;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.block.state.properties.WallSide;

/** Chooses Minecraft's blocks for the {@link Brick}s of a building: which stone, wood and colors a people builds with where it lives. */
public final class Masonry {
	/** A block, and the name that its stairs, slabs, walls and so on begin with. */
	private record Family(String full, String cut) {
		static Family of(String full) { return new Family(full, full); }

		static Family wood(String wood) { return new Family(wood + "_planks", wood); }

		/** For names in the plural, such as stone_bricks and stone_brick_stairs. */
		static Family bricks(String one) { return new Family(one + "s", one); }

		static Family wool(String color) { return new Family(color + "_wool", color + "_wool"); }
	}

	private record Key(Look look, Brick brick) {}

	private static final String[] WARM = {"red", "yellow", "orange", "brown", "green", "blue", "cyan", "purple"};
	private static final String[] FLOWERS = {"poppy", "dandelion", "cornflower", "azure_bluet", "oxeye_daisy", "allium", "red_tulip", "pink_tulip"};
	private static final Map<Key, BlockState> STATES = new ConcurrentHashMap<>();

	private Masonry() {}

	/** @param look its taste is only used to choose among a few materials, so many houses share their blocks */
	public static BlockState state(Look look, Brick brick) {
		Look simple = new Look(look.culture(), look.region(), look.kind(), look.wealth(), look.pick(90, 24));
		return STATES.computeIfAbsent(new Key(simple, brick), key -> make(key.look(), key.brick()));
	}

	private static BlockState block(String id) {
		return BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(id)).orElseThrow(() -> new IllegalStateException("Minecraft has no block " + id)).defaultBlockState();
	}

	private static Direction direction(Side side) {
		return switch (side) {
			case DOWN -> Direction.DOWN;
			case UP -> Direction.UP;
			case NORTH -> Direction.NORTH;
			case SOUTH -> Direction.SOUTH;
			case WEST -> Direction.WEST;
			case EAST -> Direction.EAST;
		};
	}

	// --- Materials ---------------------------------------------------------------------------------------------------

	private static String wood(Look look) {
		if (look.culture() == Culture.GOBLIN) return "dark_oak";
		if (look.culture() == Culture.DWARF) return look.region() == Region.DARK_OAK ? "dark_oak" : "spruce";
		return switch (look.region()) {
			case OAK -> look.culture() == Culture.ELF ? "birch" : look.pick(20, 3) == 0 ? "spruce" : "oak";
			case DARK_OAK -> look.culture() == Culture.ELF ? "oak" : "dark_oak";
			case SPRUCE -> "spruce";
			case BIRCH -> "birch";
			case ACACIA -> "acacia";
			case JUNGLE -> "jungle";
			case MANGROVE -> "mangrove";
			case SAND, BADLANDS -> look.culture() == Culture.ELF ? "acacia" : "spruce";
		};
	}

	private static Family pick(Look look, int salt, Family... ways) { return ways[look.pick(salt, ways.length)]; }

	private static Family family(Look look, Stuff stuff) {
		String wood = wood(look);
		boolean sand = look.region() == Region.SAND, red = look.region() == Region.BADLANDS;
		Family cobble = Family.of("cobblestone"), stone = Family.bricks("stone_brick");
		if (stuff == Stuff.PLANKS) return Family.wood(wood);
		if (stuff == Stuff.CLOTH) return Family.wool(WARM[look.pick(21, WARM.length)]);
		if (stuff == Stuff.GOLD) return Family.of("gold_block");
		return switch (look.culture()) {
			case HUMAN -> switch (stuff) {
				case BASE -> sand ? Family.of("sandstone") : red ? Family.of("red_sandstone") : cobble;
				case STONE -> sand ? new Family("cut_sandstone", "sandstone") : red ? new Family("cut_red_sandstone", "red_sandstone") : stone;
				case TRIM -> sand ? Family.of("smooth_sandstone") : red ? Family.of("smooth_red_sandstone") : Family.of("polished_andesite");
				case PLASTER -> sand ? pick(look, 22, Family.of("smooth_sandstone"), new Family("white_terracotta", "smooth_sandstone"), new Family("packed_mud", "mud_brick"))
					: red ? pick(look, 22, new Family("terracotta", "red_sandstone"), new Family("orange_terracotta", "red_sandstone"), new Family("packed_mud", "mud_brick"))
					: look.region() == Region.ACACIA || look.region() == Region.MANGROVE ? pick(look, 22, new Family("packed_mud", "mud_brick"), Family.bricks("mud_brick"), new Family("white_terracotta", "calcite"))
					: pick(look, 22, Family.of("calcite"), new Family("white_terracotta", "calcite"), new Family("mushroom_stem", "calcite"), new Family("packed_mud", "mud_brick"), Family.of("calcite"));
				case FLOOR -> sand || red ? new Family("smooth_sandstone", "smooth_sandstone") : Family.wood(wood.equals("spruce") ? "oak" : "spruce");
				case ROOF -> sand ? new Family("sandstone", "sandstone") : red ? new Family("red_sandstone", "red_sandstone")
					: look.wealth() == 0 ? pick(look, 23, Family.wood("spruce"), Family.wood("dark_oak"), Family.wood("spruce"))
					: pick(look, 23, Family.wood("dark_oak"), Family.bricks("brick"), Family.bricks("deepslate_tile"), Family.wood("spruce"), Family.bricks("deepslate_tile"));
				case RIDGE -> look.wealth() == 0 ? Family.wood("dark_oak") : pick(look, 23, Family.wood("spruce"), Family.wood("dark_oak"), Family.bricks("polished_blackstone_brick"), Family.wood("dark_oak"), Family.of("polished_andesite"));
				default -> cobble;
			};
			case DWARF -> switch (stuff) {
				case BASE -> Family.of("cobbled_deepslate");
				case STONE -> pick(look, 22, stone, stone, Family.bricks("tuff_brick"));
				case TRIM -> Family.of("polished_deepslate");
				case PLASTER -> pick(look, 22, Family.of("stone"), Family.of("polished_andesite"), Family.of("polished_tuff"));
				case FLOOR -> Family.of("polished_andesite");
				case ROOF -> Family.bricks("deepslate_tile");
				case RIDGE -> Family.bricks("polished_blackstone_brick");
				default -> cobble;
			};
			case ELF -> switch (stuff) {
				case BASE -> Family.of("mossy_cobblestone");
				case STONE -> Family.bricks("mossy_stone_brick");
				case TRIM -> Family.of("calcite");
				case PLASTER -> Family.wood(wood);
				case FLOOR -> Family.wood(wood);
				case ROOF, RIDGE -> Family.wood(wood);
				default -> Family.of("mossy_cobblestone");
			};
			case GOBLIN -> switch (stuff) {
				case BASE -> Family.of("blackstone");
				case STONE -> Family.bricks("polished_blackstone_brick");
				case TRIM -> Family.of("polished_blackstone");
				case PLASTER -> pick(look, 22, Family.bricks("polished_blackstone_brick"), Family.bricks("nether_brick"), Family.bricks("deepslate_brick"));
				case FLOOR -> Family.of("polished_blackstone");
				case ROOF -> Family.bricks("nether_brick");
				case RIDGE -> Family.bricks("red_nether_brick");
				default -> Family.of("blackstone");
			};
		};
	}

	// --- Blocks ------------------------------------------------------------------------------------------------------

	private static BlockState make(Look look, Brick brick) {
		BlockState state = switch (brick.shape()) {
			case FULL -> full(look, brick);
			case STAIR, ARCH -> block(family(look, brick.stuff()).cut() + "_stairs").setValue(BlockStateProperties.HORIZONTAL_FACING, direction(brick.side()))
				.setValue(BlockStateProperties.HALF, brick.shape() == Shape.ARCH ? Half.TOP : Half.BOTTOM)
				.setValue(BlockStateProperties.STAIRS_SHAPE, switch (brick.joints()) {
					case 1 -> StairsShape.INNER_LEFT;
					case 2 -> StairsShape.INNER_RIGHT;
					case 3 -> StairsShape.OUTER_LEFT;
					case 4 -> StairsShape.OUTER_RIGHT;
					default -> StairsShape.STRAIGHT;
				});
			case SLAB, SHELF -> block(family(look, brick.stuff()).cut() + "_slab").setValue(BlockStateProperties.SLAB_TYPE, brick.shape() == Shape.SLAB ? SlabType.BOTTOM : SlabType.TOP);
			case FENCE -> joined(block(brick.stuff() == Stuff.TRIM ? "nether_brick_fence" : wood(look) + "_fence"), brick.joints());
			case WALL -> thin(block(wallOf(family(look, brick.stuff()))), brick.joints());
			case SHUTTER -> hatch(look, brick).setValue(BlockStateProperties.OPEN, true);
			case LID -> hatch(look, brick).setValue(BlockStateProperties.HALF, Half.TOP);
			case BOARD -> hatch(look, brick).setValue(BlockStateProperties.HALF, Half.BOTTOM);
			case DOOR -> block(brick.stuff() == Stuff.IRON_DOOR ? "iron_door" : wood(look) + "_door").setValue(BlockStateProperties.HORIZONTAL_FACING, direction(brick.side().opposite()));
			case GATE -> block(wood(look) + "_fence_gate").setValue(BlockStateProperties.HORIZONTAL_FACING, direction(brick.side()));
			case BUTTON -> block("stone_button").setValue(BlockStateProperties.HORIZONTAL_FACING, direction(brick.side())).setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL);
			case CARPET -> block(WARM[look.pick(21, WARM.length)] + "_carpet");
		};
		return state;
	}

	/** Some stones have no thin walls. */
	private static String wallOf(Family family) {
		String wall = family.cut() + "_wall";
		return switch (family.cut()) {
			case "polished_andesite" -> "andesite_wall";
			case "smooth_sandstone" -> "sandstone_wall";
			case "smooth_red_sandstone" -> "red_sandstone_wall";
			default -> BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(wall)).isPresent() ? wall : "cobblestone_wall";
		};
	}

	private static BlockState hatch(Look look, Brick brick) {
		return block(wood(look) + "_trapdoor").setValue(BlockStateProperties.HORIZONTAL_FACING, direction(brick.side().opposite()));
	}

	private static BlockState joined(BlockState state, int joints) {
		return state.setValue(BlockStateProperties.NORTH, (joints & 1) != 0).setValue(BlockStateProperties.EAST, (joints & 2) != 0)
			.setValue(BlockStateProperties.SOUTH, (joints & 4) != 0).setValue(BlockStateProperties.WEST, (joints & 8) != 0);
	}

	private static BlockState thin(BlockState state, int joints) {
		return state.setValue(BlockStateProperties.NORTH_WALL, side(joints, 1)).setValue(BlockStateProperties.EAST_WALL, side(joints, 2))
			.setValue(BlockStateProperties.SOUTH_WALL, side(joints, 4)).setValue(BlockStateProperties.WEST_WALL, side(joints, 8)).setValue(BlockStateProperties.UP, (joints & 16) != 0);
	}

	private static WallSide side(int joints, int which) { return (joints & which) != 0 ? WallSide.LOW : WallSide.NONE; }

	private static BlockState facing(String id, Side side) { return block(id).setValue(BlockStateProperties.HORIZONTAL_FACING, direction(side)); }

	private static BlockState trunk(String id, Side side) { return block(id).setValue(BlockStateProperties.AXIS, direction(side).getAxis()); }

	private static BlockState full(Look look, Brick brick) {
		String wood = wood(look);
		Side side = brick.side();
		return switch (brick.stuff()) {
			case AIR -> Blocks.AIR.defaultBlockState();
			case BASE, STONE, TRIM, PLASTER, PLANKS, FLOOR, ROOF, RIDGE, CLOTH, GOLD -> block(family(look, brick.stuff()).full());
			case CARVED -> block(switch (look.culture()) {
				case HUMAN -> look.region() == Region.SAND ? "chiseled_sandstone" : look.region() == Region.BADLANDS ? "chiseled_red_sandstone" : "chiseled_stone_bricks";
				case DWARF -> "chiseled_deepslate";
				case ELF -> "chiseled_stone_bricks";
				case GOBLIN -> "chiseled_polished_blackstone";
			});
			case BEAM -> trunk(wood + "_log", side);
			case TIMBER -> trunk("stripped_" + wood + "_log", side);
			case GLASS -> joined(block(look.culture() == Culture.GOBLIN ? "iron_bars" : "glass_pane"), brick.joints());
			case BARS -> joined(block("iron_bars"), brick.joints());
			case COLORS -> block(switch (look.culture()) {
				case HUMAN -> "white_wool";
				case DWARF -> "gray_wool";
				case ELF -> "lime_wool";
				case GOBLIN -> "black_wool";
			});
			case LEAVES -> block(look.culture() == Culture.ELF && wood.equals("birch") && look.pick(24, 3) == 0 ? "azalea_leaves" : wood + "_leaves").setValue(BlockStateProperties.PERSISTENT, true);
			case BLOSSOM -> block("flowering_azalea_leaves").setValue(BlockStateProperties.PERSISTENT, true);
			case PAVING -> block(look.region() == Region.SAND ? "smooth_sandstone" : look.region() == Region.BADLANDS ? "red_sandstone" : look.wealth() > 1 ? "cobblestone" : "dirt_path");
			case TURF -> block(look.region() == Region.SAND ? "sand" : look.region() == Region.BADLANDS ? "red_sand" : "grass_block");
			case EARTH -> block("dirt");
			case RUBBLE -> block(look.culture() == Culture.GOBLIN ? "blackstone" : look.region() == Region.SAND ? "sandstone" : look.region() == Region.BADLANDS ? "red_sandstone"
				: look.culture() == Culture.ELF ? "coarse_dirt" : look.culture() == Culture.DWARF ? "cobbled_deepslate" : "cobblestone");
			case SCORCHED -> block("basalt");
			case OVERGROWN -> block(look.culture() == Culture.GOBLIN ? "cracked_polished_blackstone_bricks" : look.region().isDry() ? family(look, Stuff.BASE).full()
				: look.culture() == Culture.ELF ? "moss_block" : look.pick(25, 2) == 0 ? "mossy_stone_bricks" : "mossy_cobblestone");
			case GLOW -> block("shroomlight");
			case BED -> block(WARM[look.pick(21, WARM.length)] + "_bed").setValue(BedBlock.FACING, direction(side));
			case TABLE -> block("crafting_table");
			case FURNACE -> facing("furnace", side);
			case HEARTH -> facing("furnace", side).setValue(BlockStateProperties.LIT, true);
			case SMOKER -> facing("smoker", side);
			case FORGE -> facing("blast_furnace", side);
			case ANVIL -> facing("anvil", Side.values()[side.ordinal() < 4 ? side.ordinal() + 2 : side.ordinal() - 2]);
			case GRINDSTONE -> facing("grindstone", side).setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR);
			case SMITHING -> block("smithing_table");
			case SAW -> facing("stonecutter", side);
			case LOOM -> facing("loom", side);
			case MAPS -> block("cartography_table");
			case FLETCHING -> block("fletching_table");
			case COMPOST -> block("composter").setValue(BlockStateProperties.LEVEL_COMPOSTER, 4);
			case CAULDRON -> block("water_cauldron").setValue(BlockStateProperties.LEVEL_CAULDRON, 3);
			case BARREL -> block("barrel").setValue(BlockStateProperties.FACING, side == Side.SOUTH ? Direction.UP : direction(side));
			case STILL -> block("brewing_stand");
			case SHELF -> block("bookshelf");
			case BOOKCASE -> facing("chiseled_bookshelf", side);
			case LECTERN -> facing("lectern", side);
			case ALTAR -> block("chiseled_quartz_block");
			case GRAVE -> block("smooth_stone");
			case POT -> facing("decorated_pot", side);
			case PLANT -> block(look.region().isDry() ? "potted_cactus" : "potted_" + FLOWERS[look.pick(26, FLOWERS.length)]);
			case HAY -> trunk("hay_block", side);
			case CAKE -> block("cake");
			case BELL -> facing("bell", side).setValue(BlockStateProperties.BELL_ATTACHMENT, BellAttachType.CEILING);
			case LANTERN -> block("lantern").setValue(BlockStateProperties.HANGING, side == Side.UP);
			case SOUL_LANTERN -> block("soul_lantern").setValue(BlockStateProperties.HANGING, side == Side.UP);
			case CHAIN -> trunk("iron_chain", side);
			case CANDLE -> block("candle").setValue(CandleBlock.CANDLES, 1 + look.pick(27, 3)).setValue(CandleBlock.LIT, true);
			case TORCH -> side == Side.UP ? block("torch") : facing("wall_torch", side);
			case CAMPFIRE -> block("campfire");
			case SOUL_FIRE -> block("soul_campfire");
			case LADDER -> facing("ladder", side);
			case COBWEB -> block("cobweb");
			case VINE -> joined(block("vine").setValue(BlockStateProperties.UP, false), switch (side) {
				case NORTH -> 1;
				case EAST -> 2;
				case SOUTH -> 4;
				default -> 8;
			});
			case BANNER -> facing((look.culture() == Culture.GOBLIN ? "black" : WARM[look.pick(28, WARM.length)]) + "_wall_banner", side);
			case SKULL -> side == Side.UP ? block("skeleton_skull") : facing("skeleton_wall_skull", side);
			case BONE -> trunk("bone_block", side);
			case IRON -> block("iron_block");
			case IRON_DOOR -> facing("iron_door", side.opposite());
			case WATER -> block("water");
			case LAVA -> block("lava");
			case FARMLAND -> block("farmland").setValue(BlockStateProperties.MOISTURE, 7);
			case CROP -> {
				BlockState crop = block(new String[] {"wheat", "carrots", "potatoes", "wheat"}[look.pick(29, 4)]);
				yield crop.setValue(BlockStateProperties.AGE_7, 7);
			}
			case FLOWER -> block(FLOWERS[look.pick(26, FLOWERS.length)]);
			case GRASS -> block(look.region().isDry() ? "dead_bush" : "fern");
			case PUMPKIN -> block("pumpkin");
			case SCARECROW -> facing("carved_pumpkin", side);
			case MUD -> block("packed_mud");
			case MUSHROOM -> block("red_mushroom_block");
			case STEM -> block("mushroom_stem");
			case BRONZE -> block("weathered_copper");
			// The palest wood, so that ink can be read on it.
			case NOTICE -> facing("pale_oak_wall_sign", side);
			case HELM -> ShipBlocks.HELM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction(side));
			case BALLISTA -> ShipBlocks.BALLISTA.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction(side));
		};
	}

	/** Where a place of a drawing is in the world. */
	@FunctionalInterface
	public interface Place { BlockPos at(int x, int y, int z); }

	/** Hands out every block of a drawing. Air comes first, and what has two halves last. */
	public static void lay(Look look, Drawing drawing, Place place, Rotation turned, BiConsumer<BlockPos, BlockState> out) {
		drawing.each((x, y, z, brick) -> {
			if (brick.isAir()) out.accept(place.at(x, y, z), Blocks.AIR.defaultBlockState());
		});
		drawing.each((x, y, z, brick) -> {
			if (!brick.isAir()) out.accept(place.at(x, y, z), state(look, brick).rotate(turned));
		});
		drawing.each((x, y, z, brick) -> {
			BlockState state = brick.shape() == Shape.DOOR || brick.stuff() == Stuff.BED ? state(look, brick).rotate(turned) : null;
			if (brick.shape() == Shape.DOOR) out.accept(place.at(x, y + 1, z), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
			if (brick.stuff() == Stuff.BED) out.accept(place.at(x + brick.side().dx(), y, z + brick.side().dz()), state.setValue(BedBlock.PART, BedPart.HEAD));
		});
	}

	/** One block, with the other half of what has two. */
	static void put(Look look, Brick brick, BlockPos pos, BiConsumer<BlockPos, BlockState> out) {
		BlockState state = state(look, brick);
		if (brick.shape() == Shape.DOOR) out.accept(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
		if (brick.stuff() == Stuff.BED) out.accept(pos.relative(direction(brick.side())), state.setValue(BedBlock.PART, BedPart.HEAD));
		out.accept(pos, state);
	}

	/** What a look comes to in a few words, for tests. */
	static Map<Stuff, Block> materials(Look look) {
		Map<Stuff, Block> all = new EnumMap<>(Stuff.class);
		for (Stuff stuff : Stuff.values()) all.put(stuff, state(look, Brick.of(stuff)).getBlock());
		return all;
	}
}
