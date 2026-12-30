package io.github.gwmandrona.dfworlds.smithing;

import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Sets up crucibles, new weapons and alloys for the test in the real client. */
public final class AlloyScenes {
	private static final List<String> WEAPONS = List.of("dagger", "greatsword", "war_hammer", "halberd", "flail");
	private static final int UP = 60;
	private static BlockPos room;

	private AlloyScenes() {}

	private static Alloy trueAlloy(ServerLevel level, Metal metal, Addition first) {
		Ring ring = Melting.ring(level);
		return ring.melt(metal, first, ring.neighbors(first).getFirst());
	}

	private static void build(ServerPlayer player, int number) {
		ServerLevel level = player.level();
		if (number == 0) {
			room = player.blockPosition().above(UP);
		} else {
			room = room.east(24);
		}
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-7, -1, -6), room.offset(7, 6, 7))) {
			int x = pos.getX() - room.getX(), y = pos.getY() - room.getY(), z = pos.getZ() - room.getZ();
			boolean wall = Math.abs(x) == 7 || y == -1 || z == -6 || z == 7;
			level.setBlockAndUpdate(pos, (!wall ? Blocks.AIR : y == -1 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS).defaultBlockState());
		}
		for (int x = -4; x <= 4; x += 4) level.setBlockAndUpdate(room.offset(x, 5, 0), Blocks.LIGHT.defaultBlockState());
		player.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() + 1.5, Set.of(), 180, 0, true);
		player.getInventory().clearContent();
	}

	private static void hang(ServerLevel level, int x, int y, ItemStack stack) {
		ItemFrame frame = new ItemFrame(level, room.offset(x, y, -5), Direction.SOUTH);
		frame.setItem(stack, false);
		level.addFreshEntity(frame);
	}

	private static void stand(ServerLevel level, double x, String metal, String weapon, Alloy alloy) {
		ArmorStand stand = new ArmorStand(level, room.getX() + 0.5 + x, room.getY(), room.getZ() - 2.5);
		stand.setShowArms(true);
		String[] forms = {"helmet", "chestplate", "leggings", "boots"};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < forms.length; i++) stand.setItemSlot(slots[i], made(metal, forms[i], alloy));
		stand.setItemInHand(InteractionHand.MAIN_HAND, made(metal, weapon, alloy));
		level.addFreshEntity(stand);
	}

	private static ItemStack made(String metal, String form, Alloy alloy) {
		ItemStack stack = new ItemStack(Metals.item(metal + "_" + form));
		return alloy == null ? stack : Cast.of(alloy).stamp(stack);
	}

	/** Every new kind of weapon on the wall, and three who wear silver, an alloy of steel, and platinum. */
	public static void armory(ServerPlayer player) {
		build(player, 0);
		ServerLevel level = player.level();
		String[] metals = {"iron", "bronze", "steel"};
		for (int row = 0; row < 3; row++) {
			for (int i = 0; i < WEAPONS.size(); i++) hang(level, i * 2 - 4, 4 - row, new ItemStack(Metals.item(metals[row] + "_" + WEAPONS.get(i))));
		}
		stand(level, -3, "silver", "flail", null);
		stand(level, 0, "steel", "halberd", trueAlloy(level, Metal.STEEL, Addition.COPPER));
		stand(level, 3, "platinum", "greatsword", null);
	}

	/** What alloys look like, on the wall and worn. */
	public static void alloys(ServerPlayer player) {
		build(player, 1);
		ServerLevel level = player.level();
		String[] forms = {"sword", "greatsword", "war_hammer", "halberd", "axe", "flail", "pickaxe"};
		Addition[] soft = Addition.values();
		for (int i = 0; i < forms.length; i++) {
			hang(level, i * 2 - 6, 4, made("steel", forms[i], trueAlloy(level, Metal.STEEL, soft[i])));
			hang(level, i * 2 - 6, 3, made("bronze", forms[i], Melting.ring(level).melt(Metal.BRONZE, soft[i], null)));
		}
		String[] weapons = {"war_hammer", "flail", "dagger", "greatsword"};
		for (int i = 0; i < 4; i++) stand(level, i * 2.5 - 3.75, "steel", weapons[i], trueAlloy(level, Metal.STEEL, soft[i * 2 + 1]));
	}

	/** A smithy with a crucible over lava, and the ores on the wall behind it. */
	public static void smithy(ServerPlayer player) {
		build(player, 2);
		ServerLevel level = player.level();
		List<Block> ores = List.of("zinc", "nickel", "bismuth", "silver", "lead", "platinum").stream().map(metal -> Block.byItem(Metals.item(metal + "_ore"))).toList();
		for (int i = 0; i < ores.size(); i++) {
			level.setBlockAndUpdate(room.offset(i + (i < 3 ? -4 : -1), 2, -5), ores.get(i).defaultBlockState());
			level.setBlockAndUpdate(room.offset(i + (i < 3 ? -4 : -1), 0, -5), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
		}
		level.setBlockAndUpdate(room.offset(0, 0, -4), Blocks.BLAST_FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
		level.setBlockAndUpdate(room.offset(0, 1, -4), Metals.CRUCIBLE.defaultBlockState().setValue(CrucibleBlock.CONTENTS, CrucibleBlock.Contents.MOLTEN));
		level.setBlockAndUpdate(room.offset(-3, 0, -3), Metals.SILVER_BLOCK.defaultBlockState());
		level.setBlockAndUpdate(room.offset(-3, 1, -3), Metals.CRUCIBLE.defaultBlockState());
		level.setBlockAndUpdate(room.offset(3, 0, -3), Metals.PLATINUM_BLOCK.defaultBlockState());
		level.setBlockAndUpdate(room.offset(3, 1, -3), Metals.CRUCIBLE.defaultBlockState().setValue(CrucibleBlock.CONTENTS, CrucibleBlock.Contents.BARS));
		level.setBlockAndUpdate(room.offset(1, 0, -1), Blocks.POLISHED_ANDESITE.defaultBlockState());
		player.teleportTo(level, room.getX() + 1.5, room.getY() + 1, room.getZ() - 0.4, Set.of(), 157, 27, true);
	}

	/** The pack of somebody who works with metals, and who found out a little already. */
	public static void study(ServerPlayer player) {
		ServerLevel level = player.level();
		level.setBlockAndUpdate(room.offset(0, 1, -4), Metals.CRUCIBLE.defaultBlockState());
		player.teleportTo(level, room.getX() + 0.5, room.getY(), room.getZ() - 1.5, Set.of(), 180, 6, true);
		var bags = player.getInventory();
		bags.clearContent();
		Ring ring = Melting.ring(level);
		Addition first = Addition.ZINC, second = ring.neighbors(first).getFirst();
		bags.setItem(0, new ItemStack(Cast.itemOf(Metal.STEEL.bar()), 24));
		bags.setItem(1, new ItemStack(Cast.itemOf(first.bar()), 9));
		bags.setItem(2, new ItemStack(Cast.itemOf(second.bar()), 9));
		int slot = 9;
		for (Addition other : Addition.values()) if (other != first && other != second) bags.setItem(slot++, new ItemStack(Cast.itemOf(other.bar()), 5 + slot));
		bags.setItem(slot++, new ItemStack(Cast.itemOf(Metal.PLATINUM.bar()), 6));
		bags.setItem(slot, new ItemStack(net.minecraft.world.item.Items.BREAD, 12));
		Assay notes = Melting.notes(player);
		notes.observe(ring.melt(Metal.BRONZE, Addition.COPPER, null));
		notes.observe(ring.melt(Metal.IRON, first, null));
		notes.observe(ring.melt(Metal.IRON, second, Addition.LEAD == second ? Addition.TIN : Addition.LEAD));
		Melting.keep(player, notes);
	}

	public static BlockPos crucible() { return room.offset(0, 1, -4); }

	public static void learnAll(ServerPlayer player) {
		Trials.learn(player);
		Assay notes = Melting.notes(player);
		Random random = new Random(4);
		for (int i = 0; i < 14; i++) notes.observe(Arsenal.alloy(Melting.ring(player.level()), Metal.values()[i % 5], random));
		Melting.keep(player, notes);
	}

	/** A weapon with everything: a maker, an alloy, a trait and a past. */
	public static void heirloom(ServerPlayer player) {
		ServerLevel level = player.level();
		var bags = player.getInventory();
		bags.clearContent();
		ItemStack blade = made("steel", "greatsword", trueAlloy(level, Metal.STEEL, Addition.ZINC));
		Workmanship.mark(blade, Quality.MASTERWORK, "Urist McForge");
		Traits.grant(blade, Grant.MAKER, Trait.NIMBLE, 1);
		blade.set(DataComponents.CUSTOM_NAME, Component.literal("Wyrmsplitter the Oath").withStyle(style -> style.withColor(ChatFormatting.AQUA).withItalic(false)));
		Chronicle.invent(blade, "Wyrmsplitter the Oath", new Random(3));
		Chronicle.write(level, player, blade, past -> past.slew(Foe.BEAST, 8, "Smunstu the Red Fang", "Urist McForge", 251));
		bags.setItem(9, blade);
		bags.setItem(10, made("silver", "chestplate", null));
		bags.setItem(11, new ItemStack(Metals.item("platinum_war_hammer")));
		bags.setItem(12, Cast.bars(trueAlloy(level, Metal.STEEL, Addition.TIN), 12));
	}

	/** Before the wall with the weapons, but looking away from it. */
	public static void turn(ServerPlayer player) {
		player.teleportTo(player.level(), room.getX() + 1.5, room.getY(), room.getZ() + 1.5, Set.of(), 15, 0, true);
	}

	/** Puts a weapon into the player's hand, before the wall with the weapons. */
	public static void hold(ServerPlayer player, String item) {
		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Metals.item(item)));
	}
}
