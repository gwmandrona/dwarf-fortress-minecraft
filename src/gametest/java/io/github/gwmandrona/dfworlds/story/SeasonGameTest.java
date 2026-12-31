package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.season.Act;
import io.github.gwmandrona.dfworlds.season.Farming;
import io.github.gwmandrona.dfworlds.season.Festival;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;

/** Lets a year go by over land that somebody lives on, and celebrates in a town. */
public class SeasonGameTest {
	private static final int CHUNKS = 1, REACH = 22;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static Map<BlockPos, BlockState> picture(ServerLevel level, BlockPos middle) {
		Map<BlockPos, BlockState> picture = new HashMap<>();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-REACH, -16, -REACH), middle.offset(REACH, 40, REACH))) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir()) picture.put(pos.immutable(), state);
		}
		return picture;
	}

	private static boolean isDone(ServerLevel level, BlockPos middle) {
		for (int x = -CHUNKS - 1; x <= CHUNKS + 1; x++) {
			for (int z = -CHUNKS - 1; z <= CHUNKS + 1; z++) {
				var chunk = level.getChunkSource().getChunkNow((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
				if (chunk == null || !Seasons.isDone(level, chunk)) return false;
			}
		}
		return true;
	}

	private static long snow(Map<BlockPos, BlockState> picture) { return picture.values().stream().filter(s -> s.is(Blocks.SNOW)).count(); }

	private static int grow(ServerLevel level, BlockPos crop) {
		level.setBlock(crop, Blocks.WHEAT.defaultBlockState(), 2);
		// Wheat grows in one tick of seven here. With only 60 ticks, about one run in 170 came out too short.
		for (int i = 0; i < 300; i++) level.getBlockState(crop).randomTick(level, crop, level.getRandom());
		return level.getBlockState(crop).getValue(CropBlock.AGE);
	}

	@GameTest(environment = "dfworlds-test:seasons", maxTicks = 20_000)
	public void snowComesAndGoesAndNothingElseChanges(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		int growth = level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
		level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, level.getServer());
		level.getGameRules().set(HistoryRules.SEASONS, true, level.getServer());
		BlockPos middle = WildsScenes.land(level, biome -> biome.contains("plains") || biome.equals("minecraft:forest") || biome.contains("meadow"), tile -> true);
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, true);
				level.getChunk((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z);
			}
		}
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, middle.getX(), middle.getZ()) + 12;
		// High above the land: a floor of planks with snow of the player's own, a pond, a field, and a field under glass.
		BlockPos floor = middle.atY(top);
		for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-10, -1, -10), floor.offset(10, 0, 10))) level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
		for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-10, 0, -10), floor.offset(-4, 0, 10))) level.setBlock(pos, Blocks.OAK_PLANKS.defaultBlockState(), 2);
		for (BlockPos pos : BlockPos.betweenClosed(floor.offset(4, 0, 4), floor.offset(8, 0, 8))) level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
		BlockPos own = floor.offset(-7, 1, 0), torch = floor.offset(-7, 1, 8), field = floor.offset(0, 1, 0), glass = floor.offset(0, 1, 3);
		level.setBlock(own, Blocks.SNOW.defaultBlockState(), 2);
		level.setBlock(torch, Blocks.TORCH.defaultBlockState(), 2);
		for (BlockPos crop : new BlockPos[] {field, glass}) {
			level.setBlock(crop.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7), 2);
			level.setBlock(crop, Blocks.WHEAT.defaultBlockState(), 2);
			level.setBlock(crop.above(4), Blocks.GLOWSTONE.defaultBlockState(), 2);
		}
		level.setBlock(field.above(4), Blocks.AIR.defaultBlockState(), 2);
		level.setBlock(glass.above(2), Blocks.GLASS.defaultBlockState(), 2);
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		check(living.canGoOn(), "No history");
		Map<BlockPos, BlockState> before = new HashMap<>();
		ServerPlayer[] watcher = new ServerPlayer[1];
		helper.startSequence().thenIdle(40)
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "The chunks are not ready"))
			.thenExecute(() -> {
				check(StoryModule.moment(level).orElseThrow().season() == Season.SPRING, "It is " + StoryModule.moment(level));
				before.putAll(picture(level, middle));
				check(snow(before) == 1, "Snow in spring: " + snow(before));
				living.passNow(3);
			}).thenIdle(40)
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "It is still snowing"))
			.thenExecute(() -> {
				check(Seasons.is(level, Season.WINTER), "No winter");
				Map<BlockPos, BlockState> white = picture(level, middle);
				check(snow(white) > 800, "Only " + snow(white) + " spots are white");
				check(white.get(floor.offset(-9, 1, -5)) != null && white.get(floor.offset(-9, 1, -5)).is(Blocks.SNOW), "No snow on the planks");
				check(white.get(torch).is(Blocks.TORCH) && white.get(torch.east()) == null, "Snow beside a torch");
				check(level.getBlockState(field).is(Blocks.WHEAT) && level.getBlockState(floor.offset(6, 0, 6)).is(Blocks.WATER), "The field or its water is gone");
				before.forEach((pos, state) -> check(white.containsKey(pos) && white.get(pos).getBlock() == state.getBlock() || state.is(Blocks.WATER), "Winter took " + state + " at " + pos));
				check(Farming.rests(level, field) && !Farming.rests(level, glass), "The wrong field rests");
				int outside = grow(level, field), inside = grow(level, glass);
				check(outside == 0 && inside > 2, "Grown " + outside + " outside and " + inside + " under glass");
				level.setBlock(field, before.get(field), 2);
				level.setBlock(glass, before.get(glass), 2);
				Biome.Precipitation sky = Seasons.precipitation(level, middle, Biome.Precipitation.RAIN);
				check(sky == Biome.Precipitation.SNOW, "It rains in winter");
				// This time, somebody watches.
				watcher[0] = CreatureGameTest.survivor(helper, 1, 1);
				watcher[0].getAbilities().invulnerable = true;
				watcher[0].teleportTo(level, floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5, Set.of(), 0, 0, false);
				living.passNow(1);
			}).thenIdle(600)
			.thenExecute(() -> {
				long left = snow(picture(level, middle));
				check(left > 200 && !isDone(level, middle), "It melted all at once: " + left);
				watcher[0].discard();
				level.getServer().getPlayerList().remove(watcher[0]);
			})
			.thenWaitUntil(() -> helper.assertTrue(isDone(level, middle), "It is still melting"))
			.thenExecute(() -> {
				check(Seasons.is(level, Season.SPRING), "No spring");
				Map<BlockPos, BlockState> after = picture(level, middle);
				before.forEach((pos, state) -> check(state.equals(after.get(pos)), "Left behind at " + pos + ": " + after.get(pos) + " and not " + state));
				check(before.size() == after.size(), "Something is left of winter: " + (after.size() - before.size()));
				check(level.getBlockState(own).is(Blocks.SNOW), "Somebody else's snow melted");
				level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, growth, level.getServer());
				level.getGameRules().set(HistoryRules.SEASONS, false, level.getServer());
				for (int x = -4; x <= 4; x++) {
					for (int z = -4; z <= 4; z++) level.setChunkForced((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z, false);
				}
				LivingGameTest.startOverWithoutDeeds(level);
				helper.succeed();
			});
	}

	// --- Festivals -------------------------------------------------------------------------------------------------------------

	private static Answer say(MoodGameTest.Scene scene, HistoricalFigure speaker, String id) {
		return scene.living().festivities().answer(scene.player(), speaker, scene.town().site().id(), "festival." + id);
	}

	private static Map<BlockPos, BlockState> square(MoodGameTest.Scene scene) {
		Map<BlockPos, BlockState> all = new HashMap<>();
		BlockPos middle = Spoils.ground(scene.living().story(), scene.town(), 0, 0);
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-20, -1, -14), middle.offset(14, 8, 14))) all.put(pos.immutable(), scene.level().getBlockState(pos));
		return all;
	}

	private static void stand(ServerPlayer player, BlockPos at) { player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 0, false); }

	@GameTest(environment = "dfworlds-test:festivals", maxTicks = 6000)
	public void aTownCelebratesAndAPlayerJoinsIn(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "hamlet");
		ServerLevel level = scene.level();
		level.getGameRules().set(HistoryRules.FESTIVALS, true, level.getServer());
		level.getGameRules().set(HistoryRules.SHORTAGES, true, level.getServer());
		LivingWorld living = scene.living();
		ServerPlayer player = scene.player();
		int site = scene.town().site().id();
		Map<BlockPos, BlockState> before = new HashMap<>();
		Festival[] today = new Festival[1];
		HistoricalFigure speaker = living.story().residents().of(site).getFirst();
		check(living.festivities().planned(site).isPresent(), "No holidays in " + scene.town().site());
		helper.onEachTick(scene::keepQuiet);
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			// In the way of the pole, but it should be there again later.
			level.setBlockAndUpdate(Spoils.ground(living.story(), scene.town(), 0, 0), Blocks.ORANGE_TULIP.defaultBlockState());
			before.putAll(square(scene));
			today[0] = living.festivities().call(site).orElseThrow();
			check(StoryModule.festivalAt(level, site).isPresent() && !StoryModule.festivalNear(player).isEmpty(), "Nobody else can tell that there is a festival");
			living.festivities().update(living.story(), scene.town());
			Map<BlockPos, BlockState> now = square(scene);
			check(now.values().stream().filter(s -> s.is(Blocks.CAKE)).count() >= 4, "No cake");
			check(level.getBlockState(Spoils.ground(living.story(), scene.town(), 0, 0)).is(Blocks.STRIPPED_SPRUCE_LOG), "No pole");
			FestivalData data = FestivalData.of(level), kept = FestivalData.TYPE.codec().parse(JsonOps.INSTANCE, FestivalData.TYPE.codec().encodeStart(JsonOps.INSTANCE, data).getOrThrow()).getOrThrow();
			check(kept.fair(site).equals(data.fair(site)) && kept.isCalled(site, level.getGameTime()), "Not saved");
			check(Discovery.standing(level, living.story(), scene.town()).startsWith("They celebrate"), "Nobody can tell on arrival");
			Answer about = say(scene, speaker, "ask");
			check(about.words().contains(today[0].program()) && about.replies().size() >= 4, "They say " + about);
			say(scene, speaker, "eat");
			check(!player.getInventory().isEmpty(), "Nothing to eat");
			player.getInventory().clearContent();
			say(scene, speaker, "eat");
			check(player.getInventory().isEmpty(), "A second helping");
		}).thenWaitUntil(() -> {
			BlockPos pole = Spoils.ground(living.story(), scene.town(), 0, 0);
			long here = scene.people().stream().filter(m -> m.blockPosition().distSqr(pole) < 80).count();
			helper.assertTrue(here >= 3, "Only " + here + " people in the square");
		}).thenExecute(() -> {
			stand(player, Spoils.ground(living.story(), scene.town(), 2, 2));
			player.setOnGround(true);
		});
		// Down, and up again.
		var dance = helper.startSequence().thenIdle(400);
		for (int step = 0; step < 14; step++) {
			dance.thenExecute(() -> {
				stand(player, Spoils.ground(living.story(), scene.town(), 2, 2));
				player.setShiftKeyDown(true);
			}).thenIdle(4).thenExecute(() -> {
				player.setOnGround(true);
				player.setShiftKeyDown(false);
			}).thenIdle(4);
		}
		int[] standing = new int[1];
		dance.thenExecute(() -> {
			check(FestivalData.of(level).has(player.getUUID(), today[0].key(), "dance"), "Nobody saw the player dance");
			standing[0] = Standing.of(player, scene.town().site().ownerId());
			living.festivities().contests().enter(player, today[0], true);
		});
		for (int corner = 0; corner <= Contests.corners(scene.town()); corner++) {
			int next = corner;
			dance.thenExecute(() -> stand(player, Contests.corner(living.story(), scene.town(), next))).thenIdle(3);
		}
		dance.thenExecute(() -> {
			check(!living.festivities().contests().isBusy(player), "Still running");
			check(player.getInventory().contains(s -> s.has(DataComponents.CUSTOM_NAME) && s.getHoverName().getString().startsWith("First in the foot race")), "No banner for the winner");
			check(Money.of(player) / 10 == Prices.CONTEST && Standing.of(player, scene.town().site().ownerId()) > standing[0], "No prize");
			living.festivities().contests().enter(player, today[0], false);
			check(Purse.count(player, Items.SNOWBALL) == Contests.THROWS, "Nothing to throw");
			stand(player, Spoils.ground(living.story(), scene.town(), -1, -9));
			for (BlockPos target : Fairground.targets(living.story(), scene.town())) level.setBlockAndUpdate(target, Blocks.TARGET.defaultBlockState());
		}).thenIdle(2);
		for (int ball = 0; ball < Contests.THROWS; ball++) {
			int next = ball;
			dance.thenExecute(() -> {
				living.festivities().contests().threw(player, new ItemStack(Items.SNOWBALL));
				level.setBlock(Fairground.targets(living.story(), scene.town()).get(next % 3), Blocks.TARGET.defaultBlockState().setValue(BlockStateProperties.POWER, 14), 2);
			}).thenIdle(3).thenExecute(() -> level.setBlock(Fairground.targets(living.story(), scene.town()).get(next % 3), Blocks.TARGET.defaultBlockState(), 2)).thenIdle(3);
		}
		dance.thenIdle(80).thenExecute(() -> {
			check(player.getInventory().contains(s -> s.has(DataComponents.CUSTOM_NAME) && s.getHoverName().getString().startsWith("Best throw")), "No banner for the best throw");
			for (BlockPos target : Fairground.targets(living.story(), scene.town())) if (!today[0].has(Act.THROWING)) level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());

			// Whoever is hungry does not celebrate.
			check(living.runShort(site, Ware.FOOD), "Nothing is short");
			check(living.festivities().at(site).isEmpty() && !living.festivities().calledOff(site).isEmpty(), "They feast on nothing");
			living.festivities().update(living.story(), scene.town());
			Map<BlockPos, BlockState> after = square(scene);
			before.forEach((pos, state) -> check(state.getBlock() == after.get(pos).getBlock(), "Left behind at " + pos + ": " + after.get(pos) + " and not " + state));
			level.getGameRules().set(HistoryRules.FESTIVALS, false, level.getServer());
			level.getGameRules().set(HistoryRules.SHORTAGES, false, level.getServer());
			scene.close();
			helper.succeed();
		});
	}
}
