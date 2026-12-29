package io.github.gwmandrona.dfworlds.story;

import net.minecraft.world.level.block.state.BlockState;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.building.Architect;
import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.AABB;

/** Lets history go on in a real server, and looks for its traces. */
public class LivingGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	public static ServerLevel export(GameTestHelper helper) { return exportOf(helper.getLevel().getServer()); }

	static ServerLevel exportOf(MinecraftServer server) {
		return server.getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
	}

	/** Puts the level back to the day of the export. Tests run in any order, so those that move history on have to do this. */
	public static void startOver(ServerLevel level) {
		level.getDataStorage().set(GrowthData.TYPE, new GrowthData());
		level.getDataStorage().set(PropertyData.TYPE, new PropertyData());
		level.getDataStorage().set(FestivalData.TYPE, new FestivalData());
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		StoryModule.setSource(null);
		CreatureModule.worldChanged(level, ExportTerrain.of(level).orElseThrow().world());
	}

	/** The same, and nobody did anything in it. */
	public static void startOverWithoutDeeds(ServerLevel level) {
		startOver(level);
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
	}

	/** Its own copy of the story, high above the land, so it does not disturb the other tests. */
	public static StoryLevel copy(DfWorld world) {
		return new StoryLevel(world, (x, z) -> 200, (x, z) -> 200, (x, z) -> OptionalInt.empty());
	}

	static Set<Integer> allSites(DfWorld world) { return world.sites().stream().map(s -> s.id()).collect(Collectors.toSet()); }

	/** Builds in the air. The gravel in its streets would come down on the real town below, so it is something else here. */
	static void decorate(ServerLevel level, StoryLevel story, int cx, int cz) {
		LevelChunk chunk = level.getChunk(cx, cz);
		TownPlacer.decorate(chunk, story);
		for (BlockPos pos : BlockPos.betweenClosed(chunk.getPos().getMinBlockX(), 150, chunk.getPos().getMinBlockZ(), chunk.getPos().getMaxBlockX(), level.getMaxY(), chunk.getPos().getMaxBlockZ())) {
			if (chunk.getBlockState(pos).is(Blocks.GRAVEL) && chunk.getBlockState(pos.below()).isAir()) level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	public static void raise(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		int reach = place.plan().radius() + 16;
		for (int cx = place.centerX() - reach >> 4; cx <= place.centerX() + reach >> 4; cx++) {
			for (int cz = place.centerZ() - reach >> 4; cz <= place.centerZ() + reach >> 4; cz++) {
				level.setChunkForced(cx, cz, true);
				decorate(level, story, cx, cz);
			}
		}
	}

	private static boolean hasNewcomer(StoryLevel now, StoryLevel exported, int site) {
		return now.residents().of(site).stream().anyMatch(f -> exported.world().figure(f.id()) == null);
	}

	private static Set<Integer> bodies(ServerLevel level, StoryLevel.PlacedSite place) {
		AABB area = new AABB(new BlockPos(place.centerX(), 200, place.centerZ())).inflate(place.plan().radius() + 30, 400, place.plan().radius() + 30);
		return level.getEntitiesOfClass(Mob.class, area, m -> !m.isRemoved()).stream().map(Inhabitants::figureId).filter(id -> id >= 0).collect(Collectors.toSet());
	}

	@GameTest(maxTicks = 600)
	public void aFallenTownShowsItButKeepsWhatPlayersChanged(GameTestHelper helper) {
		ServerLevel level = export(helper);
		StoryLevel story = copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryLevel.PlacedSite town = story.places().stream().filter(p -> p.site().type().equals("hamlet")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		raise(level, story, town);
		List<StoryLevel.PlacedPlot> homes = story.plotsOf(town.site().id());
		StoryLevel.PlacedPlot changed = homes.get(0), plain = homes.get(1), furnished = homes.get(2);
		level.setBlockAndUpdate(changed.at(0, 1, 0), Blocks.JUKEBOX.defaultBlockState());
		level.setBlockAndUpdate(furnished.at(1, 1, 0), Blocks.CHEST.defaultBlockState());

		Aftermath.show(level, story, town, SiteFate.Kind.STANDING, SiteFate.Kind.RAVAGED);
		check(level.getBlockState(plain.at(0, 1, plain.plot().depth() / 2)).isAir(), "The fallen home still has a door");
		check(level.getBlockState(plain.at(0, plain.plot().storeys() * Builder.STOREY, 0)).isAir(), "The fallen home still has a roof");
		for (StoryLevel.PlacedPlot kept : List.of(changed, furnished)) {
			check(level.getBlockState(kept.at(0, 1, kept.plot().depth() / 2)).getBlock() instanceof DoorBlock, "A home a player changed was damaged");
			check(!level.getBlockState(kept.at(0, kept.plot().storeys() * Builder.STOREY, 0)).isAir(), "The roof of a player's home is gone");
		}
		check(level.getBlockState(changed.at(0, 1, 0)).is(Blocks.JUKEBOX), "The player's jukebox is gone");

		Aftermath.show(level, story, town, SiteFate.Kind.RAVAGED, SiteFate.Kind.STANDING);
		check(level.getBlockState(plain.at(0, 1, plain.plot().depth() / 2)).getBlock() instanceof DoorBlock, "Settlers did not repair the home");
		helper.succeed();
	}

	@GameTest(maxTicks = 600)
	public void fallenHallsShowItButKeepWhatPlayersChanged(GameTestHelper helper) {
		fallenHalls(helper, false);
	}

	/** The halls of worlds from before every building had a design of its own. */
	@GameTest(maxTicks = 600)
	public void theFirstHallsAreDamagedAndRepairedToo(GameTestHelper helper) {
		fallenHalls(helper, true);
	}

	private static void fallenHalls(GameTestHelper helper, boolean first) {
		ServerLevel level = export(helper);
		DfWorld world = DfWorldsMod.library().load(ExportLibrary.SAMPLE);
		// A cavern everywhere, 30 blocks below the halls. The first halls go above the others, because dwarves in other tests come from the next place.
		int land = first ? 280 : 200;
		StoryLevel story = new StoryLevel(world, (x, z) -> land, (x, z) -> land, (x, z) -> OptionalInt.of(land - 50), first ? allSites(world) : Set.of());
		StoryLevel.PlacedSite halls = story.places().stream().filter(p -> p.plan().underground()
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		raise(level, story, halls);
		DeepStair way = halls.wayDown().orElseThrow();
		// The tunnel is north or south of the halls, further out than the rest.
		int x = halls.centerX() + way.x(), z = halls.centerZ() + way.z(halls.plan());
		for (int cx = x - 8 >> 4; cx <= x + 8 >> 4; cx++) {
			for (int cz = Math.min(z, halls.centerZ()) - 8 >> 4; cz <= Math.max(z, halls.centerZ()) + 8 >> 4; cz++) {
				decorate(level, story, cx, cz);
			}
		}
		List<StoryLevel.PlacedPlot> rooms = story.plotsOf(halls.site().id()).stream().filter(p -> p.plot().use() == TownPlan.Use.HOME).toList();
		StoryLevel.PlacedPlot changed = rooms.get(0), plain = rooms.get(1);
		StoryLevel.PlacedPlot gate = story.plotsOf(halls.site().id()).stream().filter(p -> p.plot().use() == TownPlan.Use.GATE).findFirst().orElseThrow();
		BlockPos middle = new BlockPos(halls.centerX(), halls.hallY(), halls.centerZ());
		check(first == (halls.plan().look() == null), "Not the halls to be tested");
		int[] lamp = first ? new int[] {4, Halls.GREAT_HALL_HEIGHT - 1, 4} : Architect.find(Drawings.greatHall(halls.plan().look(), false), Stuff.LANTERN).getFirst();
		int corner = first ? 8 : 24, ceiling = first ? 3 : 4;
		BlockPos lantern = middle.offset(lamp[0], lamp[1], lamp[2]), torch = middle.offset(corner, 1, corner), crossing = middle.offset(-corner, ceiling, -corner);
		BlockPos iron = new BlockPos(x - 2, halls.hallY() + 1, z - 3 * way.side());
		level.setBlockAndUpdate(changed.at(0, 1, 0), Blocks.JUKEBOX.defaultBlockState());
		level.setBlockAndUpdate(torch, Blocks.TORCH.defaultBlockState());

		Aftermath.show(level, story, halls, SiteFate.Kind.STANDING, SiteFate.Kind.RAVAGED);
		check(level.getBlockState(plain.at(0, 1, plain.plot().depth() / 2)).isAir(), "The fallen room still has a door");
		check(level.getBlockState(changed.at(0, 1, changed.plot().depth() / 2)).getBlock() instanceof DoorBlock, "A room a player changed was damaged");
		check(level.getBlockState(changed.at(0, 1, 0)).is(Blocks.JUKEBOX), "The player's jukebox is gone");
		check(level.getBlockState(gate.at(0, 1, gate.plot().depth() / 2)).isAir(), "The gate still has a door");
		check(level.getBlockState(new BlockPos(halls.centerX() - 1, halls.gateY(), halls.centerZ() - 2)).getBlock() instanceof StairBlock, "The stair is gone");
		check(level.getBlockState(lantern).isAir(), "The great hall is still lit");
		check(level.getBlockState(crossing).isAir(), "The passages are still lit");
		check(level.getBlockState(torch).is(Blocks.TORCH) && level.getBlockState(torch.above(ceiling - 1)).is(Blocks.LANTERN), "A passage a player lit was damaged");
		check(level.getBlockState(iron).isAir() && level.getBlockState(iron.above()).isAir(), "The way to the caverns is shut");

		Stores.chest(level, plain.at(1, 1, -1));
		// As in halls that were already in ruins when the mod did not mark the great hall yet.
		if (first) level.setBlockAndUpdate(middle.offset(6, 2, 4), Blocks.STONE_BRICKS.defaultBlockState());
		Aftermath.show(level, story, halls, SiteFate.Kind.RAVAGED, SiteFate.Kind.STANDING);
		check(level.getBlockState(plain.at(0, 1, plain.plot().depth() / 2)).getBlock() instanceof DoorBlock, "Settlers did not repair the room");
		check(level.getBlockState(plain.at(1, 1, -1)).is(Blocks.CHEST), "Repairs took the chest");
		check(level.getBlockState(gate.at(0, 1, gate.plot().depth() / 2)).getBlock() instanceof DoorBlock, "Settlers did not repair the gate");
		check(level.getBlockState(lantern).is(Blocks.LANTERN) && level.getBlockState(crossing).is(Blocks.LANTERN), "The halls stay dark");
		check(level.getBlockState(iron).is(Blocks.IRON_DOOR), "The gate to the caverns stays open");
		helper.succeed();
	}

	/** On steep ground every door still has a way to it, also in a town from before there were steps. */
	@GameTest(maxTicks = 600)
	public void doorsCanBeReachedOnASlope(GameTestHelper helper) {
		ServerLevel level = export(helper);
		SurfaceHeight slope = (x, z) -> 285 + Math.floorMod(z, 12) / 2;
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), slope, slope, (x, z) -> OptionalInt.empty());
		StoryLevel.PlacedSite town = story.places().stream().filter(p -> p.site().type().equals("hamlet")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		raise(level, story, town);
		for (boolean old : new boolean[] {false, true}) {
			for (StoryLevel.PlacedPlot home : story.plotsOf(town.site().id())) {
				int hz = home.plot().depth() / 2;
				BlockPos door = home.at(0, 1, hz);
				if (old) {
					// As the land was before: solid up to the slope.
					for (int away = 1; away <= Doorsteps.REACH; away++) {
						for (int y = 280; y <= 300; y++) {
							BlockPos pos = home.at(0, 1, hz + away).atY(y);
							level.setBlock(pos, (y <= slope.at(pos.getX(), pos.getZ()) ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
						}
					}
					Doorsteps.repair(level, story, home);
				}
				BlockPos front = home.at(0, 1, hz + 1);
				check(level.getBlockState(front).isAir() && level.getBlockState(front.above()).isAir(), "The way to the door is shut at " + front + ", old " + old);
			}
		}
		helper.succeed();
	}

	/** Barrels are never emptied or removed, so a shop has to be repaired around them. */
	@GameTest(maxTicks = 600)
	public void shopsAreRepairedAroundTheirBarrels(GameTestHelper helper) {
		ServerLevel level = export(helper);
		// Higher than the other copies.
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> 240, (x, z) -> 240, (x, z) -> OptionalInt.empty());
		StoryLevel.PlacedPlot shop = story.places().stream().filter(p -> !p.plan().underground() && p.plan().fate().kind() == SiteFate.Kind.STANDING)
			.flatMap(p -> story.plotsOf(p.site().id()).stream()).filter(p -> !Builder.barrels(p.plot()).isEmpty()).findFirst().orElseThrow();
		raise(level, story, shop.place());
		BlockPos door = shop.at(0, 1, shop.plot().depth() / 2);
		int[] barrel = Builder.barrels(shop.plot()).getFirst();
		Aftermath.show(level, story, shop.place(), SiteFate.Kind.STANDING, SiteFate.Kind.SACKED);
		check(level.getBlockState(door).isAir(), "The shop was not damaged");
		check(level.getBlockState(shop.at(barrel[0], barrel[1], barrel[2])).is(Blocks.BARREL), "The barrel is gone");
		Aftermath.show(level, story, shop.place(), SiteFate.Kind.SACKED, SiteFate.Kind.STANDING);
		check(level.getBlockState(door).getBlock() instanceof DoorBlock, "The shop was not repaired");
		helper.succeed();
	}

	/** Has the level to itself, because other tests would see the towns forty years older. */
	@GameTest(environment = "dfworlds-test:living_history", maxTicks = 1200)
	public void historyGoesOnAndIsSaved(GameTestHelper helper) {
		ServerLevel level = export(helper);
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		StoryLevel exported = copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		LivingWorld living = new LivingWorld(level, exported);
		StoryLevel.PlacedSite town = exported.places().stream().filter(p -> p.site().type().equals("hillocks")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		raise(level, exported, town);
		Set<Integer> leftOver = bodies(level, town);
		living.upkeep().visit(level, living.story(), town);
		int site = town.site().id();
		helper.runAfterDelay(60, () -> {
			for (HistoricalFigure person : exported.residents().of(site)) {
				if (!StoryData.of(level).isGone(person.id())) check(bodies(level, town).contains(person.id()), person.name() + " is not at home");
			}
			living.passNow(160);
			StoryLevel now = living.story();
			check(now.year() == exported.year() + 40, "It is the year " + now.year());
			// The seed differs each time, and so does the year in which somebody new comes to this town.
			for (int more = 0; more < 100 && !hasNewcomer(living.story(), exported, site); more++) living.passNow(4);
			now = living.story();
			check(living.since().stream().anyMatch(e -> e.type().equals(Events.WAR)), "Forty years without a war");
			check(now.plotsOf(site).stream().map(StoryLevel.PlacedPlot::plot).toList().equals(exported.plotsOf(site).stream().map(StoryLevel.PlacedPlot::plot).toList()), "The layout changed");

			LivingData data = LivingData.of(level);
			var saved = LivingData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
			LivingData loaded = LivingData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
			level.getDataStorage().set(LivingData.TYPE, loaded);
			StoryLevel again = new LivingWorld(level, exported).story();
			check(again.world().figures().toString().equals(now.world().figures().toString()), "People changed while the world was saved");
			check(again.world().sites().toString().equals(now.world().sites().toString()), "Towns changed while the world was saved");
			check(again.world().events().toString().equals(now.world().events().toString()), "History changed while the world was saved");
			level.getDataStorage().set(LivingData.TYPE, data);
		});
		// Upkeep only clears people away on some ticks, so keep coming back as a player would.
		for (int delay = 80; delay < 300; delay++) {
			helper.runAfterDelay(delay, () -> living.upkeep().visit(level, living.story(), living.story().place(site).orElseThrow()));
		}
		helper.runAfterDelay(320, () -> {
			DfWorld now = living.story().world();
			Set<Integer> there = bodies(level, town);
			there.removeAll(leftOver);
			for (int id : there) check(now.figure(id).isAlive(), now.figure(id).name() + " died but is still here");
			List<HistoricalFigure> residents = living.story().residents().of(site);
			// Someone can fall off the edge, because this town hangs in the air.
			check(residents.stream().allMatch(f -> there.contains(f.id()) || leftOver.contains(f.id()) || StoryData.of(level).isGone(f.id())), "Newcomers have not moved in: " + residents.size() + " but " + there);
			// A town can also fall for good, and then there is nobody to look for.
			boolean fallen = living.story().place(site).orElseThrow().plan().fate().kind().ruined();
			check(fallen ? residents.isEmpty() : hasNewcomer(living.story(), exported, site), "Nobody new in 140 years, but " + residents.size() + " live here");
			startOver(level);
			helper.succeed();
		});
	}

	/** Has the level to itself, because the player would disturb others. */
	@GameTest(environment = "dfworlds-test:living_companion", maxTicks = 1200)
	public void companionsOutliveHistory(GameTestHelper helper) {
		ServerLevel level = export(helper);
		// What other tests did would count as news here, and could have killed the companion.
		startOverWithoutDeeds(level);
		StoryLevel exported = copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		LivingWorld living = new LivingWorld(level, exported);
		StoryLevel.PlacedSite town = exported.places().stream().filter(p -> p.site().type().equals("hamlet")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING && exported.residents().of(p.site().id()).stream().anyMatch(f -> !f.race().equals("GOBLIN"))).findFirst().orElseThrow();
		raise(level, exported, town);
		HistoricalFigure friend = exported.residents().of(town.site().id()).stream().filter(f -> !f.race().equals("GOBLIN") && !Beasts.isBeast(f)).findFirst().orElseThrow();
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		// Too far away to stop anyone from vanishing.
		player.teleportTo(level, town.centerX() + 2000, 300, town.centerZ() + 2000, Set.of(), 0, 0, false);
		player.getAbilities().invulnerable = true;
		Villager body = (Villager) NamedCreatures.spawn(level, new BlockPos(town.centerX(), 201, town.centerZ()), friend);
		body.addTag(Inhabitants.HOME_TAG + town.site().id());
		body.setNoGravity(true);
		body.setNoAi(true);
		// Goblins may hold the town by then, and they would kill someone who only stands there. This is about vanishing.
		body.setPermanentlyInvulnerable(true);
		Standing.change(player, MobRoles.civilizationOf(body), 50);
		check(Companions.ask(player, body, friend, false) == Fellowship.Answer.JOINS, friend.name() + " will not come along");
		living.passNow(400);
		check(living.story().world().figure(friend.id()).isAlive(), "A companion died by chance");
		// As if history had moved them to another town.
		LivingData.of(level).embody(friend.id(), town.site().id() + 1);
		String[] hurt = {"nothing"};
		for (int delay = 1; delay < 210; delay++) {
			helper.runAfterDelay(delay, () -> { if (body.getLastDamageSource() != null) hurt[0] = body.getLastDamageSource() + " at " + body.position() + " in " + level.getBlockState(body.blockPosition()) + level.getBlockState(body.blockPosition().above()) + " at " + helper.getTick(); });
			helper.runAfterDelay(delay, () -> living.upkeep().visit(level, living.story(), living.story().place(town.site().id()).orElseThrow()));
		}
		helper.runAfterDelay(220, () -> {
			check(!body.isRemoved(), "A companion vanished: " + body.getRemovalReason() + ", health " + body.getHealth() + ", hurt by " + hurt[0]);
			body.discard();
			player.discard();
			level.getServer().getPlayerList().remove(player);
			startOver(level);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:travel")
	public void journeysLetTimeGoBy(GameTestHelper helper) {
		LivingData data = new LivingData();
		data.addTicks(100_000);
		data.turn(List.of(), 0, 72_000);
		check(data.addTicks(0) == 28_000, "the rest of the journey was lost");
		data.addTicks(400_000);
		data.turn(List.of(), 0, 72_000);
		check(data.addTicks(0) == 72_000, "one journey brings a whole string of seasons");

		ServerLevel level = export(helper);
		boolean moves = level.getGameRules().get(GameRules.ADVANCE_TIME);
		level.getGameRules().set(GameRules.ADVANCE_TIME, true, level.getServer());
		long clock = level.getDefaultClockTime();
		int season = LivingData.of(level).addTicks(0);
		Journeys.passTime(level, 5000);
		check(level.getDefaultClockTime() == clock + 5000, "the sun stood still");
		check(LivingData.of(level).addTicks(0) == season + 5000, "history stood still");
		Journeys.passTime(level, -5000);
		level.getGameRules().set(GameRules.ADVANCE_TIME, moves, level.getServer());
		helper.succeed();
	}

	static HistoricalEvent event(StoryLevel story, int offset, String type, Object... pairs) {
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		for (int i = 0; i < pairs.length; i += 2) {
			keys.add((String) pairs[i]);
			values.add(String.valueOf(pairs[i + 1]));
		}
		int id = story.world().events().stream().mapToInt(HistoricalEvent::id).max().orElseThrow() + offset;
		return new HistoricalEvent(id, type, "", story.year(), offset, new Fields(keys, values));
	}

	/** Goblins take this town, right now. For tests that want to see it. */
	public static void conquer(ServerLevel level, int site) {
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		int goblins = story.world().entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("GOBLIN")).findFirst().orElseThrow().id();
		LivingData.of(level).record(List.of(event(story, 1, Events.SEIZED, "attacker_civ_id", goblins, "defender_civ_id",
			Goods.civilizationOf(story.history(), story.world().site(site)), "site_id", site)), 0);
		StoryModule.setSource(null);
		StoryModule.livingOf(level).orElseThrow().upkeep().refresh(site);
	}

	private static List<Mob> mobs(ServerLevel level, StoryLevel.PlacedSite place) {
		int reach = place.plan().radius() + 30;
		return level.getEntitiesOfClass(Mob.class, new AABB(new BlockPos(place.centerX(), 200, place.centerZ())).inflate(reach, 400, reach), Mob::isAlive);
	}

	private static long scorched(ServerLevel level, StoryLevel story, int site) {
		return story.plotsOf(site).stream().filter(p -> !StoryLevel.isCarved(p)).flatMap(p -> BlockPos.betweenClosedStream(
			p.at(-p.plot().width() / 2, 0, -p.plot().depth() / 2), p.at(p.plot().width() / 2, p.plot().height(), p.plot().depth() / 2)))
			.filter(pos -> level.getBlockState(pos).is(Blocks.BASALT)).count();
	}

	@GameTest(maxTicks = 600)
	public void plunderIsRepairedUnlessAPlayerChangedTheHouse(GameTestHelper helper) {
		ServerLevel level = export(helper);
		// Away from the other copies.
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> 270, (x, z) -> 270, (x, z) -> OptionalInt.empty());
		StoryLevel.PlacedSite town = story.places().stream().filter(p -> p.site().type().equals("hamlet")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		int site = town.site().id();
		raise(level, story, town);
		check(scorched(level, story, site) == 0, "The town was not whole");
		StoryLevel.PlacedPlot changed = story.plotsOf(site).getFirst();
		level.setBlockAndUpdate(changed.at(0, 1, 0), Blocks.JUKEBOX.defaultBlockState());
		Aftermath.show(level, story, town, SiteFate.Kind.STANDING, SiteFate.Kind.PLUNDERED);
		check(scorched(level, story, site) > 10, "Nothing shows the plunder");
		check(level.getBlockState(changed.at(0, 1, changed.plot().depth() / 2)).getBlock() instanceof DoorBlock, "A player's home was robbed");
		for (StoryLevel.PlacedPlot home : story.plotsOf(site)) {
			for (int[] lamp : Architect.find(Drawings.whole(home.plot()), Stuff.LANTERN)) {
				BlockState now = level.getBlockState(home.at(lamp[0], lamp[1], lamp[2]));
				check(now.isAir() || now.canSurvive(level, home.at(lamp[0], lamp[1], lamp[2])), "A lamp floats at " + List.of(lamp[0], lamp[1], lamp[2]) + " under " + level.getBlockState(home.at(lamp[0], lamp[1] + 1, lamp[2])) + " in " + home.plot() + now);
			}
		}
		Aftermath.show(level, story, town, SiteFate.Kind.PLUNDERED, SiteFate.Kind.STANDING);
		check(scorched(level, story, site) == 0, "Nobody repaired the town");
		// Land from before the mod showed plunder has whole houses where it expects robbed ones.
		Aftermath.show(level, story, town, SiteFate.Kind.PLUNDERED, SiteFate.Kind.STANDING);
		check(scorched(level, story, site) == 0, "The repairs broke something");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:living_garrison", maxTicks = 100_000)
	public void conquerorsHoldTheTownUntilItIsWonBack(GameTestHelper helper) {
		ServerLevel level = export(helper);
		// The game looks after a town that a player is near, and in its history nobody has conquered this one.
		List.copyOf(level.players()).forEach(p -> level.getServer().getPlayerList().remove(p));
		LivingData data = new LivingData();
		level.getDataStorage().set(LivingData.TYPE, data);
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		StoryLevel exported = copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryLevel.PlacedSite town = exported.places().stream().filter(p -> p.site().type().equals("hillocks")
			&& p.plan().fate().kind() == SiteFate.Kind.STANDING).findFirst().orElseThrow();
		int site = town.site().id(), dwarves = Goods.civilizationOf(exported.history(), town.site());
		int goblins = exported.world().entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("GOBLIN")).findFirst().orElseThrow().id();
		raise(level, exported, town);
		int reach = town.plan().radius() + 30;
		for (BlockPos pos : BlockPos.betweenClosed(town.centerX() - reach, 200, town.centerZ() - reach, town.centerX() + reach, 200, town.centerZ() + reach)) {
			if (level.getBlockState(pos).isAir() && !exported.isOnPlot(pos.getX(), pos.getZ())) level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		}
		// People from earlier tests load after the ground, in their own time. Until then, nobody can be counted.
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(ChunkPos.rangeClosed(ChunkPos.containing(new BlockPos(town.centerX(), 0, town.centerZ())), (reach >> 4) + 1)
			.allMatch(chunk -> level.areEntitiesLoaded(chunk.pack())), "Not everyone has loaded")).thenExecute(() -> {
			helper.runAfterDelay(20, () -> {
				mobs(level, town).forEach(Mob::discard);
				LivingWorld before = new LivingWorld(level, exported);
				before.upkeep().visit(level, before.story(), town);
			});
			LivingWorld[] freed = new LivingWorld[1];
			Set<Mob> own = new HashSet<>();
			helper.onEachTick(() -> {
				// Townspeople of an earlier test may still stand outside, and walk in after the town has changed hands.
				if (!own.isEmpty() && freed[0] == null) mobs(level, town).stream().filter(m -> m instanceof Villager && !own.contains(m)).forEach(Mob::discard);
				// Upkeep only clears people away on some ticks.
				if (freed[0] != null) freed[0].upkeep().visit(level, freed[0].story(), freed[0].story().place(site).orElseThrow());
			});
			helper.runAfterDelay(40, () -> {
				check(mobs(level, town).stream().anyMatch(m -> MobRoles.civilizationOf(m) == dwarves), "Nobody lived here before");
				data.record(List.of(event(exported, 1, Events.SEIZED, "attacker_civ_id", goblins, "defender_civ_id", dwarves, "site_id", site)), 0);
				LivingWorld conquered = new LivingWorld(level, exported);
				conquered.upkeep().refresh(site);
				conquered.upkeep().visit(level, conquered.story(), conquered.story().place(site).orElseThrow());
				own.addAll(mobs(level, town));
			});
			StoryLevel.PlacedPlot tavern = exported.plotsOf(site).stream().filter(p -> p.plot().use() != TownPlan.Use.HOME).findFirst().orElseThrow();
			BlockPos banner = tavern.at(1, 3, tavern.plot().depth() / 2 + 1), pole = new BlockPos(town.centerX() + 4, 203, town.centerZ() + 4);
			int[] people = new int[1];
			List<Mob> lived = new ArrayList<>();
			helper.runAfterDelay(60, () -> {
				mobs(level, town).stream().filter(m -> m instanceof Villager).forEach(lived::add);
				people[0] = (int) mobs(level, town).stream().filter(m -> m instanceof Villager).count();
				check(people[0] > 0, "The townspeople are gone");
				check(level.getBlockState(banner).is(Blocks.WALL_BANNER.black()) && level.getBlockState(pole).is(Blocks.BANNER.black()), "No goblin banners, but " + level.getBlockState(banner) + " on "
					+ level.getBlockState(banner.north()) + " and " + level.getBlockState(pole) + " on " + level.getBlockState(pole.below()) + " on " + level.getBlockState(pole.below(3)));
				check(level.getBlockState(pole.below()).is(Blocks.DARK_OAK_LOG), "The banner floats");
				check(LivingData.of(level).seen(site).orElseThrow().shown() == SiteFate.Kind.PLUNDERED, "The town looks unharmed");
				check(scorched(level, exported, site) > 10, "Only " + scorched(level, exported, site) + " scorched blocks");
			});
			helper.runAfterDelay(260, () -> {
				List<Mob> here = mobs(level, town);
				long soldiers = here.stream().filter(m -> m.entityTags().contains("dfworlds.garrison." + goblins)).count();
				check(soldiers >= 2, "No garrison, only " + soldiers);
				check(here.stream().noneMatch(m -> MobRoles.civilizationOf(m) == dwarves), "Someone still serves the old rulers: " + here.stream().filter(m -> MobRoles.civilizationOf(m) == dwarves).map(m -> m + " " + m.entityTags()).toList());
				check(here.stream().filter(m -> m instanceof Villager).count() == people[0], "The garrison kills its own subjects: of " + people[0] + " there are "
					+ here.stream().filter(m -> m instanceof Villager).count() + " left. Gone: " + lived.stream().filter(m -> !here.contains(m))
					.map(m -> m.getName().getString() + " at " + m.blockPosition().toShortString() + " " + m.getRemovalReason() + ", hurt by " + m.getLastDamageSource() + ", health " + m.getHealth()).toList());
				data.record(List.of(event(exported, 2, Events.SEIZED, "attacker_civ_id", dwarves, "defender_civ_id", goblins, "site_id", site)), 0);
				freed[0] = new LivingWorld(level, exported);
				freed[0].upkeep().refresh(site);
			});
			helper.runAfterDelay(400, () -> {
				List<Mob> here = mobs(level, town);
				check(here.stream().noneMatch(m -> m.entityTags().stream().anyMatch(t -> t.startsWith("dfworlds.garrison."))), "The garrison stays after it lost the town");
				check(here.stream().filter(m -> m instanceof Villager).allMatch(m -> MobRoles.civilizationOf(m) == dwarves), "Not everyone is free");
				check(level.getBlockState(banner).isAir() && level.getBlockState(pole).isAir() && level.getBlockState(pole.below()).isAir(), "The goblins' banners still hang");
				here.forEach(Mob::discard);
				startOver(level);
				level.getDataStorage().set(StoryData.TYPE, new StoryData());
				helper.succeed();
			});
		});
	}
}
