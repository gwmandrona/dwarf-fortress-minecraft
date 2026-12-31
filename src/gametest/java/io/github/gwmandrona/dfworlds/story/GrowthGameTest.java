package io.github.gwmandrona.dfworlds.story;

import net.minecraft.world.level.block.BedBlock;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.building.Architect;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Lets a town grow, wall itself in, empty out and fall, and settlers found a village, and looks at every block that matters. */
public class GrowthGameTest {
	private static final int GROUND = 225, REACH = 112;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** Writes history by hand. */
	private static final class Scribe {
		private final ServerLevel level;
		private final StoryLevel exported;
		private int written;

		private Scribe(ServerLevel level) { this(level, Set.of()); }

		/** @param hallless places that players saw before there were trading halls */
		private Scribe(ServerLevel level, Set<Integer> hallless) {
			this.level = level;
			level.getDataStorage().set(LivingData.TYPE, new LivingData());
			level.getDataStorage().set(GrowthData.TYPE, new GrowthData());
			level.getDataStorage().set(StoryData.TYPE, new StoryData());
			exported = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> GROUND, (x, z) -> GROUND, (x, z) -> OptionalInt.empty(), Set.of(), hallless, Set.of(), hallless);
		}

		private void write(String type, Object... fields) {
			LivingData.of(level).record(List.of(LivingGameTest.event(exported, ++written, type, fields)), 0);
		}

		/** A season goes by, and everyone sees what it brought. */
		private LivingWorld live(int site) {
			write("dfworlds season");
			LivingWorld living = new LivingWorld(level, exported);
			look(living, site);
			return living;
		}

