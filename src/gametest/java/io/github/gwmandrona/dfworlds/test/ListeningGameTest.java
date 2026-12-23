package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Checks that people stand still while a player talks with them, on a real server. */
public class ListeningGameTest {
	private static final int FLOOR = 40;

	private static HistoricalFigure person(int id) {
		return new HistoricalFigure(id, "urist lancerock", "HUMAN", "MALE", HistoricalFigure.MALE, 50, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", id, 100)), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	/** Above the other tests, with room to walk and nothing else around. */
	private static Villager stage(GameTestHelper helper, ServerPlayer player, int id) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 5; z++) {
				helper.setBlock(x, FLOOR, z, Blocks.STONE);
			}
		}
		CreatureGameTest.keepRunning(helper, 24);
		Vec3 spot = helper.absoluteVec(new Vec3(4.5, FLOOR + 1, 2.5));
		player.teleportTo(spot.x, spot.y, spot.z);
		return (Villager) NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(6, FLOOR + 1, 2)), person(id));
	}

	/** Sends them off to the far end, again and again, as a villager's routine does. */
	private static void urge(GameTestHelper helper, Villager villager, int from, int to) {
		BlockPos goal = helper.absolutePos(new BlockPos(22, FLOOR + 1, 2));
		for (int tick = from; tick < to; tick += 5) {
			helper.runAfterDelay(tick, () -> villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(goal, 0.6F, 1)));
		}
	}

	private static double moved(Villager villager, Vec3 from) {
		return villager.position().subtract(from).horizontalDistance();
	}

	@GameTest(maxTicks = 300)
	public void peopleStandStillUntilTheTalkIsOver(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager villager = stage(helper, player, 8801);
		Vec3[] at = new Vec3[1];
		urge(helper, villager, 10, 220);
		// They are already on their way.
		helper.runAfterDelay(25, () -> {
			helper.assertTrue(moved(villager, helper.absoluteVec(new Vec3(6.5, FLOOR + 1, 2.5))) > 0.3, "They never set off, so this proves nothing");
			Listening.begin(player, villager, true);
		});
		helper.runAfterDelay(35, () -> at[0] = villager.position());
		helper.runAfterDelay(120, () -> {
			helper.assertTrue(moved(villager, at[0]) < 0.1, "They wandered off by " + moved(villager, at[0]));
			double toPlayer = Math.toDegrees(Math.atan2(player.getZ() - villager.getZ(), player.getX() - villager.getX())) - 90;
			helper.assertTrue(Math.abs(Mth.wrapDegrees(toPlayer - villager.getYHeadRot())) < 20, "They look away");
			Listening.end(player);
		});
		helper.runAfterDelay(200, () -> {
			helper.assertTrue(moved(villager, at[0]) > 3, "They did not go on with their day");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void anAttackEndsTheWaiting(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager villager = stage(helper, player, 8802);
		Vec3[] at = new Vec3[1];
		Listening.begin(player, villager, true);
		urge(helper, villager, 10, 60);
		helper.runAfterDelay(15, () -> at[0] = villager.position());
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(moved(villager, at[0]) < 0.1, "They wandered off");
			villager.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
		});
		helper.runAfterDelay(120, () -> {
			helper.assertTrue(moved(villager, at[0]) > 2, "They stood there and took it");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void companionsStandStillToo(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager villager = stage(helper, player, 8803);
		Standing.change(player, 8803, Fellowship.TRUSTED);
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, villager, person(8803), false), "answer");
		// Far enough to be followed, close enough to talk.
		Vec3 away = helper.absoluteVec(new Vec3(13.5, FLOOR + 1, 2.5));
		Vec3[] at = new Vec3[1];
		helper.runAfterDelay(10, () -> {
			Listening.begin(player, villager, true);
			player.teleportTo(away.x, away.y, away.z);
		});
		helper.runAfterDelay(20, () -> at[0] = villager.position());
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(player.distanceTo(villager) < Listening.TALKING_DISTANCE && moved(villager, at[0]) < 0.1, "The companion did not stand still");
			Listening.end(player);
		});
		helper.runAfterDelay(160, () -> {
			helper.assertTrue(moved(villager, at[0]) > 1, "The companion did not follow afterwards");
			helper.succeed();
		});
	}
}
