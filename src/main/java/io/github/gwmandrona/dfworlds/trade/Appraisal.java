package io.github.gwmandrona.dfworlds.trade;

import io.github.gwmandrona.dfworlds.alchemy.PageItem;
import io.github.gwmandrona.dfworlds.alchemy.Vial;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.hunt.HuntersPage;
import io.github.gwmandrona.dfworlds.kitchen.CooksPage;
import io.github.gwmandrona.dfworlds.kitchen.Pour;
import io.github.gwmandrona.dfworlds.kitchen.Serving;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.rune.Carving;
import io.github.gwmandrona.dfworlds.rune.RubbingItem;
import io.github.gwmandrona.dfworlds.smithing.Arsenal;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.smithing.Chronicle;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** What a trader thinks of a thing. Knows quality, wear, spells and finds, besides what the thing is. */
public final class Appraisal {
	private static final double SPELL = 20, POTION = 25, QUALITY_STEP = 0.2;
	private static final double BREW = 8, TEMPERED = 5, PLAIN_DISH = 1, GOOD_DISH = 2;
	private static final int ARROWS = 8;
	/** What is left of the worth of a thing that is about to break. */
	private static final double RUINED = 0.3;

	/**
	 * @param worth    of one, in copper, or 0 if nobody trades in it
	 * @param isRare   a hall never tires of these, however many it bought today
	 * @param isDear   the player should think twice before selling it
	 * @param refusal  why no trader takes it, or an empty string
	 */
	public record Value(double worth, boolean isRare, boolean isDear, String refusal) {
		static Value refused(String why) {
			return new Value(0, false, false, why);
		}
	}

	private static Worth known;