		private void look(LivingWorld living, int site) { living.upkeep().visit(level, living.story(), living.story().place(site).orElseThrow()); }
	}

	/** A meadow in the sky with this place in its middle. */
	private static void meadow(ServerLevel level, int centerX, int centerZ) {
		for (int cx = centerX - REACH >> 4; cx <= centerX + REACH >> 4; cx++) {
			for (int cz = centerZ - REACH >> 4; cz <= centerZ + REACH >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		for (BlockPos pos : BlockPos.betweenClosed(centerX - REACH, GROUND - 1, centerZ - REACH, centerX + REACH, GROUND + 22, centerZ + REACH)) {
			BlockState state = (pos.getY() < GROUND ? Blocks.DIRT : pos.getY() == GROUND ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState();
			if (!level.getBlockState(pos).equals(state)) level.setBlock(pos, state, 2);
		}
	}

	/** It would leave the fields of other tests in the dark. */
	private static void clear(ServerLevel level, int centerX, int centerZ) {
		for (BlockPos pos : BlockPos.betweenClosed(centerX - REACH, GROUND - 1, centerZ - REACH, centerX + REACH, GROUND + 26, centerZ + REACH)) {
			if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	private static List<TownPlan.Plot> lots(StoryLevel story, int site) {
		StoryLevel.PlacedSite place = story.place(site).orElseThrow();
		return Expansion.lots(story.built().place(site).orElse(place).plan(), story.isVillage(place.site()));
	}

	private static boolean hasDoor(ServerLevel level, StoryLevel.PlacedPlot home) {
		return level.getBlockState(home.at(0, 1, home.plot().depth() / 2)).getBlock() instanceof DoorBlock;
	}

	@GameTest(environment = "dfworlds-test:growth", maxTicks = 2000)
	public void aTownGrowsEmptiesOutAndFalls(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Scribe scribe = new Scribe(level);
		StoryLevel.PlacedSite town = scribe.exported.places().stream().filter(p -> p.site().type().equals("hamlet")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		int site = town.site().id(), x = town.centerX(), z = town.centerZ();
		meadow(level, x, z);
		LivingGameTest.raise(level, scribe.exported, town);
		int before = scribe.exported.plotsOf(site).size();
		LivingWorld first = new LivingWorld(level, scribe.exported);
		scribe.look(first, site);
		check(first.story().plotsOf(site).size() == before && GrowthData.of(level).town(site).houses.isEmpty(), "It grew on the day of the export");
		check(GrowthData.of(level).town(site).deserted.isEmpty(), "Houses stood empty on the day of the export");

		// A player lives on the first lot, and a tree grows on the second.
		List<TownPlan.Plot> lots = lots(scribe.exported, site);
		BlockPos shed = new BlockPos(x + lots.get(0).x() + 2, GROUND + 1, z + lots.get(0).z());
		level.setBlockAndUpdate(shed, Blocks.CHEST.defaultBlockState());
		BlockPos tree = new BlockPos(x + lots.get(1).x(), GROUND + 1, z + lots.get(1).z());
		for (int y = 0; y < 5; y++) level.setBlockAndUpdate(tree.above(y), Blocks.OAK_LOG.defaultBlockState());
		for (int side = -1; side <= 1; side += 2) level.setBlockAndUpdate(tree.offset(side, 4, 0), Blocks.OAK_LEAVES.defaultBlockState());

		scribe.write(Events.GREW, "site_id", site, "room", 60, "came", 60);
		LivingWorld grown = scribe.live(site);
		GrowthData.Town data = GrowthData.of(level).town(site);
		check(data.houses.getOrDefault(0, 0) == GrowthData.REFUSED, "They want to build on a player's land: " + data.houses);
		check(data.houses.getOrDefault(1, 9) == 0, "They did not begin next to it: " + data.houses);
		check(grown.story().plotsOf(site).size() == before, "A house counts before it stands");
		int planned = (int) data.houses.values().stream().filter(p -> p == 0).count();
		check(planned >= 3, "Only " + planned + " new houses for 60 people");
		grown.growing().hurry(site, 60);
		check(data.houses.get(1) > 0 && level.getBlockState(tree).isAir() && level.getBlockState(tree.above(4)).isAir(), "The tree still stands");
		grown.growing().hurry(site, 100_000);
		List<StoryLevel.PlacedPlot> plots = grown.story().plotsOf(site);
		check(plots.size() == before + planned, "There are " + plots.size() + " buildings instead of " + (before + planned));
		check(level.getBlockState(shed).is(Blocks.CHEST), "The player's chest is gone");
		for (StoryLevel.PlacedPlot home : plots.subList(before, plots.size())) {
			check(hasDoor(level, home) && level.getBlockState(home.at(0, 1, home.plot().depth() / 2 + 1)).isAir(), "Nobody can get into the new house");
			check(!level.getBlockState(home.at(0, home.plot().storeys() * Builder.STOREY, 0)).isAir(), "The new house has no roof");
			int[] bed = Architect.find(Drawings.whole(home.plot()), Stuff.BED).getFirst();
			check(level.getBlockState(home.at(bed[0], bed[1], bed[2])).getBlock() instanceof BedBlock && level.getBlockState(home.at(0, 1, 0)).isAir(), "The new house is not furnished");
			check(grown.story().isBuilt(home.at(0, 1, 0)), "The new house does not count as one");
		}
		check(Discovery.standing(level, grown.story(), grown.story().place(site).orElseThrow()).endsWith("more come to stay."), "Nobody can tell that it grows");

		scribe.write(Events.WALLED, "site_id", site, "civ_id", 1, "attacked", true);
		LivingWorld walled = scribe.live(site);
		walled.growing().hurry(site, 1_000_000);
		int reach = TownWall.reach(data.rings);
		check(reach < REACH, "The wall is " + reach + " blocks out");
		check(data.wall.values().stream().allMatch(p -> p == GrowthData.DONE), "The wall has gaps: " + data.wall);
		BlockPos wall = new BlockPos(x, GROUND + 3, z + reach);
		check(!level.getBlockState(wall).isAir() && !level.getBlockState(wall.east(reach)).isAir(), "There is no wall");
		for (int[] gate : TownWall.gates(data.rings)) {
			BlockPos way = new BlockPos(x + gate[0], GROUND + 1, z + gate[1]);
			check(level.getBlockState(way).isAir() && level.getBlockState(way.above()).isAir() && !level.getBlockState(way.above(4)).isAir(), "The gate is shut: "
				+ level.getBlockState(way) + ", " + level.getBlockState(way.above()) + ", over it " + level.getBlockState(way.above(4)) + " at " + gate[0] + " " + gate[1]);
		}
		var saved = GrowthData.TYPE.codec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE, GrowthData.of(level)).getOrThrow();
		GrowthData loaded = GrowthData.TYPE.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, saved).getOrThrow();
		check(loaded.town(site).houses.equals(data.houses) && loaded.town(site).wall.equals(data.wall) && loaded.town(site).rings == data.rings, "Growth is not saved");

		// A player furnishes the last house, which would be the first to stand empty.
		StoryLevel.PlacedPlot last = plots.getLast(), next = plots.get(plots.size() - 2);
		level.setBlockAndUpdate(last.at(0, 1, 0), Blocks.JUKEBOX.defaultBlockState());
		int refuge = scribe.exported.places().stream().filter(p -> p != town && p.site().type().equals("hamlet")).findFirst().orElseThrow().site().id();
		scribe.write(Events.SHRANK, "site_id", site, "refuge_site_id", refuge, "gone", 60, "cause", "attacked site", "culprit", 1);
		LivingWorld shrunk = scribe.live(site);
		check(shrunk.story().isDeserted(last) && shrunk.story().isDeserted(next) && !shrunk.story().isDeserted(plots.getFirst()), "The wrong houses are empty: " + data.deserted);
		check(!hasDoor(level, next), "The empty house looks lived in");
		check(hasDoor(level, last) && level.getBlockState(last.at(0, 1, 0)).is(Blocks.JUKEBOX), "The player's house was damaged");
		check(Discovery.standing(level, shrunk.story(), shrunk.story().place(site).orElseThrow()).endsWith("people have left."), "Nobody can tell that people left");

		scribe.write(Events.GREW, "site_id", site, "room", 0, "came", 60);
		LivingWorld back = scribe.live(site);
		check(data.deserted.isEmpty() && hasDoor(level, next) && back.story().plotsOf(site).size() == plots.size(), "Nobody moved back in: " + data.deserted);

		scribe.write("destroyed site", "site_id", site, "attacker_civ_id", 1);
		LivingWorld fallen = scribe.live(site);
		check(fallen.story().place(site).orElseThrow().plan().fate().kind() == SiteFate.Kind.SACKED, "It did not fall");
		check(!hasDoor(level, next) && hasDoor(level, last), "New houses did not fall with the town, or a player's did");
		check(data.fallen && gaps(level, x, z, reach) > 20, "The wall held: " + gaps(level, x, z, reach));
		clear(level, x, z);
		LivingGameTest.startOver(level);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:growth", maxTicks = 2000)
	public void anOldTownBuildsATradingHall(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Set<Integer> all = DfWorldsMod.library().load(ExportLibrary.SAMPLE).sites().stream().map(s -> s.id()).collect(java.util.stream.Collectors.toSet());
		Scribe scribe = new Scribe(level, all);
		check(scribe.exported.places().stream().flatMap(p -> p.plan().plots().stream()).noneMatch(p -> p.use() == TownPlan.Use.TRADE), "An old town has a hall already");
		StoryLevel.PlacedSite town = scribe.exported.places().stream().filter(p -> TownPlan.hasTradingHall(p.site()) && !p.plan().underground()
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).min(java.util.Comparator.comparingInt(p -> p.plan().radius())).orElseThrow();
		int site = town.site().id(), x = town.centerX(), z = town.centerZ();
		meadow(level, x, z);
		scribe.look(new LivingWorld(level, scribe.exported), site);
		LivingWorld living = scribe.live(site);
		check(GrowthData.of(level).town(site).houses.entrySet().stream().anyMatch(e -> e.getKey() >= Growing.HALLS && e.getValue() != GrowthData.REFUSED), "Nobody plans a hall: " + GrowthData.of(level).town(site).houses);
		living.growing().hurry(site, 1_000_000);
		StoryLevel.PlacedPlot hall = living.story().plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.TRADE).findFirst().orElseThrow(() -> new IllegalStateException("They never finish it"));
		check(hasDoor(level, hall), "Nobody can get in");
		for (int[] sign : Drawings.find(hall.plot(), Stuff.NOTICE)) {
			check(level.getBlockState(hall.at(sign[0], sign[1], sign[2])).getBlock() instanceof net.minecraft.world.level.block.SignBlock, "No sign at " + hall.at(sign[0], sign[1], sign[2]));
		}
		check(living.story().plotsOf(site).stream().filter(p -> p != hall).noneMatch(p -> Expansion.overlap(p.plot(), hall.plot())), "It stands in another building");
		clear(level, x, z);
		LivingGameTest.startOver(level);
		helper.succeed();
	}

	private static long gaps(ServerLevel level, int x, int z, int reach) {
		long gaps = 0;
		for (int along = -reach; along <= reach; along++) if (level.getBlockState(new BlockPos(x + along, GROUND + 3, z + reach)).isAir()) gaps++;
		return gaps - 10;
	}

	@GameTest(environment = "dfworlds-test:growth_village", maxTicks = 12_000)
	public void settlersBuildAVillageWhileAPlayerWatches(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		Scribe scribe = new Scribe(level);
		StoryLevel exported = scribe.exported;
		int half = Math.min(exported.world().width(), exported.world().height()) / 2 * 256 - 160;
		BlockPos spot = null;
		for (int x = -half; x < half && spot == null; x += 48) {
			for (int z = -half; z < half && spot == null; z += 48) {
				int fx = x, fz = z;
				if (exported.places().stream().allMatch(p -> p.distance(fx, fz) > p.plan().radius() + 150)) spot = new BlockPos(x, GROUND + 1, z);
			}
		}
		check(spot != null, "No room for a village in the sample");
		BlockPos middle = spot;
		meadow(level, middle.getX(), middle.getZ());
		level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(middle).inflate(REACH), m -> true).forEach(net.minecraft.world.entity.Entity::discard);
		StoryLevel.PlacedSite home = exported.places().stream().filter(p -> p.site().type().equals("hamlet") && p.plan().fate().kind() == SiteFate.Kind.STANDING
			&& exported.residents().of(p.site().id()).stream().filter(f -> f.race().equals("HUMAN")).count() >= 2).findFirst().orElseThrow();
		int site = exported.world().sites().stream().mapToInt(s -> s.id()).max().orElseThrow() + 1, civ = Goods.civilizationOf(exported.history(), home.site());
		scribe.write(Events.FOUNDED, "civ_id", civ, "site_civ_id", civ, "site_id", site, "name", "newbrook", "kind", "hamlet", "x", middle.getX(), "z", middle.getZ(),
			Events.ORIGIN, home.site().id());
		List<Integer> founders = exported.residents().of(home.site().id()).stream().filter(f -> f.race().equals("HUMAN")).map(f -> f.id()).limit(3).toList();
		for (int founder : founders) scribe.write("change hf state", "hfid", founder, "state", "settled", "reason", "none", "site_id", site);
		scribe.write("dfworlds season");
		StoryModule.setSource(l -> l == level ? Optional.of(exported) : StoryModule.EXPORTS.apply(l));
		int ahead = Math.floorMod(25_000 - (int) (level.getDefaultClockTime() % 24_000), 24_000);
		level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().addTicks(clock, ahead));
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, middle.getX() + 0.5, GROUND + 1, middle.getZ() + 8.5, Set.of(), 0, 0, false);
		GrowthData.Town data = GrowthData.of(level).town(site);
		List<Integer> seen = new ArrayList<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(data.camp && data.houses.containsValue(0) || data.houses.values().stream().anyMatch(p -> p > 0), "Nobody begins to build: " + data.houses))
			.thenExecute(() -> {
				StoryLevel story = StoryModule.storyOf(level).orElseThrow();
				check(level.getBlockState(middle).is(Blocks.CAMPFIRE), "No fire in the camp");
				check(level.getBlockState(middle.offset(7, 0, -4)).is(net.minecraft.tags.BlockTags.WOOL), "No tents: " + level.getBlockState(middle.offset(7, 0, -4)));
				check(Discovery.standing(level, story, story.place(site).orElseThrow()).contains("Settled from " + story.history().siteName(home.site().id())), "Nobody knows where they came from");
			})
			.thenWaitUntil(() -> helper.assertTrue(level.getEntitiesOfClass(Villager.class, new AABB(middle).inflate(64), v -> v.entityTags().contains("dfworlds.builder")).size() > 0, "Nobody builds"))
			.thenWaitUntil(() -> helper.assertTrue(GrowthScenes.hasBuilders(level, site), "Nobody comes to the building site"))
			.thenWaitUntil(() -> {
				seen.add(data.houses.values().stream().filter(p -> p > 0).findFirst().orElse(0));
				helper.assertTrue(data.houses.containsValue(GrowthData.DONE), "The first house is not finished: " + data.houses);
			})
			.thenExecute(() -> {
				check(seen.stream().distinct().count() > 20, "The house did not grow block by block: " + seen.stream().distinct().toList());
				StoryLevel story = StoryModule.storyOf(level).orElseThrow();
				StoryLevel.PlacedPlot first = story.plotsOf(site).getLast();
				check(first.plot().use() == TownPlan.Use.HOME && hasDoor(level, first), "The first house has no door");
				player.discard();
				clear(level, middle.getX(), middle.getZ());
				LivingGameTest.startOver(level);
			})
			.thenSucceed();
	}
}
