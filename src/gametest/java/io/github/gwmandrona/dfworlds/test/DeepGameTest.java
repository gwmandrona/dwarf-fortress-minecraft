package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.ForgottenBeasts;
import io.github.gwmandrona.dfworlds.creature.Mummies;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Checks what waits in tombs and caverns. */
public class DeepGameTest {
	@GameTest(maxTicks = 200)
	public void mummiesSleepUntilTheirTombIsRobbed(GameTestHelper helper) {
		prepare(helper);
		// High up, because other tests open chests too.
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 145, z, Blocks.STONE);
			}
		}
		ServerPlayer player = survivor(helper, 6.5, 6.5);
		BlockPos chest = helper.absolutePos(new BlockPos(5, 146, 6));
		player.teleportTo(chest.getX() + 1.5, chest.getY(), chest.getZ() + 0.5);
		Mob mummy = Mummies.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(1, 146, 1)));
		helper.setBlock(5, 146, 6, Blocks.CHEST);
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(Mummies.isAsleep(mummy) && mummy.getTarget() == null, "The mummy did not wait");
			UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
			helper.assertFalse(Mummies.isAsleep(mummy), "The mummy slept through a robbery");
			helper.assertTrue(player.hasEffect(MobEffects.WEAKNESS) && player.hasEffect(MobEffects.UNLUCK), "No curse");
			helper.succeedWhen(() -> helper.assertTrue(mummy.getTarget() == player, "The mummy does not attack"));
		});
	}

	@GameTest
	public void forgottenBeastsComeOnce(GameTestHelper helper) {
		prepare(helper);
		// Far above the other tests, with some ground at the distance where the beast appears.
		BlockPos center = helper.absolutePos(new BlockPos(4, 160, 4));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos pad = center.relative(side, 28);
			for (BlockPos pos : BlockPos.betweenClosed(pad.offset(-8, 0, -8), pad.offset(8, 0, 8))) {
				helper.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}
		}
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		player.teleportTo(center.getX() + 0.5, center.getY() + 1, center.getZ() + 0.5);
		int id = 90_001 + (int) (helper.getLevel().getGameTime() % 1000) * 3;
		List<HistoricalFigure> figures = List.of(new HistoricalFigure(id, "ngalak", "FORGOTTEN_BEAST_7", "DEFAULT", -1, 1, -1, "", false,
			false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY));
		int layer = Math.floorMod(id, 3);
		helper.assertTrue(ForgottenBeasts.next(helper.getLevel(), figures, (layer + 1) % 3, null).isEmpty(), "The beast is in the wrong cavern");
		HistoricalFigure figure = ForgottenBeasts.next(helper.getLevel(), figures, layer, null).orElseThrow();
		Mob beast = ForgottenBeasts.send(player, figure);
		helper.assertTrue(beast != null && beast.distanceTo(player) > 15, "The beast did not come, or came too close");
		helper.assertTrue(ForgottenBeasts.next(helper.getLevel(), figures, layer, null).isEmpty(), "The beast would come twice");
		beast.discard();
		helper.succeed();
	}
}