	private Appraisal() {
	}

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> forget());
	}

	private static synchronized void forget() {
		known = null;
	}

	/** Worked out from the recipes of this world, once. */
	public static synchronized Worth worth(MinecraftServer server) {
		if (known == null) {
			List<String> items = BuiltInRegistries.ITEM.keySet().stream().map(Identifier::toString).toList();
			List<Worth.Recipe> recipes = new ArrayList<>();
			for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
				Worth.Recipe recipe = recipe(holder.value());
				if (recipe != null) {
					recipes.add(recipe);
				}
			}
			Map<String, String> left = new HashMap<>();
			for (Item item : BuiltInRegistries.ITEM) {
				ItemStackTemplate stays = item.getCraftingRemainder();
				if (stays != null) {
					left.put(id(item), id(stays.item().value()));
				}
			}
			known = Worth.of(items, recipes, left);
		}
		return known;
	}

	/** Null for those that change a thing instead of making one, such as dyeing. */
	private static Worth.Recipe recipe(Recipe<?> recipe) {
		if (recipe.isSpecial() || recipe.placementInfo().isImpossibleToPlace() || recipe.display().isEmpty()) {
			return null;
		}
		String result;
		int count = 1;
		SlotDisplay made = recipe.display().getFirst().result();
		if (made instanceof SlotDisplay.ItemStackSlotDisplay stack) {
			result = id(stack.stack().item().value());
			count = stack.stack().count();
		} else if (made instanceof SlotDisplay.ItemSlotDisplay item) {
			result = id(item.item().value());
		} else {
			return null;
		}
		List<Ingredient> kinds = recipe.placementInfo().ingredients();
		List<List<String>> ingredients = new ArrayList<>();
		for (int index : recipe.placementInfo().slotsToIngredientIndex()) {
			if (index >= 0) {
				ingredients.add(kinds.get(index).items().map(item -> id(item.value())).toList());
			}
		}
		return new Worth.Recipe(result, Math.max(1, count), ingredients);
	}

	static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	/** What one of these is worth, without what it holds. */
	public static Value of(ServerLevel level, ItemStack stack) {
		if (stack.isEmpty()) {
			return Value.refused("");
		}
		if (Mint.isCoin(stack)) {
			return Value.refused("This is money.");
		}
		boolean isRelic = StoryModule.isRelic(stack);
		if (isRelic && StoryModule.isWanted(level, stack)) {
			return Value.refused("Somebody is looking for this. Bring it to them.");
		}
		if (!isRelic && (stack.has(DataComponents.CUSTOM_DATA) || stack.is(Items.WRITTEN_BOOK))) {
			return Value.refused("Nobody here would know what to pay for this.");
		}
		if (stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext()
			|| stack.getItem() instanceof BundleItem && BundleItem.getFullnessDisplay(stack) > 0) {
			return Value.refused("Empty it first.");
		}
		Tier tier = isRelic ? Tier.UNIQUE : tierOf(stack);
		double worth = worth(level.getServer()).of(id(stack.getItem()));
		PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
		if (potion != null && potion.hasEffects()) {
			// One potion is enough for a bundle of arrows.
			worth = stack.is(Items.TIPPED_ARROW) ? worth(level.getServer()).of("arrow") + POTION / ARROWS : Math.max(worth, POTION);
		}
		if (stack.is(Items.ENCHANTED_BOOK)) {
			worth = worth(level.getServer()).of("book");
		}
		Vial vial = stack.get(Vial.TYPE);
		if (vial != null) {
			worth = BREW * vial.brew().strength() + (vial.brew().temper().isPresent() ? TEMPERED : 0);
		}
		if (Serving.in(stack).isPresent()) {
			worth = Serving.in(stack).orElseThrow().dish().recipe().isEmpty() ? PLAIN_DISH : GOOD_DISH;
		}
		if (Pour.in(stack).isPresent()) {
			worth = switch (Pour.in(stack).orElseThrow().age()) {
				case YOUNG -> 2;
				case MELLOW -> 4;
				case OLD -> 8;
				case VINTAGE -> 15;
			};
		}
		if (worth <= 0 && tier == null) {
			return Value.refused("Nobody here deals in this.");
		}
		worth *= 1 + QUALITY_STEP * Workmanship.qualityOf(stack).ordinal();
		if (stack.isDamageableItem()) {
			worth *= RUINED + (1 - RUINED) * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
		}
		worth += Arsenal.worth(stack);
		int spells = spells(stack);
		worth += SPELL * spells;
		if (tier != null) {
			worth = Math.max(worth, least(tier));
		}
		return new Value(worth, tier != null, tier != null || spells > 0 || stack.has(Cast.TYPE) || stack.has(Chronicle.TYPE) || stack.has(Carving.TYPE) || stack.has(DataComponents.CUSTOM_NAME) || Workmanship.qualityOf(stack).ordinal() > 1, "");
	}

	private static int spells(ItemStack stack) {
		int all = 0;
		for (var spell : stack.getOrDefault(stack.is(Items.ENCHANTED_BOOK) ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
			// Nobody pays for a curse.
			if (!spell.getKey().is(EnchantmentTags.CURSE)) {
				all += spell.getIntValue();
			}
		}
		return all;
	}

	/** Collectors pay for the find and not for its metal. */
	private static double least(Tier tier) {
		return switch (tier) {
			case FINE -> 180;
			case RARE -> 750;
			case STORIED -> 1500;
			case UNIQUE -> 3000;
		};
	}

	/** Null unless an enemy dropped it, or somebody else found it. Only finds have a color that is not their item's own. */
	static Tier tierOf(ItemStack stack) {
		Rarity rarity = stack.getOrDefault(DataComponents.RARITY, Rarity.COMMON);
		if (stack.getMaxStackSize() > 1 || rarity == stack.getPrototype().getOrDefault(DataComponents.RARITY, Rarity.COMMON)) {
			return null;
		}
		return rarity == Rarity.UNCOMMON ? Tier.FINE : rarity == Rarity.RARE ? Tier.RARE : rarity == Rarity.EPIC && stack.has(DataComponents.LORE) ? Tier.STORIED : null;
	}

	/** What a town may run short of. Null for the rest. */
	static Ware wareOf(ItemStack stack) {
		return Ware.of(id(stack.getItem()), stack.has(DataComponents.FOOD)).orElse(null);
	}

	/** The stall that a thing sold by a player ends up at. */
	static Stall stallOf(ItemStack stack, Value value) {
		if (value.isRare() || spells(stack) > 0 || stack.has(DataComponents.POTION_CONTENTS) || stack.has(Vial.TYPE) || stack.has(PageItem.TYPE) || stack.has(HuntersPage.TYPE) || stack.has(RubbingItem.TYPE) || stack.has(CooksPage.TYPE)) {
			return Stall.RARITIES;
		}
		if (stack.has(DataComponents.FOOD) || Pour.in(stack).isPresent() || wareOf(stack) == Ware.FOOD) {
			return Stall.FOOD;
		}
		if (stack.has(DataComponents.WEAPON) || stack.has(DataComponents.TOOL) || stack.has(DataComponents.EQUIPPABLE) && stack.isDamageableItem()) {
			return Stall.ARMS;
		}
		String item = id(stack.getItem());
		return wareOf(stack) == Ware.METAL || item.contains("ingot") || item.contains("raw_") || item.contains("_ore") || item.endsWith("coal") || item.contains("nugget")
			? Stall.METALS : Stall.MATERIALS;
	}
}
