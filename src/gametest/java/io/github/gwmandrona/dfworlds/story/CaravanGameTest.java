package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.caravan.Commerce;
import io.github.gwmandrona.dfworlds.caravan.Holdup;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.caravan.Wares;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Walks with caravans along a road high above the land. */
public class CaravanGameTest {
	private static final int GROUND = 200, LENGTH = 230, WIDTH = 26;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private record Scene(ServerLevel level, ServerPlayer player, int x, int z, CaravanData data, CaravanData.Caravan caravan) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }
		Caravans caravans() { return living().caravans(); }
		Train train() { return caravans().trainOf(caravan).orElse(null); }

		void stand(int along) { player.teleportTo(level, x + along + 0.5, GROUND + 1, z + 5.5, Set.of(), 0, 0, false); }

		void hurt(Mob mob, float amount) {
			mob.setInvulnerableTime(0);
			mob.hurtServer(level, level.damageSources().playerAttack(player), amount);
		}

		List<Mob> bodies() {
			return level.getEntitiesOfClass(Mob.class, new AABB(new BlockPos(x, GROUND, z)).inflate(LENGTH + 60, 60, 100), m -> m.isAlive() && m.entityTags().contains(Train.TAG));
		}

		Optional<HistoricalEvent> event(String type) { return living().since().stream().filter(e -> e.isType(type)).reduce((a, b) -> b); }

		void close() {
			bodies().forEach(Mob::discard);
			level.getEntitiesOfClass(ItemEntity.class, new AABB(new BlockPos(x, GROUND, z)).inflate(LENGTH + 60, 60, 100)).forEach(ItemEntity::discard);
			for (int cx = x - 16 >> 4; cx <= x + LENGTH + 16 >> 4; cx++) {
				for (int cz = z - WIDTH >> 4; cz <= z + WIDTH >> 4; cz++) level.setChunkForced(cx, cz, false);
			}
			level.getGameRules().set(HistoryRules.CARAVANS, false, level.getServer());
			LivingGameTest.startOver(level);
			level.getDataStorage().set(StoryData.TYPE, new StoryData());
			level.getDataStorage().set(CaravanData.TYPE, new CaravanData());
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	/** A caravan on a straight road of grass, with a player 30 blocks further on. */
	private static Scene prepare(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		CaravanData data = new CaravanData();
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getDataStorage().set(CaravanData.TYPE, data);
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		level.getGameRules().set(HistoryRules.CARAVANS, true, level.getServer());
		Caravans caravans = StoryModule.livingOf(level).orElseThrow().caravans();
		caravans.quiet = true;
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
		// Someone with a name leads it if the town has enough people.
		Commerce trade = caravans.commerce();
		Commerce.Trip trip = story.world().sites().stream().filter(s -> story.residents().of(s.id()).size() >= 7)
			.flatMap(s -> trade.from(s.id(), new Random(3)).stream()).findFirst().orElseThrow();
		CaravanData.Caravan caravan = caravans.send(trip.from().id(), trip.to().id(), new Road(List.of(new Road.Point(x, z), new Road.Point(x + LENGTH, z))), 0);
		caravan.holdup = null;
		Scene scene = new Scene(level, player, x, z, data, caravan);
		scene.stand(30);
		return scene;
	}

	/** They need about 1500 ticks. A busy computer loads the road slowly, and walkers who are stuck all the way need 6000. */
	@GameTest(environment = "dfworlds-test:caravans", maxTicks = 12_000)
	public void aCaravanWalksTradesAndPaysItsGuards(GameTestHelper helper) {
		for (String race : List.of("DWARF", "ELF", "HUMAN")) {
			for (long seed = 0; seed < 60; seed++) {
				for (Wares.Lot lot : Wares.sold(race, seed)) check(isItem(lot), "No such item: " + lot);
				for (Wares.Lot lot : Wares.wanted(race, seed)) check(isItem(lot), "No such item: " + lot);
			}
		}
		Scene scene = prepare(helper);
		CaravanData.Caravan caravan = scene.caravan();
		int home = caravan.home, market = caravan.market;
		double[] begun = new double[2];
		int[] bought = new int[1];
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.train() != null, "Nobody comes"))
			.thenExecute(() -> {
				WanderingTrader trader = scene.train().trader();
				check(caravan.trader >= 0 && Inhabitants.figureId(trader) == caravan.trader, "The trader is nobody");
				check(Inhabitants.peopleOf(scene.living().story(), StoryData.of(scene.level()), home).stream().noneMatch(f -> f.id() == caravan.trader), "The trader is at home, too");
				check(scene.train().guards().size() == caravan.guards && caravan.guards >= 2, "Guards: " + scene.train().guards().size());
				check(scene.train().animals().size() == caravan.animals && caravan.animals >= 2, "Animals: " + scene.train().animals().size());
				check(scene.train().animals().stream().allMatch(a -> a.isLeashed() && !a.getSlot(AbstractHorse.INVENTORY_SLOT_OFFSET).get().isEmpty()), "The animals carry nothing");
				check(trader.getOffers().size() == 10, "Offers: " + trader.getOffers().size());
				begun[0] = scene.level().getGameTime();
				begun[1] = caravan.travelled;
				CaravanTalk talk = new CaravanTalk(scene.caravans(), scene.level(), scene.living().story(), scene.player(), scene.train());
				talk.reply(CaravanTalk.WORK);
				talk.reply(CaravanTalk.GUARD);
				check(caravan.hired.containsKey(scene.player().getUUID()), "The promise was not noted");
				check(scene.caravans().promises(scene.player()).size() == 1, "The journal does not know of the promise");
				check(MapMarkers.of(scene.level()).of(scene.player().getUUID()).size() == 1, "The caravan is not on the map");
				caravan.holdup = null;
				bought[0] = caravan.hired.get(scene.player().getUUID()).pay();
				MerchantOffer offer = trader.getOffers().get(0);
				trader.setTradingPlayer(scene.player());
				trader.notifyTrade(offer);
				trader.setTradingPlayer(null);
				io.github.gwmandrona.dfworlds.creature.Listening.end(scene.player());
			})
			.thenIdle(400)
			.thenExecute(() -> {
				double speed = (caravan.travelled - begun[1]) / (scene.level().getGameTime() - begun[0]);
				System.out.println("Caravan speed: " + speed);
				check(speed > 0.08 && speed < 0.2, "They walk " + speed + " blocks a tick");
				check(scene.train().trader().distanceToSqr(scene.x() + caravan.travelled, GROUND + 1, scene.z()) < 100, "The trader left the road");
				check(scene.train().guards().stream().allMatch(g -> g.distanceTo(scene.train().trader()) < 20), "The guards stay behind");
				check(scene.train().animals().stream().allMatch(a -> a.distanceTo(scene.train().trader()) < 12), "The animals stay behind");
				check(MapMarkers.of(scene.level()).of(scene.player().getUUID()).getFirst().x() > scene.x() + 10, "The marker does not move");
				begun[1] = caravan.travelled;
				// Someone who was saved with their chunk, before the game was closed.
				Mob stray = EntityTypes.LLAMA.spawn(scene.level(), new BlockPos(scene.x() + 60, GROUND + 1, scene.z()), EntitySpawnReason.EVENT);
				stray.addTag(Train.TAG);
				Caravans.loaded(stray, scene.level());
				scene.stand(1000);
			})
			.thenIdle(60)
			.thenExecute(() -> {
				check(scene.train() == null && scene.bodies().isEmpty(), "Bodies stay when nobody is there: " + scene.bodies());
				check(caravan.travelled > begun[1] + 3, "The caravan waits for the player");
				var saved = CaravanData.CODEC.encodeStart(JsonOps.INSTANCE, scene.data()).getOrThrow();
				CaravanData.Caravan loaded = CaravanData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().caravans.getFirst();
				check(loaded.trader == caravan.trader && loaded.travelled == caravan.travelled && loaded.hired.equals(caravan.hired) && loaded.sold.equals(caravan.sold)
					&& loaded.known.equals(caravan.known) && loaded.way.points().equals(caravan.way.points()) && loaded.seed == caravan.seed, "The caravan was not saved");
				scene.stand((int) caravan.travelled + 10);
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.train() != null, "They do not come back"))
			.thenExecute(() -> check(scene.train().trader().getOffers().get(0).getUses() == 1, "The trader forgot the trade"))
			.thenExecute(() -> scene.stand(LENGTH - 10))
			// Too far away to count, so the walk does not count either.
			.thenExecute(() -> caravan.hired.computeIfPresent(scene.player().getUUID(), (id, c) -> c.walking(100)))
			.thenWaitUntil(() -> helper.assertTrue(caravan.isResting(), "They do not arrive, but are at " + caravan.travelled))
			.thenExecute(() -> {
				check(!caravan.homeward && caravan.hired.isEmpty(), "The promise goes on");
				check(scene.player().getInventory().countItem(Items.EMERALD) > bought[0] / 2, "No pay: " + scene.player().getInventory().countItem(Items.EMERALD));
				check(Standing.of(scene.player(), caravan.civ) > 0, "No thanks");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.event(Events.CARAVAN_GUARDED).isPresent(), "History knows nothing"))
			.thenExecute(() -> {
				check(History.id(scene.event(Events.CARAVAN_GUARDED).orElseThrow(), History.SITE) == market, "Told of another place");
				caravan.rest = 20;
			})
			.thenWaitUntil(() -> helper.assertTrue(caravan.homeward && !caravan.isResting(), "They never go home"))
			.thenIdle(200)
			.thenExecute(() -> {
				check(caravan.travelled > 10, "They do not get away: " + caravan.travelled);
				check(scene.train().trader().getOffers().get(0).getUses() == 0, "No new goods");
				scene.stand(1000);
			})
			.thenIdle(40)
			.thenExecute(() -> {
				caravan.holdup = null;
				scene.caravans().skip(20_000);
				check(scene.data().caravans.isEmpty() && !StoryData.of(scene.level()).away.contains(caravan.trader), "The caravan never gets home");
				check(MapMarkers.of(scene.level()).of(scene.player().getUUID()).isEmpty(), "The marker stays");
				scene.close();
			}).thenSucceed();
	}

	private static boolean isItem(Wares.Lot lot) {
		return BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(lot.item())) && lot.count() <= Train.stack(lot).getMaxStackSize()
			|| lot.count() <= 16 && BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(lot.item()));
	}

	@GameTest(environment = "dfworlds-test:caravans_attacked", maxTicks = 3000)
	public void robbersAreFoughtOffOrGetTheGoods(GameTestHelper helper) {
		Scene scene = prepare(helper);
		CaravanData.Caravan caravan = scene.caravan();
		Site camp = scene.living().story().world().sites().stream().filter(s -> Outlaws.isCamp(s) && SiteFate.of(scene.living().story().history(), s).kind() == SiteFate.Kind.STANDING)
			.findFirst().orElseThrow();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.train() != null, "Nobody comes"))
			.thenExecute(() -> caravan.holdup = new Holdup(caravan.travelled + 5, Peril.Kind.BANDITS, camp.ownerId(), camp.id()))
			.thenWaitUntil(() -> helper.assertTrue(scene.train().isFighting(), "Nobody attacks"))
			.thenExecute(() -> {
				check(scene.train().foes().size() >= 2, "Only " + scene.train().foes().size() + " robbers");
				check(scene.train().foes().stream().allMatch(f -> f.distanceTo(scene.train().trader()) > 8), "They came out of thin air");
			})
			.thenIdle(30)
			.thenExecute(() -> {
				check(scene.train() != null, "The trader died at once");
				check(scene.train().guards().stream().anyMatch(g -> g.getTarget() != null), "The guards do nothing");
				scene.train().foes().forEach(f -> scene.hurt(f, 10_000));
			})
			.thenWaitUntil(() -> helper.assertTrue(!scene.train().isFighting(), "The fight goes on without robbers"))
			.thenExecute(() -> {
				check(caravan.holdup == null && scene.data().caravans.contains(caravan), "The caravan is lost");
				check(Standing.of(scene.player(), caravan.civ) > 0, "No thanks for the help");
				caravan.holdup = new Holdup(caravan.travelled + 5, Peril.Kind.BANDITS, camp.ownerId(), camp.id());
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.train().isFighting(), "Nobody attacks again"))
			.thenExecute(() -> {
				Mob robber = scene.train().foes().getFirst();
				scene.train().trader().hurtServer(scene.level(), scene.level().damageSources().mobAttack(robber), 10_000);
				check(!scene.data().caravans.contains(caravan), "The caravan goes on without its trader");
				check(StoryData.of(scene.level()).isGone(caravan.trader), "Nobody knows that the trader is dead");
				check(scene.data().loot.size() >= 5 && scene.data().loot.stream().allMatch(l -> l.camp() == camp.id()), "The robbers left the goods: " + scene.data().loot);
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.event(Events.CARAVAN_LOST).isPresent(), "History knows nothing"))
			.thenExecute(() -> {
				HistoricalEvent lost = scene.event(Events.CARAVAN_LOST).orElseThrow();
				check(History.id(lost, Events.CAMP) == camp.id() && !lost.fields().has(Events.PLAYER), "Told wrongly: " + lost);
				check(!scene.living().story().world().figure(caravan.trader).isAlive(), "History has the trader alive");
				scene.stand(1000);
			})
			.thenIdle(60)
			.thenExecute(() -> {
				check(scene.bodies().isEmpty(), "Someone is left on the road: " + scene.bodies());
				// Whoever goes to the camp finds the goods there.
				StoryLevel story = scene.living().story();
				StoryLevel.PlacedSite place = story.place(camp.id()).orElseThrow();
				LivingGameTest.raise(scene.level(), story, place);
				scene.player().teleportTo(scene.level(), place.centerX() + 0.5, GROUND + 1, place.centerZ() + 0.5, Set.of(), 0, 0, false);
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.data().loot.isEmpty(), "The goods are not in the camp"))
			.thenExecute(() -> {
				StoryLevel story = scene.living().story();
				StoryLevel.PlacedSite place = story.place(camp.id()).orElseThrow();
				scene.level().getEntitiesOfClass(Mob.class, new AABB(new BlockPos(place.centerX(), GROUND, place.centerZ())).inflate(60)).forEach(Mob::discard);
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:caravans_robbed", maxTicks = 1200)
	public void playersCanRobTheTradersAtAPrice(GameTestHelper helper) {
		Scene scene = prepare(helper);
		CaravanData.Caravan caravan = scene.caravan();
		// Nobody attacks those who cannot be hurt.
		scene.player().getAbilities().invulnerable = false;
		scene.player().addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1200, 4));
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(scene.train() != null, "Nobody comes"))
			.thenIdle(20)
			.thenExecute(() -> {
				CaravanTalk talk = new CaravanTalk(scene.caravans(), scene.level(), scene.living().story(), scene.player(), scene.train());
				talk.reply(CaravanTalk.ROB_NOW);
				check(scene.data().caravans.contains(caravan), "They give in without a fight");
				check(scene.train().guards().stream().allMatch(g -> g.getTarget() == scene.player()), "The guards do nothing");
				List.copyOf(scene.train().guards()).stream().skip(1).forEach(g -> scene.hurt(g, 10_000));
				int before = Standing.of(scene.player(), caravan.civ);
				talk.reply(CaravanTalk.ROB_NOW);
				check(!scene.data().caravans.contains(caravan), "They do not give in");
				check(Standing.of(scene.player(), caravan.civ) <= before - 25, "Nobody minds: " + Standing.of(scene.player(), caravan.civ));
				List<ItemEntity> goods = scene.level().getEntitiesOfClass(ItemEntity.class, new AABB(new BlockPos(scene.x(), GROUND, scene.z())).inflate(80, 10, 30));
				check(goods.size() >= 7, "Only " + goods.size() + " things on the ground");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.event(Events.CARAVAN_LOST).isPresent(), "History knows nothing"))
			.thenExecute(() -> {
				check(History.text(scene.event(Events.CARAVAN_LOST).orElseThrow(), Events.PLAYER).equals("survivor"), "Nobody knows who it was");
				check(scene.living().story().world().figure(caravan.trader).isAlive(), "History has the trader dead");
				scene.stand(1000);
			})
			.thenIdle(60)
			.thenExecute(() -> {
				check(scene.bodies().isEmpty(), "Someone is left on the road: " + scene.bodies());
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:caravans_unseen", maxTicks = 1200)
	public void caravansGoOnWhereNobodyIs(GameTestHelper helper) {
		Scene scene = prepare(helper);
		Caravans caravans = scene.caravans();
		StoryLevel story = scene.living().story();
		scene.stand(3000);
		CaravanData.Caravan caravan = scene.caravan();
		String told = caravans.hearsay(scene.player(), caravan.market).orElseThrow();
		check(told.startsWith("We expect a caravan from " + caravans.nameOf(caravan.home)), told);
		check(caravans.hearsay(scene.player(), caravan.market).isEmpty(), "Told twice");
		caravans.skip(Math.round(LENGTH / 0.14f) + 100);
		check(caravan.isResting() && !caravan.homeward, "Not in the market after the whole way, but at " + caravan.travelled);
		// Nobody is lucky all the time.
		int lost = 0;
		for (int i = 0; i < 40; i++) {
			CaravanData.Caravan next = caravans.send(caravan.home, caravan.market, caravan.way, 0);
			next.holdup = new Holdup(100, Peril.Kind.ANIMALS, -1, -1);
			next.guards = 0;
			caravans.skip(1000);
			if (!scene.data().caravans.contains(next)) lost++;
		}
		check(lost > 0 && lost < 25, lost + " of 40 caravans are lost");
		scene.data().caravans.clear();
		long start = System.nanoTime();
		int ways = 0;
		for (Site s : story.world().sites()) {
			if (caravans.commerce().from(s.id(), new Random(1)).flatMap(t -> caravans.wayBetween(t.from().id(), t.to().id())).isPresent()) ways++;
		}
		System.out.println("Ways: " + ways + " in " + (System.nanoTime() - start) / 1_000_000 + " ms");
		// Real towns, with a player in one of them.
		Site town = caravans.commerce().from(caravan.home, new Random(1)).orElseThrow().from();
		StoryLevel.PlacedSite place = story.place(town.id()).orElseThrow();
		scene.player().teleportTo(scene.level(), place.centerX() + 0.5, GROUND + 60, place.centerZ() + 0.5, Set.of(), 0, 0, false);
		scene.player().setNoGravity(true);
		caravans.quiet = false;
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(!scene.data().caravans.isEmpty(), "Nobody sets out"))
			.thenExecute(() -> {
				for (CaravanData.Caravan c : caravans.all()) {
					check(c.position().distance(place.centerX(), place.centerZ()) > 100, "It came out of thin air");
					check(c.way.length() > 100 && caravans.commerce().mayTrade(c.home, c.market), "A strange way: " + c.way.points());
				}
				int before = caravans.all().size();
				caravans.quiet = true;
				CaravanData.Caravan visitor = caravans.visit(town.id(), caravans.commerce()).orElseThrow();
				check(visitor.left() <= 501 && visitor.market == town.id() && caravans.all().size() == before + 1, "Nobody visits");
				scene.level().getGameRules().set(HistoryRules.CARAVANS, false, scene.level().getServer());
			})
			.thenIdle(40)
			.thenExecute(() -> {
				check(scene.data().caravans.isEmpty(), "The setting does nothing");
				scene.close();
			}).thenSucceed();
	}
}
