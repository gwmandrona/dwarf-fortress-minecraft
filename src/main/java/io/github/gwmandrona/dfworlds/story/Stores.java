package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
final class Stores {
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
		if (!hoard.isEmpty()) put(chest(level, hoardAt(story, place)), hoard);
	}

	/** Deep in the halls if the place has any, else in its first building. */
	static BlockPos hoardAt(StoryLevel story, StoryLevel.PlacedSite place) {
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		return plots.stream().filter(p -> p.plot().use() != TownPlan.Use.GATE).findFirst().orElse(plots.getFirst()).at(-1, 1, -1);
	}

	private static void shop(ServerLevel level, StoryLevel.PlacedPlot placed, String race, int owner) {
		List<int[]> barrels = Builder.barrels(placed.plot());
		for (int[] at : barrels) {
			BlockPos pos = placed.at(at[0], at[1], at[2]);
			if (!(level.getBlockEntity(pos) instanceof Container barrel)) continue;
			put(barrel, Goods.barrel(placed.plot().use(), race, pos.asLong()));
			// What stands in a shop belongs to the town, so taking it is theft. Buying from the keeper is not.
			Crime.markOwned(level.getBlockEntity(pos), owner);
		}
		if (barrels.isEmpty() || race.equals("GOBLIN")) return;
		if (spawn(level, EntityTypes.VILLAGER, placed.at(0, 1, 1), owner, race) instanceof Villager keeper) {
			// Above the first level, a villager keeps its trade without a workplace of its own.
			keeper.setVillagerData(keeper.getVillagerData().withProfession(level.registryAccess(), trade(placed.plot().use(), race)).withLevel(2));
		}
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
		return level.addFreshEntity(mob) ? mob : null;
	}

	static Container chest(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).is(Blocks.CHEST)) level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
		BlockEntity block = level.getBlockEntity(pos);
		return block instanceof Container container ? container : null;
	}

	private static void put(Container container, List<Goods.Stack> stacks) {
		if (container == null) return;
		for (Goods.Stack goods : stacks) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				if (!container.getItem(slot).isEmpty()) continue;
				container.setItem(slot, item(goods));
				break;
			}
		}
		container.setChanged();
	}

	static ItemStack item(Goods.Stack goods) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(goods.item())), goods.count());
		if (!goods.name().isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal(goods.name()));
		if (!goods.lore().isEmpty()) stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(goods.lore()))));
		return stack;
	}
}
