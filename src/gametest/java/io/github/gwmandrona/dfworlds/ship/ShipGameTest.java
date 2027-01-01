package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ships, those who sail them and the harbors they sail to, on the sea of the sample world. */
public class ShipGameTest {
	private static final Look OAK = new Look(Culture.HUMAN, Region.OAK, Kind.HOME, 1, 5);
	private static final int REACH = 160;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private record Scene(ServerLevel level, ServerPlayer player, Ports ports, SeaTrade trade, Vec3 middle, List<Entity> made) {
		Ship ship(ShipKind kind, float yaw) {
			Ship ship = Shipwright.make(level, kind, OAK, middle.x, middle.z, yaw);
			ship.setTitle("The Gray Gull");
			check(ship.isFree(level), "She does not fit here, next to " + Ship.near(level, ship.reach()).stream().map(s -> s.title() + " at " + s.position() + " sinking " + s.isSinking() + " removed " + s.isRemoved()).toList() + " at " + ship.position() + " over " + level.getBlockState(BlockPos.containing(middle.x, 58, middle.z)));
			level.addFreshEntity(ship);
			made.add(ship);
			return ship;
		}

		void go(double x, double y, double z) { player.teleportTo(level, x, y, z, Set.of(), 0, 0, false); }

		void board(Ship ship) {
			go(ship.getX(), ship.getY() + 12, ship.getZ());
			check(ship.board(player, ship.hull().nearestStand(ship.helmSpot())), "The player cannot board");
		}

		void kill(Mob mob) {
			mob.setInvulnerableTime(0);
			mob.hurtServer(level, level.damageSources().playerAttack(player), 1000);
			// Some hide behind a shield.
			if (mob.isAlive()) mob.hurtServer(level, level.damageSources().genericKill(), 10_000);
		}

		AABB around() { return new AABB(BlockPos.containing(middle)).inflate(REACH + 100, 200, REACH + 100); }

		void force(boolean on) {
			for (int x = (int) middle.x - REACH >> 4; x <= (int) middle.x + REACH >> 4; x++) {
				for (int z = (int) middle.z - REACH >> 4; z <= (int) middle.z + REACH >> 4; z++) level.setChunkForced(x, z, on);
			}
		}

		/** The land has to be made first. */
		void isAwake(GameTestHelper helper) {
			for (int dx = -REACH; dx <= REACH; dx += 16) for (int dz = -REACH; dz <= REACH; dz += 16) helper.assertTrue(level.isPositionEntityTicking(BlockPos.containing(middle.add(dx, 0, dz))), "The sea is not there yet");
		}

		void close() {
			player.stopRiding();
			trade.raiders().forEach(Raider::putAway);
			level.getEntities(Ship.TYPE, around(), s -> true).forEach(Entity::discard);
			level.getEntitiesOfClass(ItemEntity.class, around()).forEach(Entity::discard);
			SeaData.of(level).voyages.clear();
			SeaData.of(level).freight.clear();
			SeaData.of(level).treasure.clear();
			level.getGameRules().set(HistoryRules.CARAVANS, false, level.getServer());
			level.getGameRules().set(WorldSettings.PIRATES, false, level.getServer());
			force(false);
			LivingGameTest.startOverWithoutDeeds(level);
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	private static Scene prepare(GameTestHelper helper, Vec3 middle) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		Ports ports = Ports.of(level).orElseThrow();
		SeaTrade trade = SeaTrade.of(level);
		trade.quiet = true;
		level.getGameRules().set(HistoryRules.CARAVANS, true, level.getServer());
		level.getServer().setDifficulty(Difficulty.NORMAL, true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		Scene scene = new Scene(level, player, ports, trade, middle == null ? deep(level, ports) : middle, new ArrayList<>());
		scene.force(true);
		player.setNoGravity(true);
		scene.go(scene.middle.x, 90, scene.middle.z);
		return scene;
	}

	/** Open water with room for a fight, and without ice. */
	private static Vec3 deep(ServerLevel level, Ports ports) {
		int[] bounds = ports.bounds();
		for (int reach : new int[] {150, 110, 80}) {
			for (int x = bounds[0] + 200; x < bounds[2] - 200; x += 64) {
				for (int z = bounds[1] + 200; z < bounds[3] - 200; z += 64) {
					boolean good = true;
					for (int dx = -reach; dx <= reach && good; dx += 25) {
						for (int dz = -reach; dz <= reach && good; dz += 25) {
							Column column = ports.terrain().column(x + dx, z + dz);
							good = column.feature() == Column.Feature.OCEAN && column.groundY() < 55 && !column.biome().contains("frozen");
						}
					}
					if (good) return new Vec3(x, 100, z);
				}
			}
		}
		throw new IllegalStateException("There is no deep water in the sample");
	}

	@GameTest(environment = "dfworlds-test:ships_sail", maxTicks = 1200)
	public void aShipSailsTurnsAndIsSavedWithHerCargo(GameTestHelper helper) {
		Scene scene = prepare(helper, null);
		Ship[] ship = new Ship[1];
		float[] sound = new float[1];
		helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper)).thenExecute(() -> {
			ship[0] = scene.ship(ShipKind.COG, 0);
			ship[0].setOwner(scene.player().getUUID());
			ship[0].hull().holds().getFirst().setItem(3, new ItemStack(Items.DIAMOND, 5));
			ship[0].setCaptain(new Ship.Captain() {
				@Override
				public void tick(Ship s, ServerLevel level) { s.order(Ship.FULL, s.tickCount > 150 ? 1 : 0); }

				@Override
				public void lost(Ship s, Entity by) {}
			}, false);
			scene.board(ship[0]);
		}).thenIdle(150).thenExecute(() -> {
			double way = ship[0].position().subtract(scene.middle()).horizontalDistance();
			check(way > 25, "She only sailed " + way + " blocks");
			check(Math.abs(ship[0].getX() - scene.middle().x) < 1, "She does not sail where she points");
			check(scene.player().getVehicle() == ship[0] && scene.player().distanceTo(ship[0]) < 30, "The player fell off");
		}).thenIdle(100).thenExecute(() -> {
			check(Math.abs(ship[0].getYRot()) > 20, "She does not turn: " + ship[0].getYRot());
			ship[0].release();
			ship[0].harm(scene.level(), 30, null);
			sound[0] = ship[0].strength();
			TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, scene.level().registryAccess());
			ship[0].saveWithoutId(out);
			Ship copy = Ship.create(scene.level(), new Hull(1, 1, 1, 0), 0, 0, 0, 0, 1, 1);
			copy.load(TagValueInput.create(ProblemReporter.DISCARDING, scene.level().registryAccess(), out.buildResult()));
			check(copy.title().equals("The Gray Gull") && scene.player().getUUID().equals(copy.owner()) && copy.strength() == sound[0] && copy.fullSpeed() == ship[0].fullSpeed(), "She forgot who she is");
			check(copy.hull().getHeight() == ship[0].hull().getHeight() && copy.hull().blocks() == ship[0].hull().blocks() && copy.hull().waterline == ship[0].hull().waterline, "Her hull has changed");
			for (int x = 0; x < copy.hull().sizeX; x++) for (int y = 0; y < copy.hull().sizeY; y++) for (int z = 0; z < copy.hull().sizeZ; z++) check(copy.hull().get(x, y, z) == ship[0].hull().get(x, y, z), "Another block at " + x + " " + y + " " + z);
			ItemStack cargo = copy.hull().holds().getFirst().getItem(3);
			check(cargo.is(Items.DIAMOND) && cargo.getCount() == 5, "The cargo is gone: " + cargo);
			check(ship[0].mend() && ship[0].strength() > sound[0], "Planks do not help");
			scene.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:ships_built", maxTicks = 600)
	public void aHullOfOnesOwnFloatsAndBecomesBlocksAgain(GameTestHelper helper) {
		Scene scene = prepare(helper, null);
		BlockPos deck = BlockPos.containing(scene.middle().x, 62, scene.middle().z), helm = deck.offset(0, 1, 3), chest = deck.offset(1, 1, 0);
		ServerLevel level = scene.level();
		helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper)).thenExecute(() -> {
			for (int x = -2; x <= 2; x++) for (int z = -5; z <= 5; z++) level.setBlock(deck.offset(x, 0, z), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
			level.setBlock(helm, ShipBlocks.HELM.defaultBlockState().setValue(HelmBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
			level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
			((ChestBlockEntity) level.getBlockEntity(chest)).setItem(4, new ItemStack(Items.GOLD_INGOT, 7));
			scene.go(helm.getX() + 0.5, helm.getY(), helm.getZ() - 1);
			Shipwright.launch(level, scene.player(), helm);
		}).thenIdle(20).thenExecute(() -> {
			check(level.getBlockState(helm).isAir() && level.getBlockState(deck).is(Blocks.WATER), "The blocks are still there");
			check(scene.player().getVehicle() instanceof Ship, "The builder is not on board");
			Ship ship = (Ship) scene.player().getVehicle();
			check(ship.hull().blocks() == 57, "Blocks: " + ship.hull().blocks());
			check(ship.hull().holds().getFirst().getItem(4).getCount() == 7, "The chest is empty");
			check(ship.getYRot() == Direction.EAST.toYRot(), "She points the wrong way");
			Shipwright.moor(level, scene.player(), ship);
			check(!ship.isRemoved(), "She must ask first");
			Shipwright.moor(level, scene.player(), ship);
			check(ship.isRemoved(), "She is still a ship");
		}).thenIdle(5).thenExecute(() -> {
			check(level.getBlockState(helm).is(ShipBlocks.HELM) && level.getBlockState(helm).getValue(HelmBlock.FACING) == Direction.EAST, "The helm is not where it was: " + level.getBlockState(helm));
			check(level.getBlockEntity(chest) instanceof ChestBlockEntity box && box.getItem(4).getCount() == 7, "The chest is not where it was");
			for (BlockPos pos : BlockPos.betweenClosed(deck.offset(-3, 0, -6), deck.offset(3, 1, 6))) level.setBlock(pos, (pos.getY() == 62 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			scene.close();
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:ships_sunk", maxTicks = 700)
	public void aBrokenShipSinksAndHerCargoFloats(GameTestHelper helper) {
		Scene scene = prepare(helper, null);
		Ship[] ship = new Ship[1];
		helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper)).thenExecute(() -> {
			ship[0] = scene.ship(ShipKind.CUTTER, 45);
			ship[0].hull().holds().getFirst().setItem(0, new ItemStack(Items.DIAMOND, 9));
			scene.board(ship[0]);
			ship[0].harm(scene.level(), 1000, null);
			check(ship[0].isSinking(), "She still floats");
		}).thenIdle(200).thenExecute(() -> {
			check(ship[0].isRemoved() && !scene.player().isPassenger(), "She is still there");
			int found = scene.level().getEntitiesOfClass(ItemEntity.class, scene.around(), i -> i.getItem().is(Items.DIAMOND)).stream().mapToInt(i -> i.getItem().getCount()).sum();
			check(found == 9, "Diamonds: " + found);
			scene.close();
		}).thenSucceed();
	}

	/** From all sides, one after the other. */
	@GameTest(environment = "dfworlds-test:ships_pirates", maxTicks = 9000)
	public void piratesComeAlongsideFromEverywhereAndLoseTheirShip(GameTestHelper helper) {
		Scene scene = prepare(helper, null);
		scene.level().getGameRules().set(WorldSettings.PIRATES, true, scene.level().getServer());
		Ship[] mine = new Ship[1];
		Raider[] raider = new Raider[1];
		var steps = helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper));
		for (int i = 0; i < 6; i++) {
			int from = i * 60;
			steps.thenExecute(() -> {
				mine[0] = scene.ship(ShipKind.COG, 30);
				scene.board(mine[0]);
				double a = Math.toRadians(from + 30);
				raider[0] = Raider.appear(scene.trade(), scene.level(), scene.ports(), new Ports.Gang(6, -1, "HUMAN", "The Gang", 0, 0), ShipKind.COG, 3, mine[0], null, scene.middle().add(-Math.sin(a) * 75, 0, Math.cos(a) * 75));
				check(raider[0] != null && raider[0].crew().size() == 4, "Nobody comes");
			}).thenWaitUntil(() -> helper.assertTrue(raider[0].crew().stream().anyMatch(p -> p.getVehicle() == mine[0]), "Nobody boards from " + from + " degrees: " + raider[0].ship().position().subtract(mine[0].position()) + ", yaw "
				+ raider[0].ship().getYRot() + " against " + mine[0].getYRot())).thenExecute(() -> {
				check(!mine[0].isSinking() && !scene.player().isDeadOrDying(), "They sank what they wanted to rob");
				raider[0].crew().forEach(scene::kill);
			}).thenIdle(5).thenExecute(() -> {
				check(raider[0].isBeaten(), "They are not beaten");
				Ship prize = raider[0].ship();
				check(!prize.isRemoved() && prize.hull().holds().stream().anyMatch(hold -> !hold.isEmpty()), "There is no prize");
				DeckWork.use(prize, scene.level(), scene.player(), prize.hull().find(ShipBlocks.HELM), prize.hull().getBlockState(prize.hull().find(ShipBlocks.HELM)), ItemStack.EMPTY);
				check(prize.captain() == null && scene.player().getUUID().equals(prize.owner()), "The prize is not the winner's");
				scene.player().stopRiding();
				mine[0].discard();
				prize.discard();
			}).thenIdle(5);
		}
		steps.thenExecute(scene::close).thenSucceed();
	}

	private record Trip(Harbor from, Harbor to, io.github.gwmandrona.dfworlds.caravan.Road way) {}

	private static Trip trip(Ports ports, SeaTrade trade) {
		List<Harbor> harbors = ports.harbors().all();
		for (Harbor from : harbors) {
			for (Harbor to : harbors) {
				if (from == to || !ports.isOpen(from.site())) continue;
				var way = trade.way(ports, from, to).join();
				if (way.isPresent() && way.get().length() > 300) return new Trip(from, to, way.get());
			}
		}
		throw new IllegalStateException("No ship can sail between these: " + harbors.stream().map(h -> h.site() + (ports.isOpen(h.site()) ? "" : " (empty)")).toList());
	}

	@GameTest(environment = "dfworlds-test:sea_trade", maxTicks = 6000)
	public void aTradingShipComesInAndPaysHerGuard(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Trip trip = trip(Ports.of(level).orElseThrow(), SeaTrade.of(level));
		Scene scene = prepare(helper, new Vec3(trip.to().worldX(0, 60), 90, trip.to().worldZ(0, 60)));
		Voyage[] voyage = new Voyage[1];
		int[] purse = new int[1];
		helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper)).thenExecute(() -> {
			// The largest that calls at small harbors.
			do {
				SeaData.of(scene.level()).voyages.clear();
				voyage[0] = scene.trade().send(scene.ports(), trip.from(), trip.to(), trip.way(), Math.max(0, trip.way().length() - 110));
			} while (voyage[0].kind != ShipKind.COG);
			scene.go(voyage[0].position().x(), 90, voyage[0].position().z());
		}).thenWaitUntil(() -> helper.assertTrue(scene.trade().crewOf(voyage[0]).isPresent(), "She does not appear")).thenExecute(() -> {
			Crew crew = scene.trade().crewOf(voyage[0]).orElseThrow();
			check(crew.trader().getVehicle() == crew.ship && crew.sailors().size() >= 2, "Sailors: " + crew.sailors().size());
			check(crew.trader().getOffers().size() > 3, "Offers: " + crew.trader().getOffers().size());
			scene.board(crew.ship);
			purse[0] = Money.of(scene.player());
			scene.trade().hire(voyage[0], scene.player());
			voyage[0].raid = -1;
			check(Voyage.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, voyage[0]).flatMap(json -> Voyage.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)).getOrThrow().hired.size() == 1, "The contract is not saved");
		}).thenWaitUntil(() -> helper.assertTrue(voyage[0].isResting(), "Still " + voyage[0].left() + " blocks to go from " + scene.trade().crewOf(voyage[0]).map(c -> c.ship.position() + ", master alive: " + c.trader().isAlive() + ", sailors: " + c.sailors().size()
			+ ", on duty: " + (c.ship.captain() == c) + ", awake: " + scene.level().isPositionEntityTicking(c.ship.blockPosition()) + ", resting: " + voyage[0].rest  + ", ships near: " + scene.level().getEntities(Ship.TYPE, c.ship.getBoundingBox().inflate(20), o -> o != c.ship).size()
			+ ", in the way: " + BlockPos.betweenClosedStream(c.ship.getBoundingBox().inflate(14, 8, 14)).filter(at -> at.getY() >= Shipwright.SEA && !scene.level().getBlockState(at).getCollisionShape(scene.level(), at).isEmpty())
				.limit(5).map(at -> at.toShortString() + " " + scene.level().getBlockState(at).getBlock()).toList()).orElse("afar"))).thenExecute(() -> {
			check(Money.of(scene.player()) >= purse[0] + Coins.silver(10), "The guard was not paid: " + (Money.of(scene.player()) - purse[0]));
			check(scene.player().getVehicle() == scene.trade().crewOf(voyage[0]).orElseThrow().ship, "The guard fell off");
			voyage[0].rest = 5;
		}).thenWaitUntil(() -> helper.assertTrue(voyage[0].homeward && voyage[0].travelled > 90, "She does not sail home: " + voyage[0].travelled)).thenExecute(scene::close).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:sea_robbed", maxTicks = 1500)
	public void sailorsFightRobbersAndAKilledCaptainIsLost(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Trip trip = trip(Ports.of(level).orElseThrow(), SeaTrade.of(level));
		var middle = trip.way().at(trip.way().length() / 2);
		Scene scene = prepare(helper, new Vec3(middle.x(), 90, middle.z()));
		Voyage[] voyage = new Voyage[1];
		Crew[] crew = new Crew[1];
		helper.startSequence().thenWaitUntil(() -> scene.isAwake(helper)).thenExecute(() -> voyage[0] = scene.trade().send(scene.ports(), trip.from(), trip.to(), trip.way(), trip.way().length() / 2))
			.thenWaitUntil(() -> helper.assertTrue(scene.trade().crewOf(voyage[0]).isPresent(), "She does not appear")).thenExecute(() -> {
				crew[0] = scene.trade().crewOf(voyage[0]).orElseThrow();
				scene.board(crew[0].ship);
				SeaTalk.replied(scene.player(), crew[0].trader(), "sea.rob_now");
				check(crew[0].isAtWar() || crew[0].robbed, "They do not mind");
				List.copyOf(crew[0].sailors()).forEach(scene::kill);
				if (crew[0].trader().isAlive()) scene.kill(crew[0].trader());
			}).thenIdle(40).thenExecute(() -> {
				check(!scene.trade().voyages().contains(voyage[0]), "She sails on without anybody");
				check(!crew[0].ship.isRemoved(), "The ship is gone as well");
				scene.close();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:harbor", maxTicks = 1500)
	public void aHarbormasterSellsShipsAndPaysForFreight(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Ports sea = Ports.of(level).orElseThrow();
		Harbor here = sea.harbors().all().stream().filter(h -> sea.isOpen(h.site())).findFirst().orElseThrow(), there = sea.harbors().all().stream().filter(h -> h != here).findFirst().orElseThrow();
		Scene scene = prepare(helper, new Vec3(here.worldX(0, 0), 90, here.worldZ(0, 0)));
		ServerPlayer player = scene.player();
		int[] purse = new int[1];
		scene.go(here.worldX(0, 0) + 0.5, Harbor.LEVEL + 1, here.worldZ(0, 0) + 0.5);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(master(scene) != null, "Nobody runs the harbor")).thenExecute(() -> {
			Harbormaster.replied(player, master(scene), "port.buy.CUTTER");
			check(level.getEntities(Ship.TYPE, scene.around(), s -> true).isEmpty(), "Ships are free");
			Money.give(player, Coins.silver(ShipKind.CUTTER.silver) - Money.of(player));
			Harbormaster.replied(player, master(scene), "port.buy.CUTTER");
			List<? extends Ship> ships = level.getEntities(Ship.TYPE, scene.around(), s -> true);
			check(ships.size() == 1 && player.getUUID().equals(ships.getFirst().owner()) && Money.of(player) == 0, "Ships: " + ships.size() + ", left " + Money.of(player));
			// Half in the hold and the rest in the pockets, and some crates went overboard.
			SeaData.of(level).freight.add(new SeaData.Freight(player.getUUID(), there.site(), here.site(), 40, 100));
			ships.getFirst().hull().holds().getFirst().setItem(0, crates(scene, here, 16));
			player.getInventory().add(crates(scene, here, 14));
			check(Harbormaster.hasFreight(player), "The crates count as freight");
			purse[0] = Money.of(player);
			Harbormaster.replied(player, master(scene), "port.bring");
			check(Money.of(player) - purse[0] == Coins.silver(75), "Paid " + (Money.of(player) - purse[0]));
			check(!Harbormaster.hasFreight(player) && ships.getFirst().hull().holds().getFirst().isEmpty() && SeaData.of(level).freight.isEmpty(), "Some crates stay behind");
			Harbormaster.replied(player, master(scene), "port.bring");
			check(Money.of(player) - purse[0] == Coins.silver(75), "Paid twice");
			master(scene).discard();
			scene.close();
		}).thenSucceed();
	}

	private static ItemStack crates(Scene scene, Harbor to, int count) {
		ItemStack crates = new ItemStack(ShipBlocks.FREIGHT, count);
		crates.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Freight for " + scene.ports().nameOf(to.site())));
		return crates;
	}

	private static Villager master(Scene scene) {
		return scene.level().getEntitiesOfClass(Villager.class, scene.around(), v -> v.isAlive() && v.entityTags().contains("dfworlds.harbormaster")).stream().findFirst().orElse(null);
	}

	@GameTest(environment = "dfworlds-test:treasure", maxTicks = 900)
	public void aMapLeadsToABuriedChest(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Ports ports = Ports.of(level).orElseThrow();
		Vec3 sea = deep(level, ports);
		int[] at = null;
		for (long seed = 0; seed < 8 && at == null; seed++) at = Treasures.hideout(ports, (int) sea.x, (int) sea.z, seed);
		check(at != null, "Nowhere to bury anything");
		int x = at[0], z = at[1];
		Scene scene = prepare(helper, new Vec3(x, 90, z));
		ItemStack map = Treasures.map(level, x, z, "Black Olm");
		check(map.is(Items.FILLED_MAP) && map.getHoverName().getString().contains("Black Olm"), "This is no map: " + map);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(SeaData.of(level).treasure.isEmpty(), "Nothing is buried")).thenExecute(() -> {
			int ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z)).getY() - 1;
			check(level.getBlockState(new BlockPos(x, ground, z)).is(Blocks.RED_SAND), "There is no cross");
			check(level.getBlockEntity(new BlockPos(x, ground - 3, z)) instanceof ChestBlockEntity box && box.countItem(Items.GOLD_INGOT) > 0, "There is no chest");
			scene.close();
		}).thenSucceed();
	}
}
