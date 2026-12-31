package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.dungeon.Spot;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Fills a site's barrels and chests, and staffs its shops. */
public final class Stores {
	/** Marks shopkeepers and guards, who leave when their town falls. */
	public static final String STAFF_TAG = "dfworlds.staff";

	private Stores() {}

	static void fill(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		String race = Goods.peopleOf(story.history(), place.site());
		// Witnesses only care about their own civilization, so everything here has to belong to that, not to the town.
		int owner = Goods.civilizationOf(story.history(), place.site());
		if (place.plan().fate().kind() == SiteFate.Kind.STANDING) {
			for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) shop(level, placed, race, owner);
			boolean civilized = story.history().entity(owner).filter(e -> e.type().equals("civilization")).isPresent();
			if (civilized && !race.equals("GOBLIN") && !story.residents().of(place.site().id()).isEmpty()) {
				BlockPos post = new BlockPos(place.centerX(), 0, place.centerZ() + 8);
				spawn(level, EntityTypes.IRON_GOLEM, post.atY(story.dry().at(post.getX(), post.getZ()) + 1), owner, race);
			}
		}
		List<Goods.Stack> hoard = Goods.hoard(story.history(), place.site());
		if (!hoard.isEmpty()) {
			BlockPos pos = hoardAt(story, place);
			Container chest = chest(level, pos);
			put(chest, hoard);
			addFind(level, pos, chest, new Random(place.site().id() * 7_919L));
		}
		Shelves.fill(level, story, place);
	}

	/** Every hoard holds one thing that is worth the way. */
	private static void addFind(ServerLevel level, BlockPos pos, Container chest, Random random) {
		int luck = random.nextInt(10);
		ItemStack find = Loot.stack(level, pos, Finder.of(luck == 0 ? Tier.STORIED : luck < 4 ? Tier.RARE : Tier.FINE, random), random);
		put(chest, find);
	}

	/** In the last room of a dungeon or deep in the halls if the place has any, else in its first building. */
	static BlockPos hoardAt(StoryLevel story, StoryLevel.PlacedSite place) {
		Optional<BlockPos> below = story.dungeonOf(place.site().id()).map(d -> d.at(d.spots(Spot.Kind.HOARD).getFirst()));
		if (below.isPresent()) return below.get();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		return plots.stream().filter(p -> p.plot().use() != TownPlan.Use.GATE && p.plot().use() != TownPlan.Use.TRADE && p.plot().use() != TownPlan.Use.GUILD).findFirst().orElse(plots.getFirst()).at(-1, 1, -1);
	}

	static void shop(ServerLevel level, StoryLevel.PlacedPlot placed, String race, int owner) {
		List<int[]> barrels = Builder.barrels(placed.plot());
		if (placed.plot().use() == TownPlan.Use.GUILD) {
			Craft craft = placed.plot().look() == null ? null : Craft.of(placed.plot().look().kind());
			for (int[] at : barrels) {
				BlockPos pos = placed.at(at[0], at[1], at[2]);
				if (craft == null || !(level.getBlockEntity(pos) instanceof Container chest)) continue;
				put(chest, Goods.guildChest(craft, pos.asLong()));
				Crime.markOwned(level.getBlockEntity(pos), owner);
			}
			return;
		}
		for (int[] at : barrels) {
			BlockPos pos = placed.at(at[0], at[1], at[2]);
			if (!(level.getBlockEntity(pos) instanceof Container barrel)) continue;
			put(barrel, Goods.barrel(placed.plot().use(), race, pos.asLong()));
			// What stands in a shop belongs to the town, so taking it is theft. Buying from the keeper is not.
			Crime.markOwned(level.getBlockEntity(pos), owner);
		}
		if (barrels.isEmpty() || race.equals("GOBLIN")) return;
		if (spawn(level, EntityTypes.VILLAGER, placed.at(0, 1, 1), owner, race) instanceof Villager keeper) {
			employ(level, keeper, trade(placed.plot().use(), race));
		}
	}

	/** Puts someone to work in a building of a town. */
	static void staff(ServerLevel level, StoryLevel story, StoryLevel.PlacedPlot placed, ResourceKey<VillagerProfession> trade) {
		Site site = placed.place().site();
		if (spawn(level, EntityTypes.VILLAGER, placed.at(0, 1, 1), Goods.civilizationOf(story.history(), site), Goods.peopleOf(story.history(), site)) instanceof Villager keeper) {
			employ(level, keeper, trade);
		}
	}

	/** The goods in the shops belong to whoever holds the town, so stealing from them offends the new rulers. */
	static void handOver(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, int owner) {
		Shelves.handOver(level, story, place, owner);
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			for (int[] at : Builder.barrels(placed.plot())) {
				BlockEntity block = level.getBlockEntity(placed.at(at[0], at[1], at[2]));
				if (block instanceof Container) Crime.markOwned(block, owner);
			}
		}
	}

	/** Gives a villager a trade for good. One without any experience would lose it for want of a workplace. */
	private static void employ(ServerLevel level, Villager villager, ResourceKey<VillagerProfession> trade) {
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), trade));
		villager.setVillagerXp(1);
	}

	/** Lets a named person trade in what they did for a living. */
	static void employ(ServerLevel level, Mob person, HistoricalFigure figure) {
		String trade = Goods.tradeOf(figure);
		if (person instanceof Villager villager && !trade.isEmpty()) {
			employ(level, villager, ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.withDefaultNamespace(trade)));
		}
	}

	/** Gives a named person the trade that history says they have now, if it is another one than before. */
	static void train(ServerLevel level, Villager person, HistoricalFigure figure) {
		String trade = Goods.tradeOf(figure);
		if (trade.isEmpty() && !Families.ELDER.equals(figure.associatedType())) return;
		ResourceKey<VillagerProfession> now = trade.isEmpty() ? VillagerProfession.NONE : ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.withDefaultNamespace(trade));
		if (!person.getVillagerData().profession().is(now)) employ(level, person, now);
	}

	private static ResourceKey<VillagerProfession> trade(TownPlan.Use use, String race) {
		if (use == TownPlan.Use.TAVERN) return VillagerProfession.BUTCHER;
		return switch (race) {
			case "DWARF" -> VillagerProfession.TOOLSMITH;
			case "ELF" -> VillagerProfession.FLETCHER;
			default -> VillagerProfession.SHEPHERD;
		};
	}

	private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos, int civ, String race) {
		T mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) return null;
		MobRoles.joinCivilization(mob, civ, race);
		mob.setPersistenceRequired();
		mob.addTag(STAFF_TAG);
		return level.addFreshEntity(mob) ? mob : null;
	}

	static Container chest(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).is(Blocks.CHEST)) level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		BlockEntity block = level.getBlockEntity(pos);
		return block instanceof Container container ? container : null;
	}

	private static void put(Container container, List<Goods.Stack> stacks) {
		stacks.forEach(goods -> put(container, item(goods)));
	}

	/** Puts something in the first empty slot, if there is one. */
	static void put(Container container, ItemStack stack) {
		for (int slot = 0; container != null && slot < container.getContainerSize(); slot++) {
			if (!container.getItem(slot).isEmpty()) continue;
			container.setItem(slot, stack);
			container.setChanged();
			return;
		}
	}

	static ItemStack item(Goods.Stack goods) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(goods.item())), goods.count());
		if (!goods.name().isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal(goods.name()));
		if (!goods.lore().isEmpty()) stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(goods.lore()))));
		return stack;
	}
}
