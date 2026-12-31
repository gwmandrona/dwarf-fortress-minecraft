package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Makes food for the tests of other packages, and a kitchen to take pictures of. */
public final class KitchenScenes {
	private static final int UP = 40;

	private static BlockPos room;

	private KitchenScenes() {}

	/** Something that this person loves or hates. */
	public static ItemStack dishFor(ServerLevel level, HistoricalFigure person, boolean loved, int count) {
		Palate palate = Palate.of(person.id(), person.race());
		Ingredient part = Ingredient.ALL.stream().filter(i -> i.fare() == (loved ? palate.loves() : palate.hates())).findFirst().orElseThrow();
		return Cookery.plate(level, Kitchen.improvise(List.of(part, part)), count);
	}

	/** What meets an order of a cook. */
	public static ItemStack ordered(ServerLevel level, Wanted order) {
		if (order.boon() == null) return Cookery.bottle(new Pour(Liquor.CIDER, order.age(), "", "", 0), order.count());
		return Cookery.plate(level, Kitchen.improvise(Ingredient.ALL.stream().filter(i -> i.boon() == order.boon()).limit(1).flatMap(i -> List.of(i, i).stream()).toList()), order.count());
	}

	private static void put(ServerLevel level, int x, int y, int z, Block block) { put(level, x, y, z, block.defaultBlockState()); }

	private static void put(ServerLevel level, int x, int y, int z, BlockState state) { level.setBlockAndUpdate(room.offset(x, y, z), state); }

	/** A kitchen high above the ground: a pot on the fire, casks along the wall, and a laid table. */
	public static void kitchen(ServerPlayer player) {
		ServerLevel level = player.level();
		room = player.blockPosition().above(UP);
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-6, -1, -6), room.offset(6, 5, 6))) {
			int x = pos.getX() - room.getX(), y = pos.getY() - room.getY(), z = pos.getZ() - room.getZ();
			boolean wall = Math.abs(x) == 6 || y == -1 || y == 5 || Math.abs(z) == 6;
			level.setBlockAndUpdate(pos, (!wall ? Blocks.AIR : y == -1 ? Blocks.SPRUCE_PLANKS : y == 5 ? Blocks.DARK_OAK_PLANKS : y < 2 ? Blocks.COBBLESTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState());
		}
		for (int x : new int[] {-5, 5}) for (int z : new int[] {-5, 5}) for (int y = 0; y < 5; y++) put(level, x, y, z, Blocks.SPRUCE_LOG);
		for (int x = -4; x <= 4; x++) put(level, x, 4, -5, Blocks.SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
		for (int x = -4; x <= -2; x++) for (int y = 0; y < (x == -3 ? 2 : 1); y++) put(level, x, y, -5, Cookery.CASK.defaultBlockState().setValue(CaskBlock.FACING, Direction.SOUTH).setValue(CaskBlock.SEALED, x != -2));
		put(level, 0, 0, -5, Blocks.BRICKS);
		put(level, 0, 0, -4, Cookery.POT.defaultBlockState().setValue(PotBlock.LIT, true));
		put(level, 2, 0, -5, Blocks.BARREL);
		put(level, 3, 0, -5, Blocks.CRAFTING_TABLE);
		put(level, 4, 0, -5, Blocks.HAY_BLOCK);
		put(level, 2, 1, -5, Blocks.POTTED_BROWN_MUSHROOM);
		put(level, 4, 1, -5, Blocks.PUMPKIN);
		for (int x = 2; x <= 3; x++) put(level, x, 0, -2, Cookery.TABLE);
		put(level, 0, 4, -1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
		for (int x = -4; x <= 4; x += 4) put(level, x, 3, -3, Blocks.LIGHT);
		put(level, 0, 3, 3, Blocks.LIGHT);
		for (int x = -2; x <= 2; x += 2) put(level, x, 2, -3, Blocks.LIGHT);
		var first = (FeastTableBlockEntity) level.getBlockEntity(room.offset(2, 0, -2));
		var second = (FeastTableBlockEntity) level.getBlockEntity(room.offset(3, 0, -2));
		List<String> dishes = List.of("dwarf.roast", "human.pie", "elf.salad", "human.stew", "elf.dumplings", "human.cake", "dwarf.biscuits", "human.chowder");
		for (int i = 0; i < dishes.size(); i++) (i < 4 ? first : second).serve(player, Cookery.plate(level, Recipe.of(dishes.get(i), Recipe.KNOWN).dish(List.of()), 4));
		first.serve(player, Cookery.bottle(new Pour(Liquor.DWARVEN_WINE, Age.OLD, "", "", 0), 4));
		second.serve(player, Cookery.bottle(new Pour(Liquor.CIDER, Age.MELLOW, "", "", 0), 4));
		player.teleportTo(level, room.getX() + 1.0, room.getY(), room.getZ() + 0.3, Set.of(), 178, 20, true);
		player.getInventory().clearContent();
	}

	/** The table in the middle of the room, and people around it. */
	public static void guests(ServerPlayer player) {
		ServerLevel level = player.level();
		int[][] spots = {{1, -3, 315}, {3, -4, 10}, {5, -2, 90}};
		for (int[] spot : spots) {
			var guest = EntityTypes.VILLAGER.create(level, null, room.offset(spot[0], 0, spot[1]), EntitySpawnReason.EVENT, false, false);
			guest.setNoAi(true);
			guest.setYRot(spot[2]);
			guest.setYHeadRot(spot[2]);
			guest.setYBodyRot(spot[2]);
			level.addFreshEntity(guest);
		}
		player.teleportTo(level, room.getX() + 2.6, room.getY(), room.getZ() + 0.9, Set.of(), 184, 24, true);
	}

	private static PotBlockEntity pot(ServerPlayer player) { return (PotBlockEntity) player.level().getBlockEntity(room.offset(0, 0, -4)); }

	/** A full pack, some recipes, and a cold pot. */
	public static void cook(ServerPlayer player) {
		ServerLevel level = player.level();
		put(level, 0, 0, -4, Cookery.POT);
		player.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() - 1.5, Set.of(), 180, 25, true);
		PlayerSkills.begin(player, Map.of(Skill.COOK, 4));
		for (String key : List.of("dwarf.roast", "dwarf.pie", "human.stew", "human.chowder", "human.cake", "elf.salad")) Cookbook.learn(player, Recipe.of(key, Recipe.KNOWN), "Written in your cookbook");
		Cookbook.learn(player, Recipe.local("One World", 7, "Oakhold", "HUMAN"), "The cook tells you");
		int slot = 0;
		for (String item : List.of("beef", "potato", "carrot", "wheat", "honey_bottle", "egg", "cod", "sweet_berries", "iron_sword", "dfworlds:plump_helmet", "apple", "bread", "brown_mushroom", "allium", "sugar", "torch", "pumpkin", "dfworlds:quarry_bush"))
			player.getInventory().setItem(slot++, Alchemy.stackOf(item).copyWithCount(item.equals("iron_sword") ? 1 : 3 + slot % 9));
		player.getInventory().setItem(slot, new ItemStack(Items.WATER_BUCKET));
		Stove.open(player, pot(player));
	}
}
