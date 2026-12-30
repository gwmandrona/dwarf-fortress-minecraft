package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jspecify.annotations.Nullable;

/** What pirates bury on shores where nobody lives, and the maps that lead there. */
final class Treasures {
	private static final int NEAREST = 350, FARTHEST = 3200, TRIES = 5000, LONELY = 220;
	private static final int DEPTH = 3, IN_SIGHT = 56;

	private Treasures() {}

	/** A lonely beach, on an island if there is one. Null if there is none near here. Takes a while. */
	static int @Nullable [] hideout(Ports ports, int fromX, int fromZ, long seed) {
		DfTerrain land = ports.terrain();
		Random dice = new Random(seed);
		int[] best = null;
		int most = 2, bounds[] = ports.bounds();
		for (int i = 0; i < TRIES && most < 8; i++) {
			double turn = dice.nextDouble() * Math.PI * 2, away = NEAREST + dice.nextDouble() * (FARTHEST - NEAREST);
			int x = fromX + (int) (away * Math.cos(turn)), z = fromZ + (int) (away * Math.sin(turn));
			if (x < bounds[0] + 100 || z < bounds[1] + 100 || x > bounds[2] - 100 || z > bounds[3] - 100) continue;
			Column here = land.column(x, z);
			if (here.isWater() || here.groundY() < 63 || here.groundY() > 72 || here.feature() != Column.Feature.BEACH && here.feature() != Column.Feature.LAND) continue;
			int sea = 0;
			for (int way = 0; way < 8; way++) if (land.column(x + (int) (130 * Math.cos(way * Math.PI / 4)), z + (int) (130 * Math.sin(way * Math.PI / 4))).feature() == Column.Feature.OCEAN) sea++;
			if (sea <= most || ports.farFromPeople(x, z) < LONELY) continue;
			most = sea;
			best = new int[] {x, z};
		}
		return best;
	}

	/** A map with a red cross. The chest is there from now on. */
	static ItemStack map(ServerLevel level, int x, int z, String captain) {
		SeaData data = SeaData.of(level);
		data.treasure.add(new SeaData.Treasure(x, z, captain, level.getRandom().nextLong()));
		data.setDirty();
		ItemStack map = MapItem.create(level, x, z, (byte) 2, true, true);
		MapItem.renderBiomePreviewMap(level, map);
		MapItemSavedData.addTargetDecoration(map, new BlockPos(x, 64, z), "+", MapDecorationTypes.RED_X);
		map.set(DataComponents.ITEM_NAME, Component.literal("Treasure map of " + captain));
		return map;
	}

	/** Buries what somebody is about to find. */
	static void tick(ServerLevel level) {
		SeaData data = SeaData.of(level);
		for (SeaData.Treasure treasure : List.copyOf(data.treasure)) {
			for (ServerPlayer player : level.players()) {
				BlockPos at = new BlockPos(treasure.x(), 64, treasure.z());
				if (Math.hypot(player.getX() - at.getX(), player.getZ() - at.getZ()) > IN_SIGHT || !level.isPositionEntityTicking(at)) continue;
				bury(level, player, treasure);
				data.treasure.remove(treasure);
				data.setDirty();
				break;
			}
		}
	}

	private static void bury(ServerLevel level, ServerPlayer finder, SeaData.Treasure treasure) {
		int x = treasure.x(), z = treasure.z();
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).below(), chest = ground.below(DEPTH);
		for (int[] arm : new int[][] {{0, 0}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}, {2, 2}, {-2, -2}, {2, -2}, {-2, 2}}) {
			BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ground.offset(arm[0], 0, arm[1])).below();
			if (Math.abs(spot.getY() - ground.getY()) <= 2) level.setBlock(spot, Blocks.RED_SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		for (BlockPos pos : BlockPos.betweenClosed(chest.offset(-1, -1, -1), chest.offset(1, 1, 1))) if (level.getBlockState(pos).isAir() || level.getBlockState(pos).liquid()) level.setBlock(pos, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
		level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
		if (!(level.getBlockEntity(chest) instanceof Container box)) return;
		Random dice = new Random(treasure.seed());
		int slot = 0;
		for (ItemStack coins : Money.stacks(Coins.silver(140 + dice.nextInt(160)), treasure.captain())) box.setItem(slot += 2, coins);
		box.setItem(slot += 2, Loot.find(level, finder, chest, Tier.RARE, treasure.captain(), dice));
		box.setItem(slot += 2, Loot.find(level, finder, chest, dice.nextInt(4) == 0 ? Tier.STORIED : Tier.FINE, treasure.captain(), dice));
		box.setItem(slot += 2, new ItemStack(Items.GOLD_INGOT, 3 + dice.nextInt(6)));
		box.setItem(slot += 2, new ItemStack(dice.nextBoolean() ? Items.EMERALD : Items.DIAMOND, 1 + dice.nextInt(3)));
		// So that nobody has to dig up the whole beach.
		BlockPos post = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ground.offset(3, 0, 0));
		level.setBlock(post, Blocks.SPRUCE_FENCE.defaultBlockState(), Block.UPDATE_ALL);
		level.setBlock(post.above(), Blocks.SKELETON_SKULL.defaultBlockState(), Block.UPDATE_ALL);
	}
}
