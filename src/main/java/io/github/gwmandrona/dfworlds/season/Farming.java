package io.github.gwmandrona.dfworlds.season;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.levelgen.Heightmap;

/** Fields rest in winter, grow faster in spring and give a little more in autumn. A roof of any kind keeps the seasons out. */
public final class Farming {
	/** Chance in spring that a plant grows twice at once. */
	private static final float SPRING = 0.5F;
	private static final float AUTUMN = 0.25F;

	private Farming() {
	}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer farmer && level.getBlockState(hit.getBlockPos()).is(Blocks.FARMLAND) && player.getItemInHand(hand).getItem() instanceof BlockItem item
				&& isCrop(item.getBlock()) && rests(farmer.level(), hit.getBlockPos().above())) {
				farmer.sendOverlayMessage(Component.literal("The ground is frozen. This will wait for spring, unless you put a roof over it."));
			}
			return InteractionResult.PASS;
		});
	}

	private static boolean isCrop(Block block) {
		return block instanceof CropBlock || block instanceof StemBlock;
	}

	/** Glass is a roof too. */
	private static boolean isOutside(ServerLevel level, BlockPos pos) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1 && Seasons.hasWinter(level.getBiome(pos));
	}

	/** True if nothing grows here before spring. Called by the mixins. */
	public static boolean rests(ServerLevel level, BlockPos pos) {
		return Seasons.is(level, Season.WINTER) && isOutside(level, pos);
	}

	/** True if a plant that has just had its turn should have another. Called by the mixins. */
	public static boolean hurries(ServerLevel level, BlockPos pos, RandomSource random) {
		return Seasons.is(level, Season.SPRING) && random.nextFloat() < SPRING && isOutside(level, pos);
	}

	/** True if this ripe plant gives a little more than usual. */
	public static boolean isRich(ServerLevel level, BlockPos pos) {
		return Seasons.is(level, Season.AUTUMN) && level.getRandom().nextFloat() < AUTUMN && isOutside(level, pos);
	}
}
