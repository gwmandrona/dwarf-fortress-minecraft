package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.creature.TribeLaw;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.smithing.Veins;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Meets the peoples and the beasts of the caverns. Each test about a tribe has one of its own, because they never forget. */
public class CavernGameTest {
	private record Visit(ServerLevel level, DfTerrain terrain, Tribe tribe, ServerPlayer player) {
		TribeData.Fate fate() {
			return TribeData.of(level).fate(tribe.key());
		}

		TribeData.Tie tie() {
			return Tribes.tie(level, tribe, player);
		}

		Mob elder() {
			return Tribes.people(level, tribe).stream().filter(mob -> mob.getName().getString().endsWith("Elder")).findFirst().orElseThrow();
		}

		void standBeside(Mob mob) {
			player.teleportTo(mob.getX() + 1, mob.getY(), mob.getZ());
		}

		void leave() {
			player.discard();
			land(level, tribe, false);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static ServerLevel export(GameTestHelper helper) {
		return helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
	}

	private static void land(ServerLevel level, Tribe tribe, boolean loaded) {
		for (int x = tribe.x() - 32 >> 4; x <= tribe.x() + 32 >> 4; x++) {
			for (int z = tribe.z() - 32 >> 4; z <= tribe.z() + 32 >> 4; z++) {
				level.setChunkForced(x, z, loaded);
			}
		}
	}

	/** Brings a player to the first tribe that fits. */
	private static Visit visit(GameTestHelper helper, Predicate<Tribe> wanted) {
		ServerLevel level = export(helper);
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		for (int layer = 0; layer < 3; layer++) {
			for (int[] cell : Tribe.cellsNear(0, 0, 1500)) {
				Tribe tribe = Tribes.in(level, terrain, layer, cell[0], cell[1]).orElse(null);
				if (tribe == null || !wanted.test(tribe) || TribeData.of(level).fate(tribe.key()) != null) {
					continue;
				}
				land(level, tribe, true);
				ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
				player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
				BlockPos fire = Tribes.fireOf(tribe);
				player.teleportTo(level, fire.getX() + 2.5, fire.getY() + 1, fire.getZ() + 0.5, Set.of(), 0, 0, false);
				return new Visit(level, terrain, tribe, player);
			}
		}
		throw new IllegalStateException("No such tribe");
	}

	/** Waits until the camp stands and everyone is there. */
	private static void onceSettled(GameTestHelper helper, Visit visit, Runnable then) {
		helper.succeedWhen(() -> {
			// The world grows here while the test runs, so this can take a while.
			helper.assertTrue(visit.fate() != null, "They have not settled yet");
			helper.assertTrue(visit.fate().camp, "Something was in their way at " + visit.tribe);
			helper.assertTrue(Tribes.people(visit.level, visit.tribe).size() == visit.tribe.size(), "Not everyone is there: " + Tribes.people(visit.level, visit.tribe).size());
			then.run();
			visit.leave();
		});
	}

	private static ItemStack hold(ServerPlayer player, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return stack;
	}

	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns")
	public void aWaryTribeCanBeWonOver(GameTestHelper helper) {
		Visit visit = visit(helper, tribe -> tribe.layer() == 0 && tribe.temper() == Tribe.Temper.WARY);
		onceSettled(helper, visit, () -> {
			ServerPlayer player = visit.player;
			check(visit.level.getBlockState(Tribes.fireOf(visit.tribe)).getBlock() instanceof CampfireBlock, "No fire");
			Mob elder = visit.elder();
			check(visit.tribe.people() == CavernBodies.peopleOf(elder), "The elder is one of another people");
			visit.standBeside(elder);
			check(!Tribes.isEnemy(player, visit.tribe.key()), "They attack a stranger");
			// They do not trade yet.
			Tribes.replied(player, elder, "tribe.trade");
			check(!(player.containerMenu instanceof MerchantMenu), "They trade with a stranger");
			ItemStack ingots = hold(player, new ItemStack(Items.IRON_INGOT, 10));
			for (int gift = 0; gift < 10 && visit.tie().trust < Trust.TRADES; gift++) {
				Tribes.replied(player, elder, "tribe.gift");
			}
			check(visit.tie().trust >= Trust.TRADES && ingots.getCount() >= 7, "Trust is " + visit.tie().trust + ", with " + ingots.getCount() + " ingots left");
			Tribes.replied(player, elder, "tribe.trade");
			check(player.containerMenu instanceof MerchantMenu, "They do not trade");
			MerchantMenu menu = (MerchantMenu) player.containerMenu;
			var offer = menu.getOffers().getFirst();
			menu.getSlot(0).set(offer.getCostA().copy());
			check(ItemStack.isSameItem(menu.getSlot(2).getItem(), offer.getResult()), "The trade gives " + menu.getSlot(2).getItem());
			menu.quickMoveStack(player, 2);
			check(player.getInventory().countItem(offer.getResult().getItem()) == offer.getResult().getCount(), "Nothing was traded");
			check(visit.fate().sold.getFirst() == 1, "The tribe has not noted it: " + visit.fate().sold);
			player.closeContainer();
			// What is sold stays sold when they are asked again.
			Tribes.replied(player, elder, "tribe.trade");
			check(((MerchantMenu) player.containerMenu).getOffers().getFirst().getUses() == 1, "Their stock came back at once");
			player.closeContainer();
		});
	}

	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns")
	public void aFierceTribeAttacksWhoeverBringsNothing(GameTestHelper helper) {
		Visit visit = visit(helper, tribe -> tribe.layer() == 1 && tribe.temper() == Tribe.Temper.FIERCE);
		onceSettled(helper, visit, () -> {
			ServerPlayer player = visit.player;
			check(Tribes.isEnemy(player, visit.tribe.key()), "They like strangers");
			helper.assertTrue(Tribes.people(visit.level, visit.tribe).stream().anyMatch(mob -> mob.getTarget() == player), "Nobody attacks");
			check(!TribeLaw.isFriend(player, visit.tribe.key()), "They call an enemy a friend");
			hold(player, new ItemStack(Items.IRON_INGOT));
			check(!Tribes.isEnemy(player, visit.tribe.key()), "A gift does not calm them");
		});
	}

	/** Sculk and sulfur grow in caves by themselves, and hold data as chests do. */
	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns")
	public void onlyPlayersKeepACampAway(GameTestHelper helper) {
		ServerLevel level = export(helper);
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		// Far from the tribes that the other tests visit.
		Tribe tribe = Tribe.cellsNear(0, 3000, 1500).stream().flatMap(cell -> Tribes.in(level, terrain, 1, cell[0], cell[1]).stream()).findFirst().orElseThrow();
		land(level, tribe, true);
		helper.succeedWhen(() -> {
			helper.assertTrue(CampBuilder.isLoaded(level, tribe), "Loading");
			BlockPos spot = Tribes.fireOf(tribe).above(3);
			check(CampBuilder.isFree(level, tribe, terrain), "No room for " + tribe);
			for (Block wild : List.of(Blocks.SCULK_SENSOR, Blocks.SCULK_CATALYST, Blocks.SCULK_SHRIEKER, Blocks.POTENT_SULFUR)) {
				level.setBlockAndUpdate(spot, wild.defaultBlockState());
				check(CampBuilder.isFree(level, tribe, terrain), wild + " keeps them away");
			}
			level.setBlockAndUpdate(spot, Blocks.BARREL.defaultBlockState());
			check(!CampBuilder.isFree(level, tribe, terrain), "They build over a barrel");
			level.setBlockAndUpdate(spot, Blocks.AIR.defaultBlockState());
			land(level, tribe, false);
		});
	}

	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns")
	public void nobodyForgetsABlowOrATheft(GameTestHelper helper) {
		Visit visit = visit(helper, tribe -> tribe.layer() == 2 && tribe.temper() != Tribe.Temper.FIERCE);
		onceSettled(helper, visit, () -> {
			ServerPlayer player = visit.player;
			Mob elder = visit.elder();
			BlockPos stores = CampBuilder.at(Camp.of(visit.tribe, visit.terrain).stores());
			check(visit.level.getBlockState(stores).is(Blocks.BARREL), "No stores at " + stores);
			visit.tie().trust = 30;
			player.teleportTo(stores.getX() + 0.5, stores.getY() + 1, stores.getZ() + 0.5);
			elder.teleportTo(stores.getX() + 0.5, stores.getY() + 1, stores.getZ() + 0.5);
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(stores), Direction.UP, stores, false);
			check(UseBlockCallback.EVENT.invoker().interact(player, visit.level, InteractionHand.MAIN_HAND, hit) == InteractionResult.FAIL, "Anyone can open their stores");
			check(visit.tie().trust == 30, "Looking costs trust");
			player.setShiftKeyDown(true);
			check(UseBlockCallback.EVENT.invoker().interact(player, visit.level, InteractionHand.MAIN_HAND, hit) != InteractionResult.FAIL, "Nobody can rob them");
			check(visit.tie().trust == 30 + Trust.ROBBED && Tribes.isEnemy(player, visit.tribe.key()), "They do not mind a thief");
			visit.tie().angryUntil = 0;
			visit.tie().trust = 30;
			elder.setTarget(null);
			player.attack(elder);
			check(visit.tie().trust == 30 + Trust.HIT && Tribes.isEnemy(player, visit.tribe.key()), "They do not mind a blow: " + visit.tie().trust);
			elder.kill(visit.level);
			check(visit.fate().alive == visit.tribe.size() - 1, "They have not noticed that the elder died");
		});
	}

	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns")
	public void whoeverSlaysTheBeastIsAFriend(GameTestHelper helper) {
		Visit visit = visit(helper, tribe -> tribe.layer() == 0 && tribe.temper() == Tribe.Temper.FRIENDLY);
		boolean[] sent = {false};
		helper.succeedWhen(() -> {
			helper.assertTrue(visit.fate() != null && visit.fate().camp && Tribes.people(visit.level, visit.tribe).size() == visit.tribe.size(), "They have not settled");
			ServerPlayer player = visit.player;
			if (!sent[0]) {
				Mob elder = visit.elder();
				visit.standBeside(elder);
				Tribes.replied(player, elder, "tribe.trouble");
				Tribes.replied(player, elder, "tribe.hunt");
				check(visit.fate().hunt != null, "There is no beast");
				check(MapMarkers.of(visit.level).of(player.getUUID()).size() == 2, "The map shows " + MapMarkers.of(visit.level).of(player.getUUID()));
				BlockPos lair = visit.fate().hunt.lair;
				for (int x = lair.getX() - 16 >> 4; x <= lair.getX() + 16 >> 4; x++) {
					for (int z = lair.getZ() - 16 >> 4; z <= lair.getZ() + 16 >> 4; z++) visit.level.setChunkForced(x, z, true);
				}
				player.teleportTo(lair.getX() + 0.5, lair.getY(), lair.getZ() + 0.5);
				sent[0] = true;
			}
			helper.assertTrue(visit.fate().hunt.awake, "The beast is not at home");
			List<Mob> beasts = visit.level.getEntitiesOfClass(Mob.class, new AABB(visit.fate().hunt.lair).inflate(40), mob -> mob.entityTags().contains("dfworlds.terror." + visit.tribe.key()));
			// Awake, but its chunk may not have loaded it yet. Without this check, the whole server would stop.
			helper.assertTrue(!beasts.isEmpty(), "The beast is not to be seen");
			Mob beast = beasts.getFirst();
			int before = visit.tie().trust;
			beast.kill(visit.level);
			check(visit.fate().hunt.done && visit.tie().trust == before + Trust.TERROR_SLAIN, "Nobody is grateful");
			check(MapMarkers.of(visit.level).of(player.getUUID()).size() == 1, "The lair is still on the map");
			check(TribeLaw.isFriend(player, visit.tribe.key()), "They are no friends yet: " + visit.tie().trust);
			visit.leave();
		});
	}

