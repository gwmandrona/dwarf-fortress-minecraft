package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.army.Ranks;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Soldiers;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Campaign;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.ArmyData.Army;
import io.github.gwmandrona.dfworlds.story.ArmyData.Stage;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Marches with armies along a road high above the land. */
public class ArmyGameTest {
	private static final int GROUND = 200, LENGTH = 230, WIDTH = 26;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** @param armies the attackers, and then the defenders if they come out */
	private record Scene(ServerLevel level, ServerPlayer player, int x, int z, ArmyData data, Campaign campaign, List<Army> armies) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }
		Armies all() { return living().armies(); }
		Army army() { return armies.getFirst(); }
		Host host(Army army) { return all().hostOf(army).orElse(null); }
		Host host() { return host(army()); }
		/** An army that got stuck is out of sight for a moment, until it comes on again. */
		boolean isInBattle(Army army) { return host(army) != null && host(army).inBattle; }

		void stand(int along) { player.teleportTo(level, x + along + 0.5, GROUND + 1, z + 5.5, Set.of(), 0, 0, false); }

		void hurt(Mob mob, float amount) {
			mob.setInvulnerableTime(0);
			mob.hurtServer(level, level.damageSources().playerAttack(player), amount);
		}

		ArmyTalk talk(Army army) { return new ArmyTalk(all(), level, living().story(), player, host(army)); }

		AABB road() { return new AABB(new BlockPos(x, GROUND, z)).inflate(LENGTH + 90, 60, 120); }
		List<Mob> bodies() { return level.getEntitiesOfClass(Mob.class, road(), m -> m.isAlive() && m.entityTags().contains(Host.TAG)); }

		Optional<HistoricalEvent> event(String type) { return living().since().stream().filter(e -> e.isType(type)).reduce((a, b) -> b); }

		String told(String type) { return new Teller(living().story().history()).tell(event(type).orElseThrow()).orElseThrow(); }

		void close() {
			bodies().forEach(Mob::discard);
			level.getEntitiesOfClass(ItemEntity.class, road()).forEach(ItemEntity::discard);
			for (int cx = x - 16 >> 4; cx <= x + LENGTH + 16 >> 4; cx++) {
				for (int cz = z - WIDTH >> 4; cz <= z + WIDTH >> 4; cz++) level.setChunkForced(cx, cz, false);
			}
			end(level, player);
		}
	}

	private static void end(ServerLevel level, ServerPlayer player) {
		level.getGameRules().set(HistoryRules.ARMIES, false, level.getServer());
		Soldiers.pledge(java.util.Map.of());
		LivingGameTest.startOver(level);
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getDataStorage().set(ArmyData.TYPE, new ArmyData());
		player.discard();
		level.getServer().getPlayerList().remove(player);
	}

	private static StoryLevel begin(ServerLevel level) {
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getDataStorage().set(ArmyData.TYPE, new ArmyData());
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		level.getGameRules().set(HistoryRules.ARMIES, true, level.getServer());
		return story;
	}

	/** An army of a people that does not attack strangers. */
	private static Campaign muster(ServerLevel level, boolean met) {
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel story = living.story();
		Set<Integer> friendly = story.world().sites().stream().filter(s -> !Goods.peopleOf(story.history(), s).equals("GOBLIN")).map(Site::id).collect(Collectors.toSet());
		Campaign campaign = living.muster(friendly, met).orElseThrow();
		living.armies().all().forEach(living.armies()::remove);
		return campaign;
	}

	/** Armies on a straight road of grass, with a player 30 blocks from its start. */
	private static Scene prepare(GameTestHelper helper, boolean battle) {
		ServerLevel level = LivingGameTest.export(helper);
		StoryLevel story = begin(level);
		int[] start = null;
		int half = Math.min(story.world().width(), story.world().height()) / 2 * 256 - LENGTH - 100;
		for (int x = -half; x < half && start == null; x += 48) {
			for (int z = -half; z < half && start == null; z += 48) {
				int fx = x + LENGTH / 2, fz = z;
				if (story.places().stream().allMatch(p -> p.distance(fx, fz) > p.plan().radius() + LENGTH)) start = new int[] {x, z};
			}
		}
		check(start != null, "No room for a road in the sample");
		int x = start[0], z = start[1];
		for (int cx = x - 16 >> 4; cx <= x + LENGTH + 16 >> 4; cx++) {
			for (int cz = z - WIDTH >> 4; cz <= z + WIDTH >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		for (int dx = -16; dx <= LENGTH + 16; dx++) {
			for (int dz = -WIDTH; dz <= WIDTH; dz++) level.setBlock(new BlockPos(x + dx, GROUND, z + dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		Campaign campaign = muster(level, battle);
		Armies armies = StoryModule.livingOf(level).orElseThrow().armies();
		// The road goes on, but nobody gets that far here.
		Road way = new Road(List.of(new Road.Point(x, z), new Road.Point(x + LENGTH + 800, z)));
		List<Army> sent = armies.setOut(campaign, way, battle ? 90 : -1, 0, battle ? way.length() - 150 : 0);
		sent.forEach(a -> {
			a.stage = Stage.MARCHES;
			a.rested = true;
		});
		Scene scene = new Scene(level, player, x, z, ArmyData.of(level), campaign, sent);
		scene.stand(30);
		return scene;
	}

	@GameTest(environment = "dfworlds-test:armies", maxTicks = 6000)
	public void anArmyMarchesCampsAndTakesPlayersIn(GameTestHelper helper) {
		Scene scene = prepare(helper, false);
		Army army = scene.army();
		double[] begun = new double[2];
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.host() != null, "Nobody comes"))
			.thenExecute(() -> {
				Host host = scene.host();
				check(host.standing().size() == Ranks.bodies(army.size), "Soldiers: " + host.standing().size() + " for " + army.size);
				check(army.orders.general() >= 0 && Inhabitants.figureId(host.leader()) == army.orders.general(), "The captain is nobody: " + army.orders);
				check(StoryData.of(scene.level()).away.contains(army.orders.general()), "The captain is at home, too");
				begun[0] = scene.level().getGameTime();
				begun[1] = army.travelled;
			})
			.thenIdle(400)
			.thenExecute(() -> {
				double speed = (army.travelled - begun[1]) / (scene.level().getGameTime() - begun[0]);
				System.out.println("Army speed: " + speed);
				check(speed > 0.09 && speed < 0.2, "They walk " + speed + " blocks a tick");
				check(scene.host().standing().stream().allMatch(m -> m.distanceTo(scene.host().leader()) < 22), "Some stay behind");
				check(army.known.containsKey(scene.player().getUUID()), "The player did not learn whose army it is");
				check(new Teller(scene.living().story().history()).causeOfWar(army.orders.civ(), army.orders.foe()).contains(" attacked "), "Nobody knows what the war is about");
				check(scene.talk(army).talk(), "They do not talk");
				int before = Standing.of(scene.player(), army.orders.foe());
				scene.talk(army).reply(ArmyTalk.JOIN);
				check(army.sworn.isEmpty(), "They did not ask twice");
				scene.talk(army).reply(ArmyTalk.SWEAR);
				check(army.sworn.containsKey(scene.player().getUUID()), "The oath was not noted");
				check(Standing.of(scene.player(), army.orders.foe()) < before, "The enemy does not mind");
				check(scene.all().promises(scene.player()).size() == 1, "The journal does not know of the oath");
				check(MapMarkers.of(scene.level()).of(scene.player().getUUID()).size() == 1, "The army is not on the map");
				check(Soldiers.isFoe(scene.player(), army.orders.foe()) && Soldiers.isComrade(scene.host().leader(), scene.player()), "Nobody knows whose side the player is on");
				// A stray blow does not turn them against the player.
				Mob soldier = scene.host().standing().getLast();
				scene.hurt(soldier, 1);
				check(!soldier.canAttack(scene.player()), "They are easily offended");
				// Whoever has seen the town can tell the captain about it.
				army.sworn.replaceAll((id, oath) -> new ArmyData.Oath(oath.kills(), true, false));
				scene.talk(army).reply(ArmyTalk.REPORT);
				check(army.edge > Campaign.USUAL_EDGE, "Scouting is good for nothing");
				scene.talk(army).reply(ArmyTalk.REPORT);
				check(army.edge == Ranks.scouted(Campaign.USUAL_EDGE), "The same news counts twice");
				Listening.end(scene.player());
			})
			// Mountains can reach this high.
			.thenExecute(() -> begun[0] = tents(scene))
			.thenExecute(() -> {
				// Halfway is far from here, so the rest begins where they are.
				army.travelled = scene.host().leader().getX() - scene.x();
				army.stage = Stage.CAMPS;
				army.rest = 400;
				scene.all().skip(0);
			})
			.thenWaitUntil(() -> helper.assertTrue(tents(scene) > begun[0], "They have no camp"))
			.thenIdle(200)
			.thenExecute(() -> {
				check(scene.data().tents.stream().anyMatch(t -> t.state().is(BlockTags.CAMPFIRES)) && scene.data().tents.size() > 30, "A poor camp: " + scene.data().tents.size());
				BlockPos fire = scene.data().tents.getFirst().pos();
				check(scene.host().standing().stream().filter(m -> m.blockPosition().closerThan(fire, 9)).count() >= 4, "Nobody rests at the fire");
				var saved = ArmyData.CODEC.encodeStart(JsonOps.INSTANCE, scene.data()).getOrThrow();
				ArmyData again = ArmyData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
				Army loaded = again.armies.getFirst();
				check(again.tents.equals(scene.data().tents) && loaded.orders.equals(army.orders) && loaded.sworn.equals(army.sworn) && loaded.known.equals(army.known)
					&& loaded.edge == army.edge && loaded.stage == army.stage && loaded.way.points().equals(army.way.points()), "The army was not saved");
			})
			.thenWaitUntil(() -> helper.assertTrue(army.isMarching(), "They rest for ever"))
			.thenExecute(() -> scene.stand(1500))
			.thenWaitUntil(() -> helper.assertTrue(scene.data().tents.isEmpty(), "The camp stays for ever"))
			.thenExecute(() -> {
				check(tents(scene) == begun[0], "Something of the camp is left");
				check(scene.host() == null && scene.bodies().isEmpty(), "Bodies stay when nobody is there: " + scene.bodies());
				scene.close();
			}).thenSucceed();
	}

	private static long tents(Scene scene) {
		return BlockPos.betweenClosedStream(new BlockPos(scene.x() - 16, GROUND + 1, scene.z() - WIDTH), new BlockPos(scene.x() + LENGTH, GROUND + 4, scene.z() + WIDTH))
			.filter(pos -> !scene.level().getBlockState(pos).isAir()).count();
	}

	@GameTest(environment = "dfworlds-test:armies_battle", maxTicks = 8000)
	public void twoArmiesFightAndTheVictorsPay(GameTestHelper helper) {
		Scene scene = prepare(helper, true);
		Army attackers = scene.army(), defenders = scene.armies().get(1);
		scene.stand(80);
		int[] before = new int[2];
		Mob[] prey = new Mob[1];
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.host(attackers) != null && scene.host(defenders) != null, "They do not both come"))
			.thenExecute(() -> {
				scene.all().swear(attackers, scene.player());
				before[0] = Standing.of(scene.player(), attackers.orders.civ());
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.isInBattle(attackers) && scene.isInBattle(defenders), "They do not fight: " + attackers.travelled + ", " + defenders.travelled + " " + defenders.stage))
			.thenIdle(60)
			.thenExecute(() -> {
				check(scene.host(attackers).standing().stream().anyMatch(m -> scene.host(defenders).has(m.getTarget())), "The attackers do nothing");
				check(scene.host(defenders).standing().stream().anyMatch(m -> scene.host(attackers).has(m.getTarget())), "The defenders do nothing");
				List<Mob> foes = new ArrayList<>(scene.host(defenders).standing());
				foes.stream().limit(foes.size() - 1).forEach(m -> scene.hurt(m, 10_000));
				check(attackers.sworn.get(scene.player().getUUID()).kills() >= 2, "Nobody counts the player's victories");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.event(Events.BATTLE).isPresent(), "The battle does not end"))
			.thenExecute(() -> {
				check(scene.told(Events.BATTLE).endsWith("and survivor fought beside them."), scene.told(Events.BATTLE));
				check(scene.player().getInventory().countItem(Items.EMERALD) >= Ranks.pay(2, false), "No pay: " + scene.player().getInventory().countItem(Items.EMERALD));
				check(Standing.of(scene.player(), attackers.orders.civ()) > before[0], "No thanks");
				check(!scene.data().armies.contains(defenders) && scene.data().armies.contains(attackers), "The wrong army goes on");
				check(attackers.meeting < 0 && attackers.size == scene.living().campaigns().getFirst().size(), "They do not go on as history says");
				before[1] = (int) attackers.travelled;
				// One of them ran after somebody, to where the land sleeps.
				Mob lost = scene.host(attackers).standing().getLast();
				BlockPos far = lost.blockPosition();
				while (scene.level().isPositionEntityTicking(far)) far = far.north(16);
				check(scene.level().hasChunkAt(far), "The land ends there");
				lost.stopRiding();
				lost.teleportTo(far.getX(), far.getY(), far.getZ());
				// Whom they were after is there too.
				prey[0] = EntityTypes.HUSK.create(scene.level(), EntitySpawnReason.COMMAND);
				prey[0].snapTo(far.getX() + 0.5, far.getY(), far.getZ() - 1.5);
				scene.level().addFreshEntity(prey[0]);
				lost.setTarget(prey[0]);
				check(lost.getTarget() == prey[0], "They do not want to fight");
			})
			.thenWaitUntil(() -> helper.assertTrue(attackers.travelled > before[1] + 8, "They stay on the battlefield"))
			.thenExecute(() -> prey[0].discard())
			.thenExecute(scene::close).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:armies_scattered", maxTicks = 2400)
	public void aPlayerCanScatterAnArmy(GameTestHelper helper) {
		Scene scene = prepare(helper, false);
		Army army = scene.army();
		int size = army.size;
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.host() != null, "Nobody comes"))
			.thenExecute(() -> scene.hurt(scene.host().standing().getLast(), 10_000))
			.thenIdle(40)
			.thenExecute(() -> {
				check(army.size < size && army.size > size / 2, "One soldier stands for " + (size - army.size) + " of " + size);
				check(army.enemies.contains("survivor"), "Nobody saw who it was");
				List<Mob> soldiers = scene.host().standing();
				soldiers.subList(1, soldiers.size()).forEach(m -> scene.hurt(m, 10_000));
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.event(Events.TURNED_BACK).isPresent(), "One soldier marches on"))
			.thenExecute(() -> {
				check(scene.told(Events.TURNED_BACK).contains("survivor scattered the army"), scene.told(Events.TURNED_BACK));
				check(scene.data().armies.isEmpty() && scene.living().campaigns().isEmpty(), "The army goes on");
				check(!StoryData.of(scene.level()).away.contains(army.orders.general()) || army.orders.general() < 0, "The captain never gets home");
				scene.stand(1500);
			})
			.thenIdle(60)
			.thenExecute(() -> {
				check(scene.bodies().isEmpty(), "Someone is left on the road: " + scene.bodies());
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:armies_raid", maxTicks = 6000)
	public void anArmyThatArrivesAttacksTheTown(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		begin(level);
		Campaign campaign = muster(level, false);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		StoryLevel.PlacedSite town = living.story().place(campaign.targetId()).orElseThrow();
		int reach = town.plan().radius() + 100;
		for (int cx = town.centerX() - reach >> 4; cx <= town.centerX() + reach >> 4; cx++) {
			for (int cz = town.centerZ() - reach >> 4; cz <= town.centerZ() + reach >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) level.setBlock(new BlockPos(town.centerX() + x, GROUND, town.centerZ() + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		Road way = new Road(List.of(new Road.Point(town.centerX() - 1000, town.centerZ()), new Road.Point(town.centerX(), town.centerZ())));
		Army army = living.armies().setOut(campaign, way, -1, 0, 0).getFirst();
		army.stage = Stage.MARCHES;
		army.rested = true;
		army.travelled = living.armies().linesOf(army) - 25;
		player.teleportTo(level, town.centerX() - (way.length() - army.travelled) + 15, GROUND + 1, town.centerZ() + 5.5, Set.of(), 0, 0, false);
		AABB area = new AABB(new BlockPos(town.centerX(), GROUND, town.centerZ())).inflate(reach + 60, 60, reach + 60);
		BlockPos[] siege = new BlockPos[1];
		LivingData data = LivingData.of(level);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(army.stage == Stage.BESIEGES, "They never get to the town: " + army.stage + " " + army.travelled))
			.thenExecute(() -> {
				living.armies().swear(army, player);
				check(living.armies().all().size() == 1 && living.armies().hostOf(army).isPresent(), "Nobody stands before the town");
				siege[0] = living.armies().hostOf(army).orElseThrow().leader().blockPosition();
				army.rest = 40;
			})
			.thenWaitUntil(() -> helper.assertTrue(data.assault().filter(Assault::hasArrived).isPresent(), "They do not attack"))
			.thenExecute(() -> {
				List<Mob> raiders = living.raids().raiders();
				check(raiders.size() == data.assault().orElseThrow().raid().size() && raiders.size() >= 6, "Raiders: " + raiders.size());
				check(raiders.stream().allMatch(m -> m.blockPosition().closerThan(siege[0], 24)), "Others came than those who stood here");
				check(level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && m.entityTags().contains(Host.TAG)).isEmpty(), "Everyone is there twice");
				check(raiders.stream().allMatch(m -> Soldiers.isComrade(m, player)), "The raiders do not know the player");
				// Nobody defends the town any more.
				level.getEntitiesOfClass(Mob.class, area, m -> m.entityTags().contains("dfworlds.defender")).forEach(Mob::discard);
				data.setAssault(data.assault().orElseThrow().fighting(1200));
			})
			.thenWaitUntil(() -> helper.assertTrue(living.isIdle() && living.campaigns().isEmpty(), "The attack does not end"))
			.thenExecute(() -> {
				HistoricalEvent attack = living.since().stream().filter(e -> e.isType(Events.ATTACKED)).reduce((a, b) -> b).orElseThrow();
				String told = new Teller(living.story().history()).tell(attack).orElseThrow();
				check(told.contains("with survivor in their ranks"), told);
				check(living.armies().all().isEmpty() && data.assault().isEmpty(), "The army is still there");
				check(player.getInventory().countItem(Items.EMERALD) > 0, "No pay");
				level.getEntitiesOfClass(Mob.class, area).forEach(Mob::discard);
				end(level, player);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:armies_escort", maxTicks = 2400)
	public void raidersCanBeStoppedOnTheirWay(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		begin(level);
		Campaign campaign = muster(level, false);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		LivingData data = LivingData.of(level);
		living.raids().expect(new Raid(campaign.targetId(), campaign.attackerId(), campaign.defenderId(), -1, 8), 5 * 1200);
		Army army = living.armies().all().stream().filter(a -> a.is(ArmyData.Kind.RAIDERS)).findFirst().orElseThrow();
		Road.Point at = army.way.at(army.travelled + 20);
		StoryLevel.PlacedSite town = living.story().place(campaign.targetId()).orElseThrow();
		check(town.distance(at.x(), at.z()) > town.plan().radius() + 200, "They are at the town already");
		for (int cx = at.x() - 64 >> 4; cx <= at.x() + 64 >> 4; cx++) {
			for (int cz = at.z() - 64 >> 4; cz <= at.z() + 64 >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, at.x() + 0.5, level.getMaxY(), at.z() + 0.5, Set.of(), 0, 0, false);
		player.setNoGravity(true);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(living.armies().hostOf(army).isPresent(), "Nobody comes: " + army.stage + " " + army.travelled))
			.thenIdle(100)
			.thenExecute(() -> {
				check(data.assault().filter(a -> !a.hasArrived()).isPresent(), "The raid was decided without them");
				List<Mob> soldiers = living.armies().hostOf(army).orElseThrow().standing();
				check(soldiers.size() == army.size, "Soldiers: " + soldiers.size() + " for " + army.size);
				soldiers.getLast().hurtServer(level, level.damageSources().playerAttack(player), 10_000);
			})
			.thenIdle(40)
			.thenExecute(() -> {
				check(data.assault().orElseThrow().raid().size() == army.size && army.size == 7, "The fallen still attack: " + army.size);
				living.armies().hostOf(army).orElseThrow().standing().stream().skip(1).forEach(m -> m.hurtServer(level, level.damageSources().playerAttack(player), 10_000));
			})
			.thenWaitUntil(() -> helper.assertTrue(data.assault().isEmpty() && living.isIdle(), "One raider still attacks"))
			.thenExecute(() -> {
				HistoricalEvent attack = living.since().stream().filter(e -> e.isType(Events.ATTACKED)).reduce((a, b) -> b).orElseThrow();
				String told = new Teller(living.story().history()).tell(attack).orElseThrow();
				check(told.contains("survivor"), told);
				check(living.armies().all().stream().noneMatch(a -> a.is(ArmyData.Kind.RAIDERS)), "The raiders go on");
				level.getEntitiesOfClass(Mob.class, new AABB(player.blockPosition()).inflate(200, 400, 200)).forEach(Mob::discard);
				for (int cx = at.x() - 64 >> 4; cx <= at.x() + 64 >> 4; cx++) {
					for (int cz = at.z() - 64 >> 4; cz <= at.z() + 64 >> 4; cz++) level.setChunkForced(cx, cz, false);
				}
				end(level, player);
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:armies_unseen", maxTicks = 2400)
	public void warsGoOnWhereNobodyIs(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		begin(level);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		Armies armies = living.armies();
		Campaign campaign = muster(level, true);
		// Near enough to hear of it, and too far to see it.
		StoryLevel.PlacedSite town = living.story().place(campaign.targetId()).orElseThrow();
		player.teleportTo(level, town.centerX() + 0.5, GROUND + 1, town.centerZ() + 700.5, Set.of(), 0, 0, false);
		// The same way that they take without a test.
		armies.sync(living.campaigns());
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(armies.all().size() == 2, "They do not take the road: " + armies.all().size()))
			.thenExecute(() -> {
				Army army = armies.all().getFirst();
				check(army.stage == Stage.MUSTERS && army.rest > 0 && army.rest == armies.all().get(1).rest, "They set out at different times");
				String told = armies.hearsay(player, campaign.targetId()).orElseThrow();
				check(told.contains("is coming for us!"), told);
				check(!armies.hearsay(player, campaign.targetId()).filter(told::equals).isPresent(), "They say it twice");
				check(armies.canWarn(player, campaign.targetId()) && !armies.canWarn(player, campaign.originId()), "Nobody can be warned");
				int before = Standing.of(player, campaign.defenderId());
				armies.warn(player, campaign.targetId());
				check(army.edge < Campaign.USUAL_EDGE && Standing.of(player, campaign.defenderId()) > before, "The warning was for nothing");
				check(!armies.canWarn(player, campaign.targetId()), "They want to be warned again");
				check(armies.reports().getFirst().edge() == army.edge && armies.reports().getFirst().fieldSize() == campaign.fieldSize(), "History would not know: " + armies.reports());
				// They meet, and then whoever is left goes on.
				armies.skip(400_000);
			})
			.thenWaitUntil(() -> helper.assertTrue(living.isIdle() && living.since().stream().anyMatch(e -> e.isType(Events.BATTLE)), "No battle"))
			.thenExecute(() -> armies.skip(400_000))
			.thenWaitUntil(() -> {
				armies.skip(20_000);
				helper.assertTrue(living.isIdle() && living.campaigns().isEmpty() && armies.all().isEmpty(), "They never get there: " + living.campaigns());
			})
			.thenExecute(() -> {
				check(MapMarkers.of(level).of(player.getUUID()).isEmpty(), "The marker stays");
				check(StoryData.of(level).away.isEmpty() || armies.all().isEmpty(), "Somebody never gets home");
				// With the setting off, chance decides it as before.
				level.getGameRules().set(HistoryRules.ARMIES, false, level.getServer());
				muster(level, true);
			})
			.thenIdle(40)
			.thenExecute(() -> {
				check(armies.all().isEmpty(), "They march in spite of the setting");
				living.passNow(1);
				check(living.since().stream().filter(e -> e.isType(Events.MARCHED)).count() >= 2, "No march");
				end(level, player);
			}).thenSucceed();
	}
}
