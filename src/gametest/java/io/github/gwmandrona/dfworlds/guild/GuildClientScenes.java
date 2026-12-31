package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.civic.CivicScenes;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.story.GrowthScenes;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Stands a player before what the client test takes pictures of. */
public final class GuildClientScenes {
	private static BlockPos lock;

	private GuildClientScenes() {}

	/** Which of its towns to look at. */
	private static final Map<Craft, Integer> CHOSEN = new EnumMap<>(Craft.class);

	/** Between the trees of elves there is little to see. */
	private static int town(ServerPlayer player, Craft craft) {
		return GuildScenes.towns(player.level(), craft).stream().sorted(Comparator.comparing(site -> GrowthScenes.state(player.level(), site).startsWith("forest"))).toList().get(CHOSEN.getOrDefault(craft, 0));
	}

	/** Goes to another town, because this one has no room. Says how it was here. */
	public static void next(ServerPlayer player, Craft craft) {
		System.out.println("No house of " + craft + ": " + GrowthScenes.state(player.level(), town(player, craft)));
		CHOSEN.merge(craft, 1, Integer::sum);
		arrive(player, craft);
	}

	private static StoryLevel.PlacedPlot house(ServerPlayer player, Craft craft) { return GuildScenes.house(player.level(), town(player, craft), craft).orElseThrow(); }

	public static void arrive(ServerPlayer player, Craft craft) {
		GrowthScenes.letGuildsBuild(site -> true);
		GuildScenes.put(player, GuildScenes.middle(player.level(), town(player, craft)).above(20), 180, 30);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	public static boolean isReady(ServerPlayer player, Craft craft) { return GuildScenes.build(player.level(), town(player, craft), craft); }

	/** Looks from one point to another. Both are counted from the middle of the house, with the door in the south. */
	private static void look(ServerPlayer player, StoryLevel.PlacedPlot house, int x, int y, int z, int toX, int toY, int toZ) {
		BlockPos from = house.at(x, y, z), to = house.at(toX, toY, toZ);
		double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ(), dy = to.getY() - from.getY() - player.getEyeHeight() + 0.5;
		player.teleportTo(player.level(), from.getX() + 0.5, from.getY(), from.getZ() + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz))), true);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
	}

	public static void lookAtFront(ServerPlayer player, Craft craft) {
		StoryLevel.PlacedPlot house = house(player, craft);
		int far = Math.max(house.plot().width(), house.plot().depth());
		int front = house.plot().depth() / 2;
		for (int[] from : new int[][] {{far * 2 / 5, 7, far * 3 / 5}, {-far * 2 / 5, 7, far * 3 / 5}, {0, 7, far * 3 / 5}, {far / 4, 5, far / 2}, {-far / 4, 5, far / 2}, {far / 3, 12, far / 2}, {-far / 3, 12, far / 2}, {0, 3, 8}, {far / 3, 18, far / 2}}) {
			look(player, house, from[0], from[1], front + from[2], 0, 4, 0);
			if (player.level().noCollision(player.getBoundingBox().inflate(1)) && player.level().clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(house.at(0, 3, front + 1)),
				ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return;
		}
	}

	public static void lookInside(ServerPlayer player, Craft craft) {
		StoryLevel.PlacedPlot house = house(player, craft);
		int x = house.plot().width() > 21 ? 3 : 2, z = house.plot().depth() / 2 - 2;
		look(player, house, x, 1, z, -x, 2, -house.plot().depth() / 2 + 2);
	}

	public static void lookBelow(ServerPlayer player, Craft craft) {
		StoryLevel.PlacedPlot house = house(player, craft);
		look(player, house, 3, -5, house.plot().depth() / 2 - 2, -3, -5, -house.plot().depth() / 2 + 2);
	}

	public static void joinAndTalk(ServerPlayer player, Craft craft) {
		ServerLevel level = player.level();
		StoryLevel.PlacedPlot house = house(player, craft);
		GuildScenes.join(player, town(player, craft), craft, GuildRank.FELLOW);
		Villager keeper = GuildScenes.keeper(level, player.blockPosition(), craft).orElseThrow();
		BlockPos post = GuildScenes.post(house);
		keeper.teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
		look(player, house, 0, 1, -house.plot().depth() / 2 + 6, 0, 2, -house.plot().depth() / 2 + 3);
		CivicScenes.askKeeper(player, keeper, GuildTalk.REPLY + "work");
	}

	/** In three guilds, with something to do. */
	public static void belong(ServerPlayer player) {
		for (Craft craft : Craft.values()) if (craft != Craft.HUNTERS) GuildCommands.join(player, craft, craft == Craft.SMITHS ? GuildRank.WARDEN : GuildRank.FELLOW);
		for (GuildData.Place place : GuildData.of(player).places()) {
			Chapter chapter = GuildModule.chapter(player.level(), place.guild());
			GuildWork.offers(player, chapter, chapter.houses().getFirst()).stream().limit(1).forEach(task -> GuildData.change(player, m -> {
				m.take(task);
				return null;
			}));
		}
		long day = GuildData.today(player.level());
		GuildData.change(player, m -> {
			m.setHeat(town(player, Craft.SMITHS), day, 40);
			return null;
		});
	}

	/** High above a town, where nobody sees them. */
	public static void atLock(ServerPlayer player) {
		ServerLevel level = player.level();
		player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
		BlockPos spot = GuildScenes.middle(level, town(player, Craft.HUNTERS)).above(60);
		for (int x = -1; x <= 1; x++) for (int z = -2; z <= 1; z++) level.setBlockAndUpdate(spot.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
		lock = spot.north();
		level.setBlockAndUpdate(lock, Blocks.CHEST.defaultBlockState());
		Crime.markOwned(level.getBlockEntity(lock), 1);
		GuildScenes.broke(player);
		GuildScenes.put(player, spot, 180, 40);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GuildModule.TOOLS));
		Thievery.begin(player, level.getBlockEntity(lock));
	}

	public static boolean hasLoot(ServerPlayer player) { return GuildScenes.count(player) > 0; }
}
