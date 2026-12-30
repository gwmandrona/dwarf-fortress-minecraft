package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;

/** Makes things of the mod's metals as a player would. */
public class MetalGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static ServerPlayer smith(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		return CreatureGameTest.survivor(helper, 5.5, 3.5);
	}

	/** Opens a crafting table with these on it, row by row. */
	private static CraftingMenu table(GameTestHelper helper, ServerPlayer player, ItemStack... grid) {
		CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 3))));
		player.containerMenu = menu;
		for (int i = 0; i < grid.length; i++) {
			menu.getSlot(i + 1).set(grid[i]);
		}
		return menu;
	}

	private static ItemStack of(String name) {
		return new ItemStack(Metals.item(name));
	}

	private static ItemStack taken(ServerPlayer player, Item item) {
		var inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			if (inventory.getItem(slot).is(item)) {
				return inventory.removeItemNoUpdate(slot);
			}
		}
		throw new IllegalStateException("The player did not get " + item);
	}

	@GameTest
	public void metalsAreMadeFromOneAnother(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		ItemStack bronze = table(helper, player, new ItemStack(Items.COPPER_INGOT), of("tin_ingot")).getSlot(0).getItem();
		check(bronze.is(Metals.item("bronze_ingot")) && bronze.getCount() == 2, "Copper and tin make " + bronze);
		for (Item flux : List.of(Items.CALCITE, Items.DRIPSTONE_BLOCK)) {
			ItemStack pig = table(helper, player, new ItemStack(Items.IRON_INGOT), new ItemStack(Items.CHARCOAL), new ItemStack(flux)).getSlot(0).getItem();
			check(pig.is(Metals.item("pig_iron")), "Iron, coal and flux make " + pig);
		}
		check(table(helper, player, of("adamantine_strand"), of("adamantine_strand"), of("adamantine_strand")).getSlot(0).getItem().is(Metals.item("adamantine_wafer")), "No wafer");
		check(helper.getLevel().recipeAccess().getRecipes().stream().filter(r -> r.id().identifier().getNamespace().equals("dfworlds")).count() > 40, "Recipes are missing");
		helper.succeed();
	}

	@GameTest
	public void takingGearDecidesHowGoodItIs(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		PlayerSkills.practice(player, Skill.METALSMITH, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
		Item sword = Metals.item("steel_sword");
		int best = 0;
		int before = PlayerSkills.of(player).experience(Skill.METALSMITH);
		for (int i = 0; i < 60; i++) {
			CraftingMenu menu = table(helper, player, ItemStack.EMPTY, of("steel_ingot"), ItemStack.EMPTY, ItemStack.EMPTY, of("steel_ingot"), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.STICK));
			check(menu.getSlot(0).getItem().is(sword), "No sword to take");
			check(Workmanship.of(menu.getSlot(0).getItem()) == null, "The quality shows before it is made");
			// Both ways to take something.
			if (i % 2 == 0) {
				menu.quickMoveStack(player, 0);
			} else {
				ItemStack held = menu.getSlot(0).remove(1);
				menu.getSlot(0).onTake(player, held);
				player.getInventory().add(held);
			}
			ItemStack made = taken(player, sword);
			Quality quality = Workmanship.qualityOf(made);
			check(quality == Quality.ORDINARY ? Workmanship.of(made) == null : Workmanship.of(made).maker().equals(player.getGameProfile().name()), "Nobody made it");
			check(made.getMaxDamage() == quality.durability(new ItemStack(sword).getMaxDamage()), "It does not last as long as it should");
			// The best things may have a trait, too, and that can add damage of its own.
			check(Traits.of(made).grants().size() == (quality == Quality.MASTERWORK || !Traits.of(made).grants().isEmpty() && quality == Quality.EXCEPTIONAL ? 1 : 0), quality + " has " + Traits.of(made));
			Traits.grant(made, Grant.MAKER, List.of());
			player.setItemInHand(InteractionHand.MAIN_HAND, made);
			double[] damage = {0};
			made.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> damage[0] += attribute.is(Attributes.ATTACK_DAMAGE) ? modifier.amount() : 0);
			double[] plain = {0};
			new ItemStack(sword).forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> plain[0] += attribute.is(Attributes.ATTACK_DAMAGE) ? modifier.amount() : 0);
			check(Math.abs(damage[0] - plain[0] - quality.damage()) < 0.001, quality + " does " + (damage[0] - plain[0]) + " more damage");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			best += quality == Quality.MASTERWORK ? 1 : 0;
		}
		int learned = PlayerSkills.of(player).experience(Skill.METALSMITH) - before;
		check(learned == 60 * 30, "60 swords of two bars taught " + learned);
		check(best > 2 && best < 40, best + " of 60 are masterworks");
		helper.succeed();
	}

	@GameTest
	public void shearsFromTheInventoryAreJudgedToo(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		for (int made = 1; made <= 20; made++) {
			player.inventoryMenu.getSlot(2).set(new ItemStack(Items.IRON_INGOT));
			player.inventoryMenu.getSlot(3).set(new ItemStack(Items.IRON_INGOT));
			player.inventoryMenu.quickMoveStack(player, 0);
			ItemStack shears = taken(player, Items.SHEARS);
			check(shears.getMaxDamage() == Workmanship.qualityOf(shears).durability(new ItemStack(Items.SHEARS).getMaxDamage()), "They last for " + shears.getMaxDamage());
			check(PlayerSkills.of(player).experience(Skill.METALSMITH) == made * 30, "Judged more than once");
		}
		helper.succeed();
	}

	@GameTest
	public void nothingIsMadeWithoutRoomForIt(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		for (int slot = 0; slot < 36; slot++) {
			player.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
		}
		CraftingMenu menu = table(helper, player, of("steel_ingot"), ItemStack.EMPTY, ItemStack.EMPTY, of("steel_ingot"), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.STICK));
		menu.quickMoveStack(player, 0);
		check(menu.getSlot(0).getItem().is(Metals.item("steel_sword")) && Workmanship.of(menu.getSlot(0).getItem()) == null, "It was judged before it was made");
		check(PlayerSkills.of(player).experience(Skill.METALSMITH) == 0, "Practice for nothing");
		helper.succeed();
	}

	@GameTest
	public void mendingKeepsTheWorkOfTheWorse(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		Item pick = Metals.item("bronze_pickaxe");
		int plain = new ItemStack(pick).getMaxDamage();
		ItemStack good = Workmanship.mark(new ItemStack(pick), Quality.MASTERWORK, "Urist");
		ItemStack fair = Workmanship.mark(new ItemStack(pick), Quality.WELL_CRAFTED, "Zon");
		good.setDamageValue(good.getMaxDamage() - 1);
		fair.setDamageValue(fair.getMaxDamage() - 1);
		CraftingMenu menu = table(helper, player, good, fair);
		check(menu.getSlot(0).getItem().is(pick), "They cannot be put together");
		menu.quickMoveStack(player, 0);
		ItemStack mended = taken(player, pick);
		check(Workmanship.qualityOf(mended) == Quality.WELL_CRAFTED, "Now it is " + Workmanship.qualityOf(mended));
		check(mended.getMaxDamage() == Quality.WELL_CRAFTED.durability(plain), "It lasts for " + mended.getMaxDamage());
		check(mended.getDamageValue() >= 0 && mended.getDamageValue() < mended.getMaxDamage(), "It is broken");
		helper.succeed();
	}

	@GameTest
	public void netheriteKeepsTheQuality(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 3))));
		player.containerMenu = menu;
		menu.getSlot(0).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
		menu.getSlot(1).set(Workmanship.mark(new ItemStack(Items.DIAMOND_SWORD), Quality.MASTERWORK, "Urist"));
		menu.getSlot(2).set(new ItemStack(Items.NETHERITE_INGOT));
		check(menu.getSlot(3).getItem().is(Items.NETHERITE_SWORD), "No upgrade");
		menu.quickMoveStack(player, 3);
		ItemStack made = taken(player, Items.NETHERITE_SWORD);
		check(Workmanship.qualityOf(made) == Quality.MASTERWORK && made.getMaxDamage() == Quality.MASTERWORK.durability(new ItemStack(Items.NETHERITE_SWORD).getMaxDamage()),
			"It lasts for " + made.getMaxDamage());
		helper.succeed();
	}

	@GameTest
	public void qualityIsSaved(GameTestHelper helper) {
		ItemStack made = Workmanship.mark(of("steel_helmet"), Quality.EXCEPTIONAL, "Urist");
		check(made.getHoverName().getString().equals("Steel Helmet") && made.getStyledHoverName().getString().equals("≡Steel Helmet≡"), "It is called " + made.getStyledHoverName().getString());
		var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
		ItemStack back = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, made).getOrThrow()).getOrThrow();
		check(ItemStack.isSameItemSameComponents(made, back), "Something was lost: " + back);
		helper.succeed();
	}

	@GameTest
	public void everyOreNeedsTheRightPick(GameTestHelper helper) {
		ServerPlayer player = smith(helper);
		dig(helper, player, Metals.TIN_ORE, new ItemStack(Items.WOODEN_PICKAXE), null);
		dig(helper, player, Metals.TIN_ORE, new ItemStack(Items.STONE_PICKAXE), "raw_tin");
		for (Block late : Metals.LATE_ORES) {
			String metal = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(late).getPath().replace("deepslate_", "").replace("_ore", "");
			boolean hard = List.of("platinum", "silver", "bismuth").contains(metal);
			dig(helper, player, late, new ItemStack(hard ? Items.STONE_PICKAXE : Items.WOODEN_PICKAXE), null);
			dig(helper, player, late, new ItemStack(hard ? Items.IRON_PICKAXE : Items.STONE_PICKAXE), "raw_" + metal);
		}
		dig(helper, player, Metals.DEEPSLATE_TIN_ORE, new ItemStack(Items.STONE_PICKAXE), "raw_tin");
		dig(helper, player, Metals.ADAMANTINE_ORE, new ItemStack(Items.IRON_PICKAXE), null);
		dig(helper, player, Metals.ADAMANTINE_ORE, of("bronze_pickaxe"), null);
		dig(helper, player, Metals.ADAMANTINE_ORE, of("steel_pickaxe"), "raw_adamantine");
		check(of("steel_pickaxe").isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "Steel does not dig obsidian");
		check(!of("bronze_pickaxe").isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()), "Bronze digs obsidian");
		helper.succeed();
	}

	private static void dig(GameTestHelper helper, ServerPlayer player, Block ore, ItemStack tool, String drop) {
		BlockPos spot = new BlockPos(3, 1, 3);
		helper.killAllEntitiesOfClass(ItemEntity.class);
		helper.setBlock(spot, ore);
		player.setItemInHand(InteractionHand.MAIN_HAND, tool);
		player.gameMode.destroyBlock(helper.absolutePos(spot));
		List<ItemStack> found = helper.getEntities(EntityTypes.ITEM).stream().map(e -> e.getItem()).toList();
		check(drop == null ? found.isEmpty() : found.size() == 1 && found.getFirst().is(Metals.item(drop)), ore + " with " + tool + " gives " + found);
	}

	@GameTest(maxTicks = 400)
	public void oldLandGetsTheNewOres(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		int[] centre = terrain.centreOf(new Coord(9, 20));
		LevelChunk chunk = level.getChunk(centre[0] >> 4, centre[1] >> 4);
		check(Veins.isDone(chunk), "New land is taken for old land");
		List<DfTerrain.Change> ores = terrain.newOres(chunk.getPos().x(), chunk.getPos().z()).stream()
			.filter(ore -> chunk.getBlockState(at(ore)) == DfChunkGenerator.stateOf(ore.now())).toList();
		check(ores.size() > 5, "Only " + ores.size() + " new ores in a chunk");
		// As it was before the mod had tin, but someone has built into one vein.
		for (DfTerrain.Change ore : ores) {
			level.setBlock(at(ore), DfChunkGenerator.stateOf(ore.before()), Block.UPDATE_CLIENTS);
		}
		level.setBlock(at(ores.getFirst()), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
		level.setBlock(at(ores.getLast()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		Veins.place(level, chunk, ores);
		for (DfTerrain.Change ore : ores.subList(1, ores.size() - 1)) {
			check(chunk.getBlockState(at(ore)) == DfChunkGenerator.stateOf(ore.now()), "No ore at " + at(ore));
		}
		check(chunk.getBlockState(at(ores.getFirst())).is(Blocks.STONE_BRICKS), "A wall turned into ore");
		check(chunk.getBlockState(at(ores.getLast())).isAir(), "A mined vein came back");
		helper.succeed();
	}

	private static BlockPos at(DfTerrain.Change ore) {
		return new BlockPos(ore.x(), ore.y(), ore.z());
	}
}
