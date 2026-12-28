package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Sets up smiths and their work for the test in the real client. */
public final class SmithScenes {
	private static final String[] METALS = {"bronze", "steel", "adamantine"};

	private SmithScenes() {}

	/** A wall with every metal on it, and someone wearing it, a few steps north of the player. */
	public static void showRoom(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos middle = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-6, -1, -5), middle.offset(6, 5, 4))) {
			level.setBlockAndUpdate(pos, (pos.getY() == 199 ? Blocks.POLISHED_ANDESITE : pos.getZ() == middle.getZ() - 5 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
		}
		Block[] ores = {Metals.TIN_ORE, Metals.DEEPSLATE_TIN_ORE, Metals.ADAMANTINE_ORE, Metals.BRONZE_BLOCK, Metals.STEEL_BLOCK, Metals.ADAMANTINE_BLOCK};
		for (int i = 0; i < ores.length; i++) level.setBlockAndUpdate(middle.offset(i < 3 ? -6 + i : i + 1, 0, -4), ores[i].defaultBlockState());
		String[] tools = {"sword", "spear", "axe", "pickaxe"};
		for (int m = 0; m < 3; m++) {
			ArmorStand stand = new ArmorStand(level, middle.getX() + (m - 1) * 2 + 0.5, 200, middle.getZ() - 2.5);
			stand.setShowArms(true);
			for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
				String name = slot == EquipmentSlot.HEAD ? "helmet" : slot == EquipmentSlot.CHEST ? "chestplate" : slot == EquipmentSlot.LEGS ? "leggings" : "boots";
				stand.setItemSlot(slot, new ItemStack(Metals.item(METALS[m] + "_" + name)));
			}
			stand.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Metals.item(METALS[m] + "_sword")));
			level.addFreshEntity(stand);
			for (int t = 0; t < tools.length; t++) {
				ItemFrame frame = new ItemFrame(level, middle.offset(t * 2 - 3, 2 + m, -4), Direction.SOUTH);
				frame.setItem(new ItemStack(Metals.item(METALS[m] + "_" + tools[t])), false);
				level.addFreshEntity(frame);
			}
		}
		player.teleportTo(level, middle.getX() + 0.5, 200, middle.getZ() + 2.5, Set.of(), 180, 0, true);
	}

	/** Goods of every quality, and the metals. */
	public static void fillBags(ServerPlayer player) {
		var bags = player.getInventory();
		bags.clearContent();
		int slot = 9;
		for (Quality quality : Quality.values()) bags.setItem(slot++, Workmanship.mark(new ItemStack(Metals.item("steel_sword")), quality, "Urist"));
		for (String item : new String[] {"raw_tin", "tin_ingot", "bronze_ingot", "pig_iron", "steel_ingot", "raw_adamantine", "adamantine_strand", "adamantine_wafer"}) {
			bags.setItem(slot++, new ItemStack(Metals.item(item), 24));
		}
	}

	public static void payFor(ServerPlayer player) {
		player.getInventory().clearContent();
		player.addItem(new ItemStack(Metals.item("bronze_ingot"), 32));
		Money.give(player, Coins.silver(64));
	}

	/** The body of the smith of this town. */
	public static UUID smith(ServerPlayer player, int town) {
		ServerLevel level = player.level();
		int smith = Smiths.smithOf(level, StoryModule.storyOf(level).orElseThrow(), town).orElseThrow().id();
		return level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && Inhabitants.figureId(m) == smith).stream().findFirst()
			.orElseThrow(() -> new AssertionError("the smith is nowhere")).getUUID();
	}

	public static void hurry(ServerLevel level) {
		OrderData.Order order = OrderData.of(level).all().iterator().next();
		OrderData.of(level).change(order, o -> new OrderData.Order(o.player(), o.smith(), o.site(), o.arms(), o.metal(), o.name(), o.quality(), o.year(), 0, o.told()));
	}

	/** A shop, in front of the player. */
	public static UUID weaponsmith(ServerPlayer player) {
		ServerLevel level = player.level();
		Villager keeper = new Villager(EntityTypes.VILLAGER, level);
		keeper.setVillagerData(keeper.getVillagerData().withProfession(BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(VillagerProfession.WEAPONSMITH)).withLevel(3));
		keeper.setVillagerXp(80);
		keeper.setNoAi(true);
		keeper.setPos(player.getX(), player.getY(), player.getZ());
		level.addFreshEntity(keeper);
		return keeper.getUUID();
	}
}
