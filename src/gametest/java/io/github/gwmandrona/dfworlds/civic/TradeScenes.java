package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.trade.Stall;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Visits a trading hall for the test in a real client. */
public final class TradeScenes {
	private TradeScenes() {
	}

	private static Town town(ServerPlayer player) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		return story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> Town.of(level, story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && Traders.hallOf(t) != null).findFirst().orElseThrow();
	}

	private static void move(ServerPlayer player, Vec3 to, float yaw, float pitch) {
		StoryLevel.PlacedPlot hall = Traders.hallOf(town(player));
		float turned = yaw + switch (hall.plot().facing()) {
			case NORTH -> 180;
			case WEST -> 90;
			case EAST -> -90;
			default -> 0;
		};
		BlockPos at = hall.at((int) to.x, (int) to.y, (int) to.z);
		player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), turned, pitch, true);
	}

	/** Before the door, on the ground. */
	public static void arrive(ServerPlayer player) {
		move(player, new Vec3(0, 1, 22), 180, -10);
	}

	/** Inside, with a view of the whole room. */
	public static void enter(ServerPlayer player) {
		move(player, new Vec3(0, 1, 11), 180, 0);
	}

	public static int traders(ServerPlayer player) {
		return people(player).size();
	}

	private static List<Villager> people(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Villager.class, new AABB(Traders.hallOf(town(player)).at(0, 1, 0)).inflate(24), v -> Traders.isTrader(v) || Bankers.isBanker(v));
	}

	/** Steps up to the counter of this stall. */
	public static void visit(ServerPlayer player, Stall stall) {
		int[] at = io.github.gwmandrona.dfworlds.building.TradeFloor.trader(stall);
		move(player, new Vec3(at[0] < 0 ? -4 : 4, 1, at[1]), at[0] < 0 ? 90 : -90, 5);
	}

	public static void visitBoard(ServerPlayer player) {
		move(player, new Vec3(-3, 1, -6), 180, 0);
	}

	public static void talk(ServerPlayer player, Stall stall) {
		Villager trader = people(player).stream().filter(v -> v.getName().getString().equals(stall.trader())).findFirst().orElseThrow();
		Traders.approach(player, trader);
	}

	/** Uses the first sign as a player would. */
	public static boolean readBoard(ServerPlayer player) {
		BlockPos sign = Traders.signsOf(Traders.hallOf(town(player))).getFirst();
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(sign), net.minecraft.core.Direction.UP, sign, false);
		return player.gameMode.useItemOn(player, player.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit) == InteractionResult.SUCCESS
			|| net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, hit) == InteractionResult.SUCCESS;
	}

	/** Things that an adventurer comes home with. */
	public static void fillPack(ServerPlayer player) {
		player.getInventory().clearContent();
		for (ItemStack stack : List.of(new ItemStack(Items.IRON_INGOT, 23), new ItemStack(Items.WHEAT, 64), new ItemStack(Items.ROTTEN_FLESH, 31), new ItemStack(Items.BONE, 18),
			new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.IRON_SWORD), new ItemStack(Items.BREAD, 9), new ItemStack(Items.COAL, 40), new ItemStack(Items.DIAMOND, 3),
			new ItemStack(Items.STRING, 14), new ItemStack(Items.LEATHER, 6))) {
			player.addItem(stack);
		}
		for (Tier tier : List.of(Tier.FINE, Tier.RARE, Tier.STORIED)) {
			player.addItem(Loot.stack(player.level(), player.blockPosition(), io.github.gwmandrona.dfworlds.loot.Finder.of(tier, new java.util.Random(4)), new java.util.Random(4)));
		}
	}
}