	@GameTest(maxTicks = 100)
	public void everyBeastHasABody(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		for (CavernBeast beast : CavernBeast.values()) {
			Mob mob = CavernBodies.spawnBeast(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)), beast);
			check(mob != null, "No " + beast);
			double[] size = CavernBodies.sizeOf(beast);
			check(CavernBodies.beastOf(mob) == beast && Math.abs(mob.getBbHeight() - size[1]) < size[1] * 0.35, beast + " is " + mob.getBbHeight() + " high, not " + size[1]);
			check(beast.title().isEmpty() || mob.getName().getString().equals(beast.title()), "It is called " + mob.getName().getString());
			check(mob.getHealth() == mob.getMaxHealth(), beast + " is born hurt");
			mob.discard();
		}
		helper.succeed();
	}

	/** The creatures come, and they fit where they are. With the setting off, none do. */
	@GameTest(maxTicks = 20_000, environment = "dfworlds-test:caverns_quiet")
	public void everyLayerHasItsOwnBeasts(GameTestHelper helper) {
		ServerLevel level = export(helper);
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		// Without the rule nobody comes by themselves, so the test can count.
		level.getGameRules().set(WorldSettings.CAVERN_CREATURES, false, level.getServer());
		int[][] spots = new int[3][];
		for (int layer = 0; layer < 3; layer++) {
			for (int x = 400; spots[layer] == null; x += 7) {
				if (terrain.cavernFloor(layer, x, 300).isPresent() && terrain.cavernHeight(layer, x, 300) > 8) spots[layer] = new int[] {x, 300};
			}
			for (int x = spots[layer][0] - 64 >> 4; x <= spots[layer][0] + 64 >> 4; x++) {
				for (int z = 300 - 64 >> 4; z <= 300 + 64 >> 4; z++) level.setChunkForced(x, z, true);
			}
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
		int[] layer = {0};
		helper.succeedWhen(() -> {
			while (layer[0] < 3) {
				int[] spot = spots[layer[0]];
				int floor = terrain.cavernFloor(layer[0], spot[0], spot[1]).orElseThrow();
				helper.assertTrue(level.areEntitiesLoaded(ChunkPos.pack(spot[0] >> 4, spot[1] >> 4)), "Loading");
				player.teleportTo(level, spot[0] + 0.5, floor + 1, spot[1] + 0.5, Set.of(), 0, 0, false);
				Set<CavernBeast> seen = EnumSet.noneOf(CavernBeast.class);
				for (int turn = 0; turn < 600; turn++) {
					List<Mob> group = CavernLife.populate(player, terrain);
					for (Mob mob : group) {
						CavernBeast beast = CavernBodies.beastOf(mob);
						seen.add(beast);
						check(beast.livesIn(layer[0]), beast + " in layer " + layer[0]);
						check(level.noCollision(mob), beast + " stands in a wall at " + mob.position());
						check(mob.distanceTo(player) > 15, beast + " appears right beside the player");
						mob.discard();
					}
				}
				check(seen.size() >= 4, "Only " + seen + " in layer " + layer[0]);
				layer[0]++;
			}
			level.getGameRules().set(WorldSettings.CAVERN_CREATURES, true, level.getServer());
			player.discard();
		});
	}

	@GameTest(maxTicks = 100)
	public void cropsSpreadInTheDark(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		for (String name : new String[] {"plump_helmet", "cave_wheat", "sweet_pod", "pig_tail", "dimple_cup", "quarry_bush"}) {
			Block crop = Block.byItem(CavernPlants.item(name));
			check(crop != Blocks.AIR, name + " cannot be planted");
			helper.setBlock(3, 1, 3, Blocks.MUD);
			check(crop.defaultBlockState().canSurvive(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3))), name + " does not grow on mud");
			helper.setBlock(3, 1, 3, Blocks.STONE);
			check(!crop.defaultBlockState().canSurvive(helper.getLevel(), helper.absolutePos(new BlockPos(3, 2, 3))), name + " grows on stone");
		}
		// A closed, dark box with a floor of mud.
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				for (int y = 1; y < 6; y++) {
					boolean wall = x == 0 || z == 0 || x == 7 || z == 7 || y == 5;
					helper.setBlock(x, y, z, y == 1 ? Blocks.MUD : wall ? Blocks.STONE : Blocks.AIR);
				}
			}
		}
		Block crop = Block.byItem(CavernPlants.item("plump_helmet"));
		BlockPos first = helper.absolutePos(new BlockPos(3, 2, 3));
		helper.setBlock(3, 2, 3, crop);
		helper.runAfterDelay(20, () -> {
			for (int tick = 0; tick < 3000; tick++) {
				helper.getLevel().getBlockState(first).randomTick(helper.getLevel(), first, helper.getLevel().getRandom());
			}
			long count = BlockPos.betweenClosedStream(first.offset(-3, -1, -3), first.offset(3, 2, 3)).filter(pos -> helper.getLevel().getBlockState(pos).is(crop)).count();
			check(count >= 4 && count <= 7, "One plant became " + count);
			helper.succeed();
		});
	}

	/** Land from before there were trees below gets them, but not where people live. */
	@GameTest(maxTicks = 400)
	public void oldCavernsGrow(GameTestHelper helper) {
		ServerLevel level = export(helper);
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		int found = 0;
		for (int chunkX = -40; found < 3 && chunkX < 0; chunkX++) {
			List<DfTerrain.Change> growth = terrain.newGrowth(chunkX, 30);
			if (growth.size() < 20) {
				continue;
			}
			found++;
			var chunk = level.getChunk(chunkX, 30);
			check(Veins.isDone(chunk), "New land is taken for old land");
			long there = growth.stream().filter(change -> chunk.getBlockState(new BlockPos(change.x(), change.y(), change.z()))
				== DfChunkGenerator.stateOf(change.now())).count();
			check(there > growth.size() * 0.9, "Only " + there + " of " + growth.size() + " blocks grew in new land");
		}
		check(found == 3, "Only " + found + " chunks with plants");
		helper.succeed();
	}
}
