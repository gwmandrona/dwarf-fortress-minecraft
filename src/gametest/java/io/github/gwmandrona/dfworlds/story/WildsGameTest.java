package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.wilds.Game;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import io.github.gwmandrona.dfworlds.wilds.Look;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lets land turn evil, be hunted on and heal in a real level, and looks at every block. */
public class WildsGameTest {
	private static final int CHUNKS = 2, UP = 40;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void force(ServerLevel level, BlockPos middle, int chunks, boolean on) {
		for (int x = -chunks; x <= chunks; x++) {
			for (int z = -chunks; z <= chunks; z++) {
				level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, on);
				if (on) level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
			}
		}
	}

	private static Map<BlockPos, BlockState> picture(ServerLevel level, BlockPos middle) {
		Map<BlockPos, BlockState> picture = new HashMap<>();
		int reach = CHUNKS * 16 - 8;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -20, -reach), middle.offset(reach, UP, reach))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) picture.put(pos.immutable(), state);
		}
		return picture;
	}

	private static List<BlockPos> differences(Map<BlockPos, BlockState> before, Map<BlockPos, BlockState> after) {
		var all = new java.util.HashSet<>(before.keySet());
		all.addAll(after.keySet());
		return all.stream().filter(pos -> !isSame(before.get(pos), after.get(pos))).toList();
	}

	/** Grass that is covered dies, and leaves count how far their tree is. The game does that by itself. */
	private static boolean isSame(BlockState one, BlockState other) {
		return one == other || one != null && other != null && (one.getBlock() == other.getBlock() && one.is(BlockTags.LEAVES) || one.is(Blocks.GRASS_BLOCK) && other.is(Blocks.DIRT));
	}

	/** Tests run many times as fast as the game, which leaves no time for the threads that work out the land. */
	private static boolean isDone(ServerLevel level, BlockPos middle) {
		if (WildsScenes.isDone(level, middle, CHUNKS)) return true;
		try {
			Thread.sleep(5);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return false;
	}

	/** What became of what, the most common changes first. */
	private static String summary(Map<BlockPos, BlockState> before, Map<BlockPos, BlockState> after) {
		Map<String, Integer> counts = new HashMap<>();
		differences(before, after).forEach(pos -> counts.merge(name(before.get(pos)) + " > " + name(after.get(pos)), 1, Integer::sum));
		return counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(25).toList().toString();
	}

	private static String name(BlockState state) {
		return state == null ? "air" : BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
	}

	private static long count(Map<BlockPos, BlockState> picture, Block block) {
		return picture.values().stream().filter(state -> state.is(block)).count();
	}

	@GameTest(environment = "dfworlds-test:wilds", maxTicks = 10_000)
	public void landWithersAndHealsButNotAroundAHouse(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		// Leaves that wither by themselves would only confuse this.
		int growth = level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
		level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, level.getServer());
		BlockPos middle = WildsScenes.land(level, biome -> biome.contains("forest") || biome.contains("taiga"), tile -> true);
		Coord tile = Landscape.tileAt(level, middle.getX(), middle.getZ());
		force(level, middle, CHUNKS + 2, true);
		BlockPos house = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, middle.offset(4, 0, 4));
		Map<BlockPos, BlockState> before = new HashMap<>(), withered = new HashMap<>(), hunted = new HashMap<>();
		BlockPos[] own = {null};
		// Another test may have left its marks here.
		Landscape.show(level, Look.AS_EXPORTED);
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "The land is not as it was"))
			.thenExecute(() -> {
				// A small house of dirt. Nothing about it is made of what the skills keep track of.
				for (int up = 0; up < 3; up++) {
					for (int side = 0; side < 4; side++) level.setBlockAndUpdate(house.offset(side, up, 0), Blocks.DIRT.defaultBlockState());
				}
				before.putAll(picture(level, middle));
				Landscape.show(level, new Look(Map.of(tile, true), Map.of()));
			})
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "The land does not wither"))
			.thenExecute(() -> {
				withered.putAll(picture(level, middle));
				List<BlockPos> changed = differences(before, withered);
				System.out.println("Withered: " + changed.size() + " of " + before.size() + " blocks, " + summary(before, withered));
				check(changed.size() > 1000, "Only " + changed.size() + " blocks withered");
				check(count(withered, Blocks.PALE_OAK_LEAVES) > 100 && count(withered, Blocks.PALE_OAK_LOG) > 10, "The trees are not dead");
				check(count(withered, Blocks.SOUL_SOIL) > 5, "The soil is not tainted");
				List<BlockPos> near = changed.stream().filter(pos -> pos.getX() >= house.getX() - 8 && pos.getX() <= house.getX() + 11 && Math.abs(pos.getZ() - house.getZ()) <= 8).toList();
				check(near.isEmpty(), "The land around the house changed: " + near.stream().limit(20).map(pos -> pos.subtract(house).toShortString() + " " + before.get(pos) + " > " + withered.get(pos)).toList());
				check(level.getBiome(middle.offset(-20, 0, -20)).unwrapKey().orElseThrow().identifier().getPath().equals("pale_garden"), "The biome is the old one");
				check(!level.getBiome(house).unwrapKey().orElseThrow().identifier().getPath().equals("pale_garden"), "The biome of the house changed");
				own[0] = withered.entrySet().stream().filter(e -> e.getValue().is(Blocks.PALE_OAK_LOG)).map(Map.Entry::getKey).findFirst().orElseThrow();
				level.setBlock(own[0], Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				Landscape.show(level, new Look(Map.of(), Map.of(tile, Look.Marks.CLAWED)));
			})
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "The land does not turn into a hunting ground"))
			.thenExecute(() -> {
				hunted.putAll(picture(level, middle));
				check(count(hunted, Blocks.PALE_OAK_LEAVES) == count(before, Blocks.PALE_OAK_LEAVES), "Dead leaves are left");
				long bare = hunted.values().stream().filter(state -> state.getBlock().toString().contains("stripped_")).count();
				System.out.println("Hunted: " + differences(before, hunted).size() + " blocks, " + bare + " clawed trunks, " + count(hunted, Blocks.BONE_BLOCK) + " bones, " + summary(before, hunted));
				check(bare > 3 && count(hunted, Blocks.COARSE_DIRT) > count(before, Blocks.COARSE_DIRT) + 20, "The beast left no marks");
				Landscape.show(level, Look.AS_EXPORTED);
			})
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "The land does not recover"))
			.thenExecute(() -> {
				Map<BlockPos, BlockState> after = picture(level, middle);
				List<BlockPos> left = differences(before, after);
				System.out.println("Left: " + left.stream().limit(20).map(pos -> pos.toShortString() + " " + before.get(pos) + " > " + after.get(pos)).toList());
				check(!after.containsKey(own[0]), "The trunk that a player felled is back");
				check(left.size() <= 4, left.size() + " blocks are not as they were");
				check(!level.getBiome(middle.offset(-20, 0, -20)).unwrapKey().orElseThrow().identifier().getPath().equals("pale_garden"), "The land is still pale");
				level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, growth, level.getServer());
				force(level, middle, CHUNKS + 2, false);
				LivingGameTest.startOverWithoutDeeds(level);
			})
			.thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:wilds_beast", maxTicks = 3000)
	public void aBeastComesAndItsLandIsFreeOnceItIsDead(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		MinecraftServer server = level.getServer();
		LivingGameTest.startOverWithoutDeeds(level);
		level.getGameRules().set(HistoryRules.WILD_LANDS, true, server);
		level.getGameRules().set(WorldSettings.PROWLERS, true, server);
		BlockPos middle = WildsScenes.land(level, biome -> biome.contains("plains") || biome.contains("savanna") || biome.contains("forest"), tile -> true);
		force(level, middle, 3, true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, net.minecraft.world.effect.MobEffectInstance.INFINITE_DURATION, 4));
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, middle);
		player.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
		check(WildsScenes.shift(player, "beast"), "No beast takes the land");
		Coord tile = Landscape.tileAt(level, middle.getX(), middle.getZ());
		int beast = WildsScenes.living(level).wilds().now().claimOf(tile).orElseThrow().beast();
		check(Landscape.isHunted(level, tile), "The land does not show it");
		check(Game.pressureAt(level, middle) >= 60, "Animals are not scarce where a beast hunts");
		check(!Landscape.isSettled(level, middle, 24), "Wild land looks like a camp");
		// Nature leaves loose stones, and people build with the same ones.
		List<BlockPos> stones = new java.util.ArrayList<>();
		for (int i = 0; i < 12; i++) stones.add(level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, middle.offset(i - 6, 0, 9)));
		stones.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.MOSSY_COBBLESTONE.defaultBlockState()));
		check(!Landscape.isSettled(level, middle, 24), "Loose stones look like a camp");
		stones.forEach(pos -> EverydaySkills.placed(level, pos, level.getBlockState(pos)));
		check(Landscape.isSettled(level, middle, 24), "Walls of stone do not look like a camp");
		stones.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
		Mob[] first = {null};
		helper.startSequence()
			.thenExecute(() -> check(WildsScenes.hunt(player), "The beast does not come"))
			.thenWaitUntil(() -> helper.assertTrue(WildsScenes.hunter(level) != null, "The beast is not here"))
			.thenExecute(() -> {
				first[0] = WildsScenes.hunter(level);
				check(Inhabitants.figureId(first[0]) == beast, "Another beast came");
				check(first[0].distanceTo(player) > 20, "It came out of nowhere");
				// Nobody is left to hunt.
				player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
			})
			.thenWaitUntil(() -> helper.assertTrue(first[0].isRemoved() && WildsScenes.hunter(level) == null, "It does not go home"))
			.thenExecute(() -> {
				player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				check(!Landscape.isSettled(level, middle, 24), "The traces of a beast look like a camp");
				check(WildsScenes.hunt(player), "It does not come again");
			})
			.thenWaitUntil(() -> helper.assertTrue(WildsScenes.hunter(level) != null, "The beast is not here again"))
			.thenExecute(() -> {
				WildsScenes.hunter(level).hurtServer(level, level.damageSources().playerAttack(player), 10_000);
				check(StoryData.of(level).isGone(beast), "Nobody wrote down that it is dead");
				check(!Landscape.isHunted(level, tile), "Its land is not free");
				check(Game.pressureAt(level, middle) == 0, "Animals are still scarce");
				WildsScenes.living(level).passNow(1);
				check(WildsScenes.living(level).wilds().now().claimOf(tile).map(claim -> claim.beast() != beast).orElse(true), "History gave it back its land");
				server.getPlayerList().remove(player);
				quiet(level);
				force(level, middle, 3, false);
				LivingGameTest.startOverWithoutDeeds(level);
			})
			.thenSucceed();
	}

	private static void quiet(ServerLevel level) {
		level.getGameRules().set(HistoryRules.WILD_LANDS, false, level.getServer());
		level.getGameRules().set(WorldSettings.PROWLERS, false, level.getServer());
	}

	@GameTest(environment = "dfworlds-test:wilds_evil", maxTicks = 600)
	public void theDeadThatFallDriveEvilOut(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		level.getGameRules().set(HistoryRules.WILD_LANDS, true, level.getServer());
		BlockPos middle = WildsScenes.land(level, biome -> !biome.contains("ocean"), tile -> !WildsScenes.living(level).story().world().tile(tile.x(), tile.y()).isEvil());
		force(level, middle, 1, true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, middle);
		player.teleportTo(level, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
		Coord tile = Landscape.tileAt(level, middle.getX(), middle.getZ());
		check(WildsScenes.shift(player, "evil"), "The land does not turn evil");
		LivingWorld living = WildsScenes.living(level);
		check(living.story().world().tile(tile.x(), tile.y()).isEvil(), "History does not know that it is evil");
		for (int i = 0; i < Wilds.CLEANSED; i++) {
			check(living.story().world().tile(tile.x(), tile.y()).isEvil(), "It was driven out by " + i);
			Zombie zombie = EntityTypes.ZOMBIE.create(level, null, ground, EntitySpawnReason.EVENT, false, false);
			level.addFreshEntity(zombie);
			zombie.hurtServer(level, level.damageSources().playerAttack(player), 10_000);
		}
		living.catchUp();
		check(!living.story().world().tile(tile.x(), tile.y()).isEvil(), "The land is still evil");
		var last = living.since().getLast();
		check(new Teller(living.story().history()).tell(last).orElse("").contains("drove the evil"), "History does not say who did it");
		level.getServer().getPlayerList().remove(player);
		quiet(level);
		force(level, middle, 1, false);
		LivingGameTest.startOverWithoutDeeds(level);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:wilds_game")
	public void onlyWildAnimalsCountAsHunted(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		check(CreatureModule.isDfLevel(level), "Not a level for this test");
		level.getGameRules().set(HistoryRules.WILD_LANDS, true, level.getServer());
		Game.recover(level);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		BlockPos here = helper.absolutePos(new BlockPos(2, 1, 2));
		for (int i = 0; i < 20; i++) {
			kill(helper, player, false);
		}
		check(Game.pressureAt(level, here) == 0, "Someone's cattle counted as hunted");
		for (int i = 0; i < 14; i++) kill(helper, player, true);
		double pressure = Game.pressureAt(level, here);
		check(pressure > 80 && pressure < 90, "The land is hunted by " + pressure);
		level.getGameRules().set(HistoryRules.WILD_LANDS, false, level.getServer());
		check(Game.pressureAt(level, here) == 0, "Turning it off does not help");
		Game.recover(level);
		level.getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	private static void kill(GameTestHelper helper, ServerPlayer player, boolean wild) {
		Cow cow = EntityTypes.COW.create(helper.getLevel(), null, helper.absolutePos(new BlockPos(2, 1, 2)), EntitySpawnReason.NATURAL, false, false);
		helper.getLevel().addFreshEntity(cow);
		Wildlife.setWild(cow, wild);
		cow.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1000);
	}
}
