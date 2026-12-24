package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.terrain.Spire;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/** Digs down to the underworld and back, and meets those who live there. */
public class UnderworldGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	/** Each test needs one of its own, because an open shaft stays open. */
	private static Spire spire(ServerLevel land, int x, int z) {
		return ExportTerrain.of(land).orElseThrow().terrain().spireNear(x, z, 1000).orElseThrow();
	}

	/** Tests run in any order, and the level is shared. */
	private static void startOver(ServerLevel land, ServerPlayer player) {
		Underworld.of(land).orElseThrow().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(200)).forEach(Mob::discard);
		LivingGameTest.startOverWithoutDeeds(land);
		land.getDataStorage().set(UnderworldData.TYPE, new UnderworldData(List.of(), Map.of(), List.of()));
		player.discard();
		land.getServer().getPlayerList().remove(player);
	}

	private static void put(ServerPlayer player, ServerLevel level, BlockPos pos) {
		player.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0, 0, true);
	}

	@GameTest(maxTicks = 2400, environment = "dfworlds-test:underworld")
	public void diggingTooDeepOpensTheUnderworldUntilItIsSealed(GameTestHelper helper) {
		ServerLevel land = LivingGameTest.export(helper);
		ServerLevel below = Underworld.of(land).orElseThrow();
		Spire spire = spire(land, 700, 700);
		BlockPos root = new BlockPos(spire.x(), Spire.ROOT, spire.z());
		check(land.getBlockState(root).is(Blocks.OBSIDIAN) || land.getBlockState(root).is(Metals.ADAMANTINE_ORE), "There is no spire where one should be");
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getInventory().setItem(0, new ItemStack(Items.NETHERITE_PICKAXE));
		put(player, land, root.above(2));
		UnderworldData data = UnderworldData.of(land);

		// Someone who digs straight down is warned first.
		player.gameMode.destroyBlock(root.above());
		player.gameMode.destroyBlock(root);
		check(data.gates().isEmpty(), "The underworld opened without a pause to think");
		player.gameMode.destroyBlock(root.offset(3, -1, 0));
		int[] step = {0};
		long[] since = {land.getGameTime()};
		BlockPos dug = root.below();
		helper.onEachTick(() -> {
			long waited = land.getGameTime() - since[0];
			switch (step[0]) {
				case 0 -> {
					if (waited < 70) {
						return;
					}
					put(player, land, root);
					player.gameMode.destroyBlock(dug);
					check(data.gates().size() == 1, "The underworld did not open");
					Shaft shaft = data.gates().getFirst().shaft;
					check(!land.getBlockState(dug.below()).isAir(), "The block to stand on is gone");
					check(land.getBlockState(shaft.ladder(-230)).is(Blocks.LADDER) && land.getBlockState(root.atY(-250)).isAir(), "The shaft is not open");
					for (BlockPos pos : BlockPos.betweenClosed(root.offset(-1, -40, -1), root.offset(1, 0, 1))) {
						check(land.getFluidState(pos).isEmpty(), "Lava ran into the shaft at " + pos);
					}
					check(!shaft.isSealed(land), "The shaft is sealed from the start");
					check(below.getBlockState(shaft.ladder(100)).is(Blocks.LADDER), "No ladder leads back up");
					put(player, land, root.atY(-253));
				}
				case 1 -> {
					UnderworldData.Gate gate = data.gates().getFirst();
					if (player.level() != below || gate.lord < 0) {
						check(waited < 400, "The player did not arrive, or history has no demon: " + gate.lord);
						return;
					}
					check(player.hasEffect(MobEffects.SLOW_FALLING), "Nothing softens the fall");
					StoryLevel story = StoryModule.storyOf(land).orElseThrow();
					check(story.world().figure(gate.lord).isAlive() && story.history().site(gate.site).isPresent(), "The demon or the nearest place is unknown");
					check(story.world().events().stream().anyMatch(e -> e.isType(Events.OPENED)), "History did not notice");
					check(below.getBlockEntity(Keep.chest(gate.keep, gate.shaft)) instanceof ChestBlockEntity hoard && !hoard.isEmpty(), "No hoard");
					put(player, below, gate.shaft.ladder(Shaft.MOUTH + 3));
				}
				case 2 -> {
					if (player.level() != land) {
						check(waited < 100, "The ladder does not lead back up");
						return;
					}
					Shaft shaft = data.gates().getFirst().shaft;
					check(player.blockPosition().equals(shaft.ladder(Shaft.RETURN)), "The climber came out at " + player.blockPosition());
					put(player, land, root.above());
					BlockPos.betweenClosed(root.offset(-1, -8, -1), root.offset(1, -8, 1)).forEach(pos -> land.setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState()));
				}
				default -> {
					if (StoryData.of(land).deeds().stream().noneMatch(d -> d.kind() == Deed.Kind.SEALED)) {
						check(waited < 1200, "Nobody noticed that the underworld was sealed");
						return;
					}
					check(data.gates().getFirst().sealed, "The way is not sealed");
					startOver(land, player);
					helper.succeed();
				}
			}
			step[0]++;
			since[0] = land.getGameTime();
		});
	}

	@GameTest(maxTicks = 1600, environment = "dfworlds-test:underworld_demons")
	public void demonsWaitBelowAndClimbOut(GameTestHelper helper) {
		ServerLevel land = LivingGameTest.export(helper);
		ServerLevel below = Underworld.of(land).orElseThrow();
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		Spire spire = spire(land, -700, -700);
		put(player, land, new BlockPos(spire.x() + 40, 100, spire.z()));

		// The people of a town tell of the spires, once.
		StoryLevel exported = StoryModule.storyOf(land).orElseThrow();
		StoryLevel.PlacedSite town = exported.places().stream().min((a, b) -> Double.compare(a.distance(spire.x(), spire.z()), b.distance(spire.x(), spire.z()))).orElseThrow();
		if (town.distance(spire.x(), spire.z()) < 600) {
			check(UnderworldModule.tale(player, exported, town).isPresent(), "Nobody tells of the spires");
			check(UnderworldModule.tale(player, exported, town).isEmpty(), "They tell it twice");
			check(MapMarkers.of(land).of(player.getUUID()).stream().anyMatch(m -> m.name().equals("Deep metal")), "The spire is not on the map");
		}

		check(UnderworldModule.openNear(player), "The spire did not open");
		check(UnderworldData.of(land).gates().size() == 1, "There is no way down");
		UnderworldData.Gate gate = UnderworldData.of(land).gates().getFirst();
		int[] step = {0};
		long[] since = {land.getGameTime()};
		helper.onEachTick(() -> {
			long waited = land.getGameTime() - since[0];
			switch (step[0]) {
				case 0 -> {
					if (gate.lord < 0) {
						check(waited < 400, "History has no demon");
						return;
					}
					BlockPos hall = Keep.stand(gate.keep, gate.shaft);
					for (int x = -3; x <= 3; x++) {
						for (int z = -3; z <= 3; z++) {
							below.setChunkForced((hall.getX() >> 4) + x, (hall.getZ() >> 4) + z, true);
						}
					}
					put(player, below, hall);
					player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
					Hosts.quietFor(player, 0);
				}
				case 1 -> {
					if (!gate.met) {
						check(waited < 200, "The master of the hall did not show itself");
						return;
					}
					Mob lord = below.getEntitiesOfClass(Mob.class, new AABB(gate.keep).inflate(40), m -> NamedCreatures.figureId(m) == gate.lord)
						.stream().findFirst().orElseThrow(() -> new IllegalStateException("The demon is not in its hall"));
					check(lord.isAlive() && lord.hasCustomName(), "The demon has no name");
					lord.hurtServer(below, below.damageSources().playerAttack(player), 100_000);
				}
				case 2 -> {
					if (!gate.beaten) {
						check(waited < 100, "Nobody noticed that the demon died");
						return;
					}
					check(StoryData.of(land).deeds().stream().anyMatch(d -> d.kind() == Deed.Kind.SLEW && d.subjectId() == gate.lord), "History does not know who slew the demon");
				}
				default -> {
					// The ground differs from place to place, so not every try finds room.
					boolean came = Hosts.send(player, land, Fiend.REAVER, 2) > 0;
					if (!came) {
						check(waited < 200, "No demons come");
						return;
					}
					check(below.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(50), m -> m.entityTags().contains(NamedCreatures.FIEND_TAG)
						&& m.getTarget() == player).size() > 0, "The demons do not hunt the player");
					BlockPos hall = Keep.stand(gate.keep, gate.shaft);
					for (int x = -3; x <= 3; x++) {
						for (int z = -3; z <= 3; z++) {
							below.setChunkForced((hall.getX() >> 4) + x, (hall.getZ() >> 4) + z, false);
						}
					}
					startOver(land, player);
					helper.succeed();
				}
			}
			step[0]++;
			since[0] = land.getGameTime();
		});
	}
}
