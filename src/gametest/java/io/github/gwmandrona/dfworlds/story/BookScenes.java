package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.Artifact;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;

/** Sets up what the test in a real client takes pictures of. */
public final class BookScenes {
	/** Goldenwood has a library and a keep, and a necromancer lives in Burningwood. */
	private static final int LIBRARY_TOWN = 6, TOWER = 20;

	private BookScenes() {
	}

	private static StoryLevel story(ServerPlayer player) {
		return StoryModule.storyOf(player.level()).orElseThrow();
	}

	private static StoryLevel.PlacedPlot plot(ServerPlayer player, int site, TownPlan.Use use) {
		return story(player).plotsOf(site).stream().filter(p -> p.plot().use() == use).findFirst().orElseThrow();
	}

	private static void move(ServerPlayer player, BlockPos to, float yaw, float pitch) {
		player.teleportTo(player.level(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), yaw, pitch, true);
	}

	/** In the middle of the library, or right in front of a book. */
	public static void enterLibrary(ServerPlayer player, boolean toRead) {
		StoryLevel.PlacedPlot library = plot(player, LIBRARY_TOWN, TownPlan.Use.LIBRARY);
		if (!toRead) {
			move(player, library.at(3, 1, 2), 105, 8);
			return;
		}
		for (int[] at : Builder.bookcases(library.plot())) {
			BlockPos pos = library.at(at[0], at[1], at[2]);
			if (!(player.level().getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf)) continue;
			for (int slot = 0; slot < 6; slot++) {
				if (shelf.getItem(slot).isEmpty()) continue;
				double z = pos.getZ() + 1 - (slot % 3 + 0.5) / 3, down = pos.getY() - 1 + 1.62 - (pos.getY() + (slot < 3 ? 0.75 : 0.25));
				player.teleportTo(player.level(), pos.getX() + 2.5, pos.getY() - 1, z, Set.of(), 90, (float) Math.toDegrees(Math.atan2(down, 1.5)), true);
				return;
			}
		}
		throw new IllegalStateException("No books");
	}

	public static void enterHall(ServerPlayer player, boolean tower) {
		StoryLevel.PlacedPlot hall = plot(player, tower ? TOWER : LIBRARY_TOWN, tower ? TownPlan.Use.TOWER : TownPlan.Use.HALL);
		int[] at = Builder.lectern(hall.plot()).orElseThrow();
		move(player, hall.at(at[0], at[1], at[2] + 2), 180, 30);
	}

	/** Those who live in the tower may stand in front of the lectern. */
	public static void clearTheWay(ServerPlayer player) {
		player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(8)).forEach(Mob::discard);
	}

	public static void trade(ServerPlayer player) {
		StoryLevel.PlacedPlot library = plot(player, LIBRARY_TOWN, TownPlan.Use.LIBRARY);
		Villager keeper = player.level().getEntities(EntityTypes.VILLAGER, v -> v.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)
			&& v.entityTags().contains(Stores.STAFF_TAG)).stream().findFirst().orElseThrow();
		move(player, library.at(1, 1, 2), 180, 8);
		keeper.setNoAi(true);
		keeper.teleportTo(player.getX(), player.getY(), player.getZ() - 2);
	}

	public static void giveSlab(ServerPlayer player) {
		ServerLevel level = player.level();
		Artifact slab = story(player).world().artifacts().stream().filter(a -> a.itemType().equals("slab")).findFirst().orElseThrow();
		player.setItemInHand(InteractionHand.MAIN_HAND, Relics.create(level, slab, story(player).history()));
	}

	/** On the square of the town, where everyone can see, or far enough away from it. */
	public static void enterSquare(ServerPlayer player, boolean outside) {
		StoryLevel.PlacedSite town = story(player).place(LIBRARY_TOWN).orElseThrow();
		int x = town.centerX() + (outside ? town.plan().radius() + 90 : 0), z = town.centerZ();
		move(player, new BlockPos(x, story(player).dry().at(x, z) + 1, z), 180, 25);
	}
}
