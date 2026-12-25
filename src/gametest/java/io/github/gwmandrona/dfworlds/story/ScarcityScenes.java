package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.market.Shortage;
import io.github.gwmandrona.dfworlds.market.Ware;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Sets up shortages for the test in the real client. */
public final class ScarcityScenes {
	private ScarcityScenes() {}

	public static void runShort(ServerPlayer player, int town, String ware) {
		if (!StoryModule.livingOf(player.level()).orElseThrow().runShort(town, Ware.valueOf(ware))) throw new AssertionError("Nothing is short");
	}

	/** Has the harvest of this town be a good one, whatever it lacks. */
	public static void plenty(ServerPlayer player, int town) {
		ServerLevel level = player.level();
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		living.catchUp();
		LivingData.of(level).record(List.of(
			LivingGameTest.event(living.story(), 1, Events.RELIEVED, "site_id", town, "ware", "METAL", "cause", "MINE", "how", "mine"),
			LivingGameTest.event(living.story(), 2, Events.PLENTY, "site_id", town, "ware", "FOOD", "seasons", 4)), 0);
		StoryModule.setSource(null);
	}

	/** Stands in the square and looks at the stall. */
	public static void lookAtSquare(ServerPlayer player, int town) {
		StoryLevel.PlacedSite place = StoryModule.storyOf(player.level()).orElseThrow().place(town).orElseThrow();
		int ground = StoryModule.storyOf(player.level()).orElseThrow().dry().at(place.centerX(), place.centerZ());
		// Nobody stands in the picture.
		player.level().getEntities(EntityTypeTest.forClass(Villager.class), v -> v.distanceToSqr(place.centerX(), ground + 1, place.centerZ()) < 16)
			.forEach(v -> v.teleportTo(place.centerX() + 6.5, ground + 1.5, place.centerZ() + 0.5));
		player.teleportTo(player.level(), place.centerX() + 0.5, ground + 1.5, place.centerZ() + 0.5, Set.of(), 90, 15, true);
	}

	public static void pack(ServerPlayer player) {
		player.getInventory().clearContent();
		player.addItem(new ItemStack(Items.BREAD, 64));
		player.addItem(new ItemStack(Items.APPLE, 20));
	}

	/** A grown person of this town. */
	public static UUID someone(ServerPlayer player, int town) {
		return player.level().getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && !v.isBaby() && Inhabitants.figureId(v) >= 0 && Inhabitants.homeId(v) == town).stream()
			.findFirst().orElseThrow(() -> new AssertionError("nobody is there")).getUUID();
	}

	public static int left(ServerPlayer player, int town) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		Shortage shortage = living.shortageAt(town).orElseThrow();
		// Loaves are worth five, and apples four.
		return Math.min(4 * 20 + 5 * Math.ceilDiv(shortage.left() - 80, 5), 4 * 20 + 5 * 64);
	}
}
