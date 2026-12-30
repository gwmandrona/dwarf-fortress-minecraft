package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.ship.Harbor;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Harbors in land from before there were any. */
public class HarborGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}


	@GameTest(environment = "dfworlds-test:harbor_old", maxTicks = 200)
	public void oldLandGetsItsQuayUnlessSomebodyBuiltThere(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Harbor harbor = Harborside.harbors(level).all().getFirst();
		BlockPos quay = new BlockPos(harbor.worldX(-harbor.half() + 2, -3), Harbor.LEVEL, harbor.worldZ(-harbor.half() + 2, -3));
		check(!level.getBlockState(quay).isAir() && !level.getBlockState(quay).is(Blocks.SAND), "New land has no quay, but " + level.getBlockState(quay));
		ChunkPos chunk = ChunkPos.containing(quay);
		for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 58; y < 95; y++) {
			level.setBlock(new BlockPos(chunk.getMinBlockX() + x, y, chunk.getMinBlockZ() + z), (y < Harbor.LEVEL ? Blocks.SAND : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
		}
		BlockPos hut = quay.above();
		level.setBlock(hut, Blocks.CRAFTING_TABLE.defaultBlockState(), Block.UPDATE_CLIENTS);
		Harborside.later(level, chunk);
		check(level.getBlockState(quay).isAir() && level.getBlockState(hut).is(Blocks.CRAFTING_TABLE), "The quay went through somebody's house");
		level.setBlock(hut, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		Harborside.later(level, chunk);
		check(!level.getBlockState(quay).isAir() && !level.getBlockState(quay).is(Blocks.SAND), "The quay was not added: " + level.getBlockState(quay));
		helper.succeed();
	}
}
