package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.property.Holding;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Buys land and houses in a town for the test in a real client. */
public final class PropertyScenes {
	private PropertyScenes() {}

	private static Town town(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return story.places().stream().filter(p -> !p.plan().underground() && p.site().type().equals("town")).flatMap(p -> Town.of(player.level(), story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && t.judge().isPresent()).findFirst().orElseThrow();
	}

	private static void move(ServerPlayer player, int x, int z, float yaw, float pitch, int above) {
		player.level().getChunk(x >> 4, z >> 4);
		BlockPos to = player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		player.teleportTo(player.level(), x + 0.5, to.getY() + above, z + 0.5, Set.of(), yaw, pitch, true);
	}

	public static void arrive(ServerPlayer player) {
		Money.give(player, Coins.silver(1500));
		Town town = town(player);
		move(player, town.place().centerX() + 3, town.place().centerZ(), 0, 0, 0);
	}

	/** Whoever speaks for the town, or null if they are not there yet. */
	public static UUID seller(ServerPlayer player) {
		int id = town(player).judge().orElseThrow().id();
		return player.level().getEntitiesOfClass(Villager.class, new AABB(player.blockPosition()).inflate(120), v -> Inhabitants.figureId(v) == id).stream().findFirst().map(Villager::getUUID).orElse(null);
	}

	private static List<Holding> own(ServerPlayer player) { return PropertyData.of(player.level()).holdings(player.getUUID()); }

	public static int owned(ServerPlayer player) { return own(player).size(); }

	/** In front of what was bought last, with all of it in sight. */
	public static void view(ServerPlayer player) {
		Holding last = own(player).getLast();
		move(player, last.x() - last.reachX() - 8, last.z() + last.reachZ() + 8, -135, 25, 5);
		player.getAbilities().mayfly = true;
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	public static void outline(ServerPlayer player) { Property.outline(player, own(player).getLast(), true); }

	public static void hurry(ServerPlayer player, int steps) { StoryModule.livingOf(player.level()).orElseThrow().growing().hurry(town(player).id(), steps); }

	/** On the floor of the last house, at home. */
	public static void enter(ServerPlayer player) {
		Holding last = own(player).getLast();
		StoryLevel.PlacedPlot house = town(player).story().plotsOf(last.site()).stream().filter(p -> StoryLevel.key(p) == last.house()).findFirst().orElseThrow();
		BlockPos floor = house.at(0, 1, 0);
		player.getAbilities().flying = false;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, Set.of(), 30, 5, true);
		Property.rest(player, floor);
	}
}
