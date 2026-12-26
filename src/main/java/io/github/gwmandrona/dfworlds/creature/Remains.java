package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Form.Back;
import io.github.gwmandrona.dfworlds.beast.Form.Wings;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import io.github.gwmandrona.dfworlds.beast.Telling;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** What a forgotten beast or a legendary monster leaves: some of what it was made of, and one piece to show around. */
final class Remains {
	private Remains() {
	}

	static List<ItemStack> of(Mob beast, Form form) {
		Item matter = itemOf(form);
		int amount = 6 + form.size().ordinal() * 2;
		Item trophy = form.stuff() != Stuff.FLESH ? matter : form.horns() > 0 ? Items.BONE : form.wings() == Wings.FEATHERED ? Items.FEATHER
			: form.back() == Back.SHELL ? Items.TURTLE_SCUTE : matter;
		String part = form.horns() > 0 ? "Horn" : form.stuff() != Stuff.FLESH ? "Heart" : form.wings() == Wings.FEATHERED ? "Feather" : form.back() == Back.SHELL ? "Shell" : "Hide";
		return List.of(new ItemStack(matter, amount), trophy(beast, trophy, part, Telling.describe(form)));
	}

	static List<ItemStack> of(Mob beast, Breed breed, int twist) {
		record Left(Item matter, int amount, Item trophy, String part) {}
		Left left = switch (breed) {
			case DRAGON -> new Left(Items.ARMADILLO_SCUTE, 16, Items.DRAGON_BREATH, "Last breath");
			case HYDRA -> new Left(Items.ARMADILLO_SCUTE, 12, Items.TURTLE_SCUTE, "Crest");
			case ROC -> new Left(Items.FEATHER, 24, Items.FEATHER, "Quill");
			case COLOSSUS -> new Left(Metals.item("bronze_ingot"), 24, Metals.BRONZE_BLOCK.asItem(), "Heart");
			case GIANT -> new Left(Items.LEATHER, 10, Items.BONE, "Knucklebone");
			case CYCLOPS -> new Left(Items.LEATHER, 10, Items.ENDER_EYE, "Eye");
			case ETTIN -> new Left(Items.LEATHER, 12, Items.BONE, "Second jawbone");
			case MINOTAUR -> new Left(Items.LEATHER, 8, Items.GOAT_HORN, "Horn");
		};
		return List.of(new ItemStack(left.matter(), left.amount()), trophy(beast, left.trophy(), left.part(), breed.describe(twist)));
	}

	private static ItemStack trophy(Mob beast, Item item, String part, String words) {
		ItemStack trophy = new ItemStack(item);
		trophy.set(DataComponents.CUSTOM_NAME, Component.literal(part + " of " + beast.getName().getString()).withStyle(style -> style.withItalic(false)));
		trophy.set(DataComponents.RARITY, Rarity.EPIC);
		trophy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		trophy.set(DataComponents.LORE, new ItemLore(Stream.of(words.split("(?<=[.!]) ")).map(line -> (Component) Component.literal(line).withStyle(ChatFormatting.GRAY)).toList()));
		return trophy;
	}

	private static Item itemOf(Form form) {
		return switch (form.stuff()) {
			case FLESH -> switch (form.cover()) {
				case FEATHERS -> Items.FEATHER;
				case SCALES -> Items.ARMADILLO_SCUTE;
				default -> Items.LEATHER;
			};
			case METAL -> switch (form.matter()) {
				case "gold", "brass" -> Items.GOLD_INGOT;
				case "copper" -> Items.COPPER_INGOT;
				case "bronze", "steel" -> Metals.item(form.matter() + "_ingot");
				default -> Items.IRON_INGOT;
			};
			case GEM -> switch (form.matter()) {
				case "diamond" -> Items.DIAMOND;
				case "emerald", "jade" -> Items.EMERALD;
				case "sapphire", "turquoise" -> Items.LAPIS_LAZULI;
				case "quartz", "opal" -> Items.QUARTZ;
				default -> Items.AMETHYST_SHARD;
			};
			case COAL -> Items.COAL;
			case AMBER -> Items.RESIN_CLUMP;
			case FILTH -> Items.ROTTEN_FLESH;
			case ASH -> Items.GUNPOWDER;
			case WATER -> Items.PRISMARINE_SHARD;
			case STEAM -> Items.GHAST_TEAR;
			case FLAME -> Items.BLAZE_POWDER;
			case STONE, GLASS, ICE, SNOW, SALT, CORAL, MUD -> blockOf(form).asItem();
		};
	}

	/** The block that is most like what it is made of. Splinters of it fly when the beast is hit. */
	static Block blockOf(Form form) {
		return switch (form.stuff()) {
			case FLESH -> Blocks.NETHER_WART_BLOCK;
			case STONE -> switch (form.matter()) {
				case "granite", "rhyolite" -> Blocks.GRANITE;
				case "basalt", "gabbro" -> Blocks.BASALT;
				case "obsidian" -> Blocks.OBSIDIAN;
				case "marble" -> Blocks.DIORITE;
				case "slate", "gneiss" -> Blocks.COBBLED_DEEPSLATE;
				case "sandstone", "limestone" -> Blocks.SANDSTONE;
				default -> Blocks.COBBLESTONE;
			};
			case METAL -> form.matter().equals("gold") || form.matter().equals("brass") ? Blocks.GOLD_BLOCK : Blocks.IRON_BLOCK;
			case GEM -> Blocks.AMETHYST_BLOCK;
			case GLASS -> Blocks.GLASS;
			case ICE -> Blocks.PACKED_ICE;
			case SNOW -> Blocks.SNOW_BLOCK;
			case SALT -> Blocks.CALCITE;
			case COAL -> Blocks.COAL_BLOCK;
			case AMBER -> Blocks.RESIN_BLOCK;
			case CORAL -> Blocks.BRAIN_CORAL_BLOCK;
			case MUD -> Blocks.MUD;
			case FILTH -> Blocks.SOUL_SOIL;
			case ASH -> Blocks.GRAVEL;
			case WATER -> Blocks.BLUE_ICE;
			case STEAM -> Blocks.SNOW_BLOCK;
			case FLAME -> Blocks.MAGMA_BLOCK;
		};
	}
}
