package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.night.Experiments;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.scar.Mourning;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** Lets night trolls and experiments come in a real level, and has a player deal with them. */
public class NightCreatureGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static MoodGameTest.Scene prepare(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		level.getDataStorage().set(NightData.TYPE, new NightData());
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "hillocks");
		level.getGameRules().set(WorldSettings.NIGHT_CREATURES, true, level.getServer());
		return scene;
	}

	private static void close(MoodGameTest.Scene scene) {
		ServerLevel level = scene.level();
		level.getGameRules().set(WorldSettings.NIGHT_CREATURES, false, level.getServer());
		level.getDataStorage().set(NightData.TYPE, new NightData());
		scene.close();
	}

	private static Mob troll(MoodGameTest.Scene scene) { return scene.living().nights().body(); }

	/** Has a troll come, and waits until it has somebody. */
	private static net.minecraft.gametest.framework.GameTestSequence snatched(GameTestHelper helper, MoodGameTest.Scene scene, Mob[] bodies) {
		return helper.startSequence().thenIdle(40)
			.thenWaitUntil(() -> {
				if (troll(scene) != null) return;
				String told = scene.living().nights().tryOut(scene.player(), "troll");
				helper.assertTrue(told.contains("comes") || told.contains("already"), told);
			})
			.thenWaitUntil(() -> helper.assertTrue(troll(scene) != null, "No troll is here"))
			.thenExecute(() -> {
				bodies[0] = troll(scene);
				check(bodies[0] instanceof Behemoth && MobRoles.of(bodies[0]) == io.github.gwmandrona.dfworlds.creature.Role.BEAST, "It has the body of " + bodies[0]);
			})
			.thenWaitUntil(() -> helper.assertTrue(troll(scene) == bodies[0] && bodies[0].getFirstPassenger() instanceof Mob, "It took nobody"))
			.thenExecute(() -> bodies[1] = (Mob) bodies[0].getFirstPassenger());
	}

	@GameTest(environment = "dfworlds-test:night_trolls", maxTicks = 3000)
	public void aTrollLetsGoOnceItIsHurt(GameTestHelper helper) {
		MoodGameTest.Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		Mob[] bodies = new Mob[2];
		helper.onEachTick(scene::keepQuiet);
		snatched(helper, scene, bodies).thenIdle(25).thenExecute(() -> {
			check(bodies[1].entityTags().contains(MobRoles.HELD_TAG), "Whoever it carries still fights");
			bodies[0].hurtServer(level, level.damageSources().playerAttack(player), 10);
			check(bodies[0].getFirstPassenger() != null, "One blow is enough");
		}).thenIdle(25).thenExecute(() -> bodies[0].hurtServer(level, level.damageSources().playerAttack(player), 30))
			.thenWaitUntil(() -> helper.assertTrue(bodies[0].getFirstPassenger() == null && Money.of(player) == Coins.silver(Prices.TROLL_STOPPED), "It holds on, or nobody is thankful"))
			.thenExecute(() -> {
				check(bodies[1].isAlive() && !bodies[1].entityTags().contains(MobRoles.HELD_TAG) && bodies[1].getVehicle() == null, "They are not free");
				bodies[0].hurtServer(level, level.damageSources().playerAttack(player), 10_000);
				check(StoryData.of(level).isGone(Inhabitants.figureId(bodies[0])), "Nobody wrote down that it is dead");
			}).thenIdle(25).thenExecute(() -> {
				check(troll(scene) == null && Money.of(player) == Coins.silver(Prices.TROLL_STOPPED), "The night goes on");
				close(scene);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:night_lair", maxTicks = 4000)
	public void whoeverIsCarriedOffCanBeBroughtHome(GameTestHelper helper) {
		MoodGameTest.Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		Mob[] bodies = new Mob[2];
		int[] ids = new int[2];
		helper.onEachTick(scene::keepQuiet);
		snatched(helper, scene, bodies).thenExecute(() -> {
			ids[0] = Inhabitants.figureId(bodies[0]);
			ids[1] = Inhabitants.figureId(bodies[1]);
			// Nobody runs after it.
			player.teleportTo(level, bodies[0].getX() + 60, bodies[0].getY() + 40, bodies[0].getZ(), Set.of(), 0, 0, false);
			player.setNoGravity(true);
		}).thenWaitUntil(() -> helper.assertTrue(troll(scene) == null && bodies[0].isRemoved() && bodies[1].isRemoved(), "It does not get away"))
			.thenWaitUntil(() -> helper.assertTrue(scene.living().canGoOn(), "History is busy")).thenExecute(() -> {
				StoryLevel story = scene.living().story();
				HistoricalFigure captive = story.world().figure(ids[1]);
				check(Nightfolk.captorOf(captive) == ids[0] && story.history().homeOf(captive).isEmpty(), "History does not know that they are gone");
				Site lair = story.history().homeOf(story.world().figure(ids[0])).orElseThrow();
				List<HistoricalFigure> there = Inhabitants.peopleOf(story, StoryData.of(level), lair.id());
				check(there.stream().anyMatch(f -> f.id() == ids[0]) && there.stream().anyMatch(f -> f.id() == ids[1]), "They are not in the lair");
				check(new Rumors(story.history(), story.questMaker(), List.of()).about(lair.id()).orElseThrow().words().contains("may still be alive"), "Nobody talks about it");
				NightHunts nights = scene.living().nights();
				HistoricalFigure kin = Mourning.closeTo(story.world(), captive).stream().filter(HistoricalFigure::isAlive).findFirst().orElse(null);
				if (kin != null) {
					check(nights.plea(player, kin).isPresent(), "Their family does not care");
					String said = nights.answer(player, kin, nights.replies(player, kin).getFirst().id());
					check(said.startsWith("You would go there?"), said);
					check(nights.promises(player).size() == 1 && nights.plea(player, kin).isEmpty(), "The promise is not in the journal");
				}
				scene.living().passNow(8);
				if (kin != null) check(Nightfolk.captorOf(scene.living().story().world().figure(ids[1])) == ids[0], "History does not wait for someone who gave their word");
			}).thenExecute(() -> {
				StoryLevel story = scene.living().story();
				if (Nightfolk.captorOf(story.world().figure(ids[1])) < 0) return;
				BlockPos here = new BlockPos(scene.town().centerX() + 2, player.getBlockY() - 40, scene.town().centerZ());
				StoryLevel.PlacedSite lair = story.history().homeOf(story.world().figure(ids[0])).flatMap(s -> story.place(s.id())).orElseThrow();
				Mob captive = Inhabitants.embody(level, story, lair, story.world().figure(ids[1]), here);
				Mob captor = Inhabitants.embody(level, story, lair, story.world().figure(ids[0]), here.offset(6, 0, 0));
				check(captive.isNoAi() && captive.entityTags().contains(MobRoles.HELD_TAG), "They could just walk away");
				// Nothing goes for a player who cannot be hurt.
				player.getAbilities().invulnerable = false;
				check(scene.living().nights().free(player, captive, story.world().figure(ids[1])), "They cannot be freed");
				check(!captive.isNoAi() && captor.getTarget() == player, "The troll slept through it");
				captor.discard();
				HistoricalFigure freed = scene.living().story().world().figure(ids[1]);
				Site home = scene.living().story().history().homeOf(freed).orElseThrow();
				check(Nightfolk.captorOf(freed) < 0, "History still has them in the lair");
				int before = Money.of(player);
				String thanks = scene.living().nights().claim(player, freed, home.id()).orElseThrow();
				check(Money.of(player) >= before + Coins.silver(Prices.CAPTIVE), thanks);
				check(scene.living().nights().claim(player, freed, home.id()).isEmpty() && scene.living().nights().promises(player).isEmpty(), "They give everything they have");
			}).thenExecute(() -> close(scene)).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:night_experiments", maxTicks = 3000)
	public void experimentsComeForWhoeverIsOutNearATower(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		level.getGameRules().set(WorldSettings.NIGHT_CREATURES, true, level.getServer());
		NightHunts nights = StoryModule.livingOf(level).orElseThrow().nights();
		BlockPos middle = WildsScenes.land(level, biome -> true, tile -> nights.experiments().near(tile).isPresent());
		force(level, middle, true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		// Nothing goes for a player who cannot be hurt, so they only feel little of it.
		player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION, 4));
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, middle);
		player.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, Set.of(), 0, 0, true);
		helper.startSequence().thenIdle(40).thenExecute(() -> check(nights.stir(player), "None roam here"))
			.thenIdle(60).thenExecute(() -> check(around(level, player).isEmpty(), "They come without a warning"))
			.thenWaitUntil(() -> helper.assertTrue(!around(level, player).isEmpty(), "Nothing comes"))
			.thenExecute(() -> {
				List<Behemoth> pack = around(level, player);
				check(pack.stream().allMatch(m -> m.getTarget() == player && m.hasCustomName() && m.distanceTo(player) > 10), "They are not after the player");
				pack.forEach(Mob::discard);
				level.getServer().getPlayerList().remove(player);
				level.getGameRules().set(WorldSettings.NIGHT_CREATURES, false, level.getServer());
				force(level, middle, false);
				LivingGameTest.startOverWithoutDeeds(level);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:night_tower", maxTicks = 600)
	public void aTowerIsGuardedByWhatWasMadeInIt(GameTestHelper helper) {
		MoodGameTest.Scene scene = prepare(helper);
		ServerLevel level = scene.level();
		helper.startSequence().thenIdle(5).thenExecute(() -> {
			StoryLevel story = scene.living().story();
			StoryLevel.PlacedSite tower = story.place(Experiments.makersIn(story.history()).keySet().iterator().next()).orElseThrow();
			// The town stands in for the tower, because it is there.
			NightHunts.guard(level, story, tower, story.plotsOf(scene.town().site().id()));
			List<Behemoth> guards = level.getEntitiesOfClass(Behemoth.class, new AABB(scene.player().blockPosition()).inflate(120), b -> b.entityTags().contains(Inhabitants.HOME_TAG + tower.site().id()));
			check(guards.size() == 3 && guards.stream().allMatch(b -> MobRoles.of(b) == io.github.gwmandrona.dfworlds.creature.Role.UNDEAD), guards.size() + " guards");
			guards.forEach(Mob::discard);
			close(scene);
		}).thenSucceed();
	}

	private static List<Behemoth> around(ServerLevel level, ServerPlayer player) { return level.getEntitiesOfClass(Behemoth.class, player.getBoundingBox().inflate(50)); }

	private static void force(ServerLevel level, BlockPos middle, boolean on) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, on);
		}
	}
}
