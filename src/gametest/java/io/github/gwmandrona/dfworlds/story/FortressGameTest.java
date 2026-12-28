package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.civic.Demand;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Guards;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.fortress.Deal;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.fortress.Work;
import io.github.gwmandrona.dfworlds.husbandry.AnimalScenes;
import io.github.gwmandrona.dfworlds.husbandry.Species;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.RoutinesGameTest;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.FortressView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/** Founds a fortress high above the land, lives in it, and has it attacked. */
public class FortressGameTest {
	private static final int GROUND = 200, REACH = 76;
	private static final int SHIFT = 2400;

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private record Scene(ServerLevel level, ServerPlayer player, BlockPos bell) {
		LivingWorld living() { return StoryModule.livingOf(level).orElseThrow(); }

		FortData.Fort fort() { return FortData.of(level).all().stream().findFirst().orElse(null); }

		StoryLevel.PlacedSite place() { return living().story().place(fort().site).orElseThrow(); }

		void set(int dx, int dy, int dz, BlockState state) { level.setBlockAndUpdate(bell.offset(dx, dy, dz), state); }

		void bed(int dx, int dz) {
			set(dx, 0, dz, Blocks.BED.red().defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD).setValue(BedBlock.FACING, Direction.NORTH));
			set(dx, 0, dz + 1, Blocks.BED.red().defaultBlockState().setValue(BedBlock.PART, BedPart.FOOT).setValue(BedBlock.FACING, Direction.NORTH));
		}

		/** Four walls, a roof and a door in the south. The corners are the outside. */
		void house(int x, int z, int width, int depth, Block door) {
			for (int dx = 0; dx < width; dx++) {
				for (int dz = 0; dz < depth; dz++) {
					boolean wall = dx == 0 || dz == 0 || dx == width - 1 || dz == depth - 1;
					for (int dy = 0; dy < 3; dy++) set(x + dx, dy, z + dz, wall ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
					set(x + dx, 3, z + dz, Blocks.STONE_BRICKS.defaultBlockState());
				}
			}
			set(x + width / 2, 0, z + depth - 1, door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH));
			set(x + width / 2, 1, z + depth - 1, door.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		}

		List<Mob> mobs() {
			return level.getEntitiesOfClass(Mob.class, new AABB(bell).inflate(130, 60, 130), Mob::isAlive);
		}

		Villager body(int figure) {
			return mobs().stream().filter(m -> Inhabitants.figureId(m) == figure).map(m -> (Villager) m).findFirst().orElse(null);
		}

		Container container(int dx, int dy, int dz) { return (Container) level.getBlockEntity(bell.offset(dx, dy, dz)); }

		int stored(Item item) {
			int count = 0;
			for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-20, -2, -20), bell.offset(20, 4, 20))) {
				if (level.getBlockEntity(pos) instanceof Container container) count += container.countItem(item);
			}
			return count;
		}

		/** Works everyone's shift, in daylight. */
		void shifts(int count) {
			for (int i = 0; i < count; i++) living().forts().tick(SHIFT);
		}

		/** Also the barrel beside the bell, where the provisions of a new place are. */
		void emptyStores() {
			for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-20, -2, -20), bell.offset(20, 6, 20))) {
				if (level.getBlockEntity(pos) instanceof Container container) container.clearContent();
			}
		}

		void clear() {
			emptyStores();
			for (int x = -REACH; x <= REACH; x++) {
				for (int z = -REACH; z <= REACH; z++) level.setBlock(new BlockPos(bell.getX() + x, GROUND, bell.getZ() + z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
			}
			for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-20, 0, -20), bell.offset(20, 6, 20))) {
				if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
			mobs().forEach(Mob::discard);
		}

		void close() {
			clear();
			LivingGameTest.startOver(level);
			level.getDataStorage().set(StoryData.TYPE, new StoryData());
			level.getDataStorage().set(FortData.TYPE, new FortData());
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
	}

	/** For the test in the real client: beds, workshops and a bell on fairly flat land in the wild, with the player in front of the bell. */
	public static void buildInTheWild(ServerPlayer player) {
		ServerLevel level = player.level();
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		BlockPos bell = null;
		int half = Math.min(story.world().width(), story.world().height()) / 2 * 256 - 100, flattest = Integer.MAX_VALUE;
		for (int x = -half; x < half; x += 96) {
			for (int z = -half; z < half; z += 96) {
				int fx = x, fz = z, low = Integer.MAX_VALUE, high = 0;
				if (story.places().stream().anyMatch(p -> p.distance(fx, fz) < p.plan().radius() + 140)) continue;
				for (int dx = -48; dx <= 48; dx += 12) {
					for (int dz = -48; dz <= 48; dz += 12) {
						int y = terrain.column(x + dx, z + dz).isWater() ? -1000 : terrain.column(x + dx, z + dz).surfaceY();
						low = Math.min(low, y);
						high = Math.max(high, y);
					}
				}
				if (low < 0 || high - low >= flattest) continue;
				flattest = high - low;
				bell = new BlockPos(x, terrain.column(x, z).surfaceY(), z);
			}
		}
		check(bell != null, "No dry land in the wild");
		Scene scene = new Scene(level, player, bell);
		for (int cx = bell.getX() - 32 >> 4; cx <= bell.getX() + 32 >> 4; cx++) {
			for (int cz = bell.getZ() - 32 >> 4; cz <= bell.getZ() + 32 >> 4; cz++) level.getChunk(cx, cz);
		}
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-20, 0, -14), bell.offset(20, 12, 14))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-20, -4, -14), bell.offset(20, -1, 14))) {
			if (!level.getBlockState(pos).isSolid() || pos.getY() == bell.getY() - 1) level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		}
		build(scene);
		scene.set(0, 0, 0, Blocks.BELL.defaultBlockState());
		player.teleportTo(level, bell.getX() + 0.5, bell.getY(), bell.getZ() + 2.5, Set.of(), 180, 35, true);
	}

	/** Where the bell of the only fortress stands. */
	public static BlockPos bellOf(ServerLevel level) { return FortData.of(level).all().iterator().next().bell; }

	/** Settlers who are there, and not still on their way. */
	public static long arrived(ServerLevel level) {
		return FortData.of(level).all().stream().flatMap(f -> new Scene(level, null, f.bell).mobs().stream())
			.filter(m -> Inhabitants.figureId(m) >= 0 && !m.entityTags().contains("dfworlds.busy")).count();
	}

	/** Gives out work and lets a few hours of it pass. */
	public static void work(ServerPlayer player, Job... jobs) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		Scene scene = new Scene(player.level(), player, bellOf(player.level()));
		int i = 0;
		for (int id : List.copyOf(scene.fort().settlers.keySet())) living.forts().assign(player, id, jobs[i++ % jobs.length]);
		Container chest = scene.container(5, 0, -9);
		chest.setItem(5, new ItemStack(Items.IRON_SWORD));
		chest.setItem(6, new ItemStack(Items.IRON_CHESTPLATE));
		chest.setItem(7, new ItemStack(Items.COBBLESTONE, 40));
		scene.shifts(2);
	}

	/** Puts a marking rod in the player's hand, some more to build with in the stores, and a hill to dig into beside the houses. */
	public static void prepareOrders(ServerPlayer player, Job... jobs) {
		ServerLevel level = player.level();
		Scene scene = new Scene(level, player, bellOf(level));
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		int i = 0;
		for (int id : List.copyOf(scene.fort().settlers.keySet())) living.forts().assign(player, id, jobs[i++ % jobs.length]);
		Container chest = scene.container(5, 0, -9);
		// Enough for a house with its roof.
		for (int slot : new int[] {8, 9, 12}) chest.setItem(slot, new ItemStack(Items.STONE_BRICKS, 64));
		chest.setItem(10, new ItemStack(Items.OAK_PLANKS, 64));
		chest.setItem(11, new ItemStack(Items.TORCH, 8));
		for (BlockPos pos : BlockPos.betweenClosed(scene.bell().offset(8, 0, 9), scene.bell().offset(17, 4, 17))) {
			level.setBlock(pos, (pos.getY() == scene.bell().getY() + 4 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), 2);
		}
		player.getInventory().setItem(0, Marking.createRod());
		player.getInventory().setSelectedSlot(0);
	}

	/** Gives an order beside those that the player gave on the screen. */
	public static void orderMore(ServerPlayer player) {
		Spot bell = Groundwork.spotOf(bellOf(player.level()));
		StoryModule.livingOf(player.level()).orElseThrow().forts().order(player,
			new Plan(PlanKind.DIG, new Spot(bell.x() + 11, bell.y(), bell.z() + 9), new Spot(bell.x() + 13, bell.y() + 2, bell.z() + 14), Side.SOUTH, "")).ifPresent(problem -> check(false, problem));
	}

	public static int orders(ServerLevel level) { return FortData.of(level).all().iterator().next().orders.size(); }

	/** Sends an army. */
	public static void besiege(ServerLevel level) {
		LivingWorld living = StoryModule.livingOf(level).orElseThrow();
		for (int season = 0; season < 100; season++) {
			if (living.raidNow(FortData.of(level).all().iterator().next().site) && !LivingData.of(level).assault().orElseThrow().raid().isBeast()) return;
			LivingData.of(level).setAssault(null);
			living.passNow(1);
		}
		throw new IllegalStateException("No enemies in all these years");
	}

	public static List<Mob> raiders(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow().raids().raiders(); }

	/** Flat land with a bell on it, far from everything in the sample world. */
	private static Scene prepare(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		level.getDataStorage().set(LivingData.TYPE, new LivingData());
		level.getDataStorage().set(StoryData.TYPE, new StoryData());
		level.getDataStorage().set(FortData.TYPE, new FortData());
		RoutinesGameTest.forget(level);
		StoryLevel story = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
		StoryModule.setSource(l -> l == level ? Optional.of(story) : StoryModule.EXPORTS.apply(l));
		BlockPos bell = null;
		int half = Math.min(story.world().width(), story.world().height()) / 2 * 256 - 100;
		for (int x = -half; x < half && bell == null; x += 48) {
			for (int z = -half; z < half && bell == null; z += 48) {
				int fx = x, fz = z;
				if (story.places().stream().allMatch(p -> p.distance(fx, fz) > p.plan().radius() + 140)) bell = new BlockPos(x, GROUND + 1, z);
			}
		}
		check(bell != null, "No room for a fortress in the sample");
		for (int cx = bell.getX() - REACH >> 4; cx <= bell.getX() + REACH >> 4; cx++) {
			for (int cz = bell.getZ() - REACH >> 4; cz <= bell.getZ() + REACH >> 4; cz++) level.setChunkForced(cx, cz, true);
		}
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, bell.getX() + 2.5, GROUND + 1, bell.getZ() + 0.5, Set.of(), 0, 0, false);
		Scene scene = new Scene(level, player, bell);
		scene.clear();
		scene.set(0, 0, 0, Blocks.BELL.defaultBlockState());
		// Early in the morning, whatever time other tests have left.
		int ahead = Math.floorMod(24_500 - (int) (level.getDefaultClockTime() % 24_000), 24_000);
		level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().addTicks(clock, ahead));
		return scene;
	}

	/** A hall of two rooms, and fields: beds in the west, work and stores in the east. */
	private static void build(Scene scene) {
		scene.house(-14, -10, 8, 8, Blocks.OAK_DOOR);
		for (int i = 0; i < 5; i++) scene.bed(-13 + i, -9);
		scene.house(4, -10, 8, 8, Blocks.OAK_DOOR);
		scene.set(5, 0, -9, Blocks.CHEST.defaultBlockState());
		scene.set(10, 0, -9, Blocks.SMOKER.defaultBlockState());
		scene.set(10, 0, -7, Blocks.CAULDRON.defaultBlockState());
		scene.set(10, 0, -5, Blocks.STONECUTTER.defaultBlockState());
		for (int dx = 0; dx < 6; dx++) {
			scene.set(6 + dx, -1, 6, Blocks.FARMLAND.defaultBlockState());
			scene.set(6 + dx, 0, 6, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
		}
	}

	@GameTest(environment = "dfworlds-test:fortress", maxTicks = 6000)
	public void aBellAndBedsMakeAHomeForPeople(GameTestHelper helper) {
		Scene scene = prepare(helper);
		int[] left = new int[1];
		check(!Founding.found(scene.player(), scene.bell(), "Testhold"), "Founded without beds");
		build(scene);
		check(!Founding.found(scene.player(), scene.bell(), "123 !"), "Founded without a name");
		helper.startSequence()
			// The game notes new beds a little later.
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(scene.level(), scene.bell(), 32) == 5, "The beds are not found"))
			.thenExecute(() -> check(Founding.found(scene.player(), scene.bell(), "Testhold!"), "Five beds and a bell are not enough: " + Founding.problem(scene.player(), scene.living(), scene.bell())))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort() != null && scene.fort().settlers.size() == 5, "Nobody has come"))
			.thenExecute(() -> {
				StoryLevel story = scene.living().story();
				StoryLevel.PlacedSite place = scene.place();
				check(Names.title(place.site().name()).equals("Testhold"), "It is called " + place.site().name());
				check(story.placeAt(scene.bell().getX() + 20, scene.bell().getZ()).orElseThrow() == place, "Nobody can tell that this is a place");
				check(Discovery.standing(scene.level(), story, place).startsWith("A hamlet, founded by survivor"), Discovery.standing(scene.level(), story, place));
				check(StoryData.of(scene.level()).has(Deed.Kind.FOUNDED, place.site().id()), "Nobody remembers who founded it");
				check(scene.living().since().stream().anyMatch(e -> e.isType(Events.FOUNDED)), "History does not know of it");
				check(scene.stored(Items.BREAD) == 40, "No provisions");
				check(!Founding.found(scene.player(), scene.bell(), "Otherhold"), "Founded a second place in the first");
				check(scene.fort().settlers.values().stream().map(s -> s.job).toList().containsAll(List.of(Job.FARMER, Job.COOK)), "Nobody sees to the food");
				check(scene.mobs().stream().filter(m -> Inhabitants.homeId(m) == place.site().id()).allMatch(Mob::hasCustomName), "Settlers without names");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().settlers.keySet().stream().allMatch(id -> scene.body(id) != null
				&& scene.body(id).blockPosition().closerThan(scene.bell(), 40) && !scene.body(id).entityTags().contains("dfworlds.busy")), "They have not arrived"))
			// Wheat falls off if it was planted before the light had come back to ground that was just cleared.
			.thenExecute(() -> {
				for (int dx = 0; dx < 6; dx++) {
					if (scene.level().getBlockState(scene.bell().offset(6 + dx, 0, 6)).getBlock() instanceof CropBlock) continue;
					scene.set(6 + dx, -1, 6, Blocks.FARMLAND.defaultBlockState());
					scene.set(6 + dx, 0, 6, ((CropBlock) Blocks.WHEAT).getStateForAge(7));
				}
			})
			// Until they have looked around again.
			.thenIdle(650)
			.thenExecute(() -> {
				FortressView view = scene.living().forts().view(scene.player());
				check(view.name().equals("Testhold") && view.near() && view.commands() && view.people() == 5 && view.beds() == 5, "Shown wrongly: " + view);
				check(view.rooms().equals(List.of("Dormitory", "Storeroom", "Kitchen", "Brewery", "Mason's workshop")), "Rooms: " + view.rooms());

				List<Integer> people = List.copyOf(scene.fort().settlers.keySet());
				List<Job> jobs = List.of(Job.FARMER, Job.COOK, Job.MASON, Job.MASON, Job.SMITH);
				for (int i = 0; i < 5; i++) scene.living().forts().assign(scene.player(), people.get(i), jobs.get(i));
				scene.container(5, 0, -9).setItem(0, new ItemStack(Items.COBBLESTONE, 64));
				scene.shifts(1);
				List<FortData.Settler> at = people.stream().map(scene.fort().settlers::get).toList();
				check(scene.stored(Items.WHEAT) + 2 * (scene.stored(Items.BREAD) - 40) == 6, "The harvest is gone: " + at.get(0).note);
				check(scene.level().getBlockState(scene.bell().offset(6, 0, 6)).equals(((CropBlock) Blocks.WHEAT).getStateForAge(0)), "The field was not planted again");
				check(scene.stored(Items.STONE_BRICKS) >= 8 && !at.get(2).stuck, "The mason made nothing: " + at.get(2).note);
				check(at.get(3).note.equals("The workshop is taken"), "Two masons at one stonecutter: " + at.get(3).note);
				check(at.get(4).stuck && at.get(4).note.startsWith("Needs "), "A smith without a smithy: " + at.get(4).note);

				// The smith makes mechanisms instead, once there is iron.
				scene.living().forts().assign(scene.player(), people.get(4), Job.MECHANIC);
				Item mechanism = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "mechanism"));
				scene.shifts(1);
				check(at.get(4).stuck && at.get(4).note.startsWith("No "), "Mechanisms from nothing: " + at.get(4).note);
				scene.container(5, 0, -9).setItem(2, new ItemStack(Items.IRON_INGOT, 1));
				scene.container(5, 0, -9).setItem(3, new ItemStack(Items.COBBLESTONE, 32));
				scene.shifts(1);
				check(scene.stored(mechanism) == 4 && scene.stored(Items.IRON_INGOT) == 0, "The mechanic made " + scene.stored(mechanism) + ": " + at.get(4).note);
				scene.set(2, 0, 4, BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "stone_fall_trap")).defaultBlockState());
				scene.shifts(1);
				check(scene.container(2, 0, 4).countItem(Items.COBBLESTONE) == 5, "The mechanic does not load the trap: " + at.get(4).note);
				scene.set(2, 0, 4, Blocks.AIR.defaultBlockState());

				// The rest of the day. The smith takes up another trade.
				scene.living().forts().assign(scene.player(), people.get(4), Job.TRAINER);
				scene.container(5, 0, -9).setItem(1, new ItemStack(Items.BAMBOO, 20));
				AnimalScenes.cage(scene.level(), scene.bell().offset(0, 0, 6), Species.PANDA, null);
				scene.shifts(9);
				check(scene.stored(Items.BAMBOO) < 20 && !at.get(4).stuck, "Nobody trains the panda: " + at.get(4).note);
				check(scene.fort().clock >= 24_000 && scene.stored(Items.BREAD) <= 40 + 3 - 10, "Nobody ate: " + scene.stored(Items.BREAD));
				check(scene.stored(Items.HONEY_BOTTLE) < 16, "Nobody drank");
				check(people.stream().allMatch(id -> Society.thoughtsOf(scene.level(), id).stream().anyMatch(t -> t.key().equals("fort.bed"))), "Nobody minds where they sleep");

				var saved = FortData.CODEC.encodeStart(JsonOps.INSTANCE, FortData.of(scene.level())).getOrThrow();
				FortData.Fort loaded = FortData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().at(scene.fort().site).orElseThrow();
				check(loaded.bell.equals(scene.bell()) && loaded.clock == scene.fort().clock && scene.player().getUUID().equals(loaded.overseer)
					&& loaded.settlers.get(people.get(2)).job == Job.MASON && loaded.settlers.get(people.get(2)).practice.equals(at.get(2).practice), "The fortress was not saved");
				scene.house(-14, 2, 6, 6, Blocks.OAK_DOOR);
				for (int i = 0; i < 2; i++) scene.bed(-13 + i, 3);
			})
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(scene.level(), scene.bell(), 48) == 7, "The new beds are not found"))
			.thenWaitUntil(() -> helper.assertTrue(scene.living().isIdle(), "History is busy"))
			.thenExecute(() -> scene.shifts(10))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().settlers.size() == 7, "Nobody came for the free beds: " + scene.fort().settlers.size()))
			.thenExecute(() -> {
				scene.living().passNow(1);
				check(scene.fort().settlers.size() == 7 && scene.place().plan().fate().kind() == SiteFate.Kind.STANDING, "A season changed the fortress");
				for (BlockPos pos : BlockPos.betweenClosed(scene.bell().offset(-20, 0, -20), scene.bell().offset(20, 3, 20))) {
					if (scene.level().getBlockEntity(pos) instanceof Container container) container.clearContent();
				}
				scene.shifts(10 * Growth.HUNGER);
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.living().isIdle(), "History is busy"))
			.thenExecute(() -> scene.shifts(1))
			.thenExecute(() -> {
				check(scene.fort().hungryDays >= Growth.HUNGER, "Nobody is hungry after " + scene.fort().hungryDays + " days");
				check(scene.fort().settlers.size() < 7, "Everyone stays to starve");
			})
			.thenExecute(scene::close).thenSucceed();
	}

	/** The people of a ruin come back with names, and it is run like a fortress. Also if it was reclaimed long ago, before that was so. */
	@GameTest(environment = "dfworlds-test:fortress_ruin", maxTicks = 6000)
	public void aReclaimedRuinIsAFortress(GameTestHelper helper) {
		Scene scene = prepare(helper);
		StoryLevel.PlacedSite ruin = scene.living().story().places().stream()
			.filter(p -> p.plan().fate().kind().ruined() && Forts.canReclaim(scene.living(), p)).findFirst().orElseThrow();
		Scene there = new Scene(scene.level(), scene.player(), new BlockPos(ruin.centerX(), GROUND + 1, ruin.centerZ()));
		for (int cx = there.bell().getX() - REACH >> 4; cx <= there.bell().getX() + REACH >> 4; cx++) {
			for (int cz = there.bell().getZ() - REACH >> 4; cz <= there.bell().getZ() + REACH >> 4; cz++) there.level().setChunkForced(cx, cz, true);
		}
		there.clear();
		there.set(0, 0, 0, Blocks.BELL.defaultBlockState());
		for (int i = 0; i < 6; i++) there.bed(-3 + i, 3);
		there.player().teleportTo(there.level(), there.bell().getX() + 2.5, GROUND + 1, there.bell().getZ() + 0.5, Set.of(), 0, 0, false);
		int site = ruin.site().id();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(there.level(), there.bell(), 32) == 6, "The beds are not found"))
			.thenExecute(() -> check(Reclaiming.ring(there.level(), there.living().story(), there.player(), there.bell()), "Nobody heard the bell"))
			.thenWaitUntil(() -> helper.assertTrue(there.fort() != null && there.fort().settlers.size() == 6
				&& there.fort().settlers.keySet().stream().allMatch(id -> there.body(id) != null && there.body(id).hasCustomName()), "Its people have not come back"))
			.thenExecute(() -> {
				check(there.fort().site == site && there.place().plan().fate().kind() == SiteFate.Kind.STANDING, "Still a ruin");
				check(there.living().forts().view(there.player()).commands(), "Not run by who reclaimed it");
				// The next character of a player can take over by ringing the bell again.
				there.living().forts().forget(there.player());
				check(there.living().forts().ownedBy(there.player()).isEmpty(), "Still run by someone who is gone");
				check(Legends.takeOver(there.player(), there.bell()) && !Legends.takeOver(there.player(), there.bell()), "Nobody can take over, or twice");
				check(there.living().forts().view(there.player()).commands(), "Not run by who took over");
				// Players in tests all have the same name, and the place goes to whoever has the name in the deed.
				List.copyOf(there.level().players()).stream().filter(p -> p != there.player()).forEach(p -> there.level().getServer().getPlayerList().remove(p));
				// As in a world saved by an older version.
				there.level().getDataStorage().set(FortData.TYPE, new FortData());
				there.level().getDataStorage().set(LivingData.TYPE, new LivingData());
				StoryLevel again = LivingGameTest.copy(DfWorldsMod.library().load(ExportLibrary.SAMPLE));
				StoryModule.setSource(l -> l == there.level() ? Optional.of(again) : StoryModule.EXPORTS.apply(l));
				StoryData.of(there.level()).add(new Deed(Deed.Kind.RECLAIMED, site, site, there.living().story().year(), there.player().getGameProfile().name()));
			})
			.thenWaitUntil(() -> helper.assertTrue(there.fort() != null && there.fort().bell.equals(there.bell()), "A place reclaimed long ago is not taken over"))
			.thenExecute(() -> {
				there.clear();
				scene.close();
			}).thenSucceed();
	}

	/** Marks an area the way a player without the mod does, seen from the bell. */
	private static void order(Scene scene, String what, int x1, int y1, int z1, Side face1, int x2, int y2, int z2, Side face2) {
		int before = scene.fort().orders.size();
		Marking.mark(scene.player(), new Plan.Click(Groundwork.spotOf(scene.bell().offset(x1, y1, z1)), face1));
		Marking.mark(scene.player(), new Plan.Click(Groundwork.spotOf(scene.bell().offset(x2, y2, z2)), face2));
		Marking.order(scene.player(), what);
		check(scene.fort().orders.size() == before + 1, "Not ordered: " + what);
	}

	private static String waitingFor(Scene scene) {
		return scene.living().forts().view(scene.player()).orders().toString() + scene.fort().settlers.values().stream().map(s -> s.job + ": " + s.note).toList();
	}

	@GameTest(environment = "dfworlds-test:fortress_orders", maxTicks = 9000)
	public void settlersDigAndBuildWhatIsMarked(GameTestHelper helper) {
		Scene scene = prepare(helper);
		build(scene);
		// A hill in the south, with ore in it, water at its back, and something that a player built.
		for (BlockPos pos : BlockPos.betweenClosed(scene.bell().offset(-16, 0, 9), scene.bell().offset(-8, 4, 17))) scene.level().setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
		scene.set(-12, 1, 11, Blocks.IRON_ORE.defaultBlockState());
		scene.set(-13, 0, 11, Blocks.STONE_BRICKS.defaultBlockState());
		scene.set(-11, 1, 14, Blocks.WATER.defaultBlockState());
		scene.set(-12, 5, 14, Blocks.TORCH.defaultBlockState());
		// A tree, and a cabin of logs.
		for (int dy = 0; dy < 5; dy++) scene.set(16, dy, 14, Blocks.OAK_LOG.defaultBlockState());
		for (BlockPos pos : BlockPos.betweenClosed(scene.bell().offset(14, 4, 12), scene.bell().offset(18, 5, 16))) {
			if (scene.level().getBlockState(pos).isAir()) scene.level().setBlock(pos, Blocks.OAK_LEAVES.defaultBlockState(), 2);
		}
		for (int dy = 0; dy < 3; dy++) scene.set(13, dy, 18, Blocks.OAK_LOG.defaultBlockState());
		Map<BlockPos, BlockState> before = new HashMap<>();
		List<Plan> plans = new ArrayList<>();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(scene.level(), scene.bell(), 32) == 5, "The beds are not found"))
			.thenExecute(() -> check(Founding.found(scene.player(), scene.bell(), "Delvehold"), "Not founded"))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort() != null && scene.fort().settlers.size() == 5 && arrived(scene.level()) == 5, "They have not arrived"))
			.thenExecute(() -> {
				Marking.takeRod(scene.player());
				scene.player().getInventory().setSelectedSlot(scene.player().getInventory().findSlotMatchingItem(Marking.createRod()));
				check(Marking.holdsRod(scene.player()), "No marking rod");
				List<Job> jobs = List.of(Job.MINER, Job.MINER, Job.MASON, Job.CARPENTER, Job.WOODCUTTER);
				List<Integer> people = List.copyOf(scene.fort().settlers.keySet());
				for (int i = 0; i < 5; i++) scene.living().forts().assign(scene.player(), people.get(i), jobs.get(i));
				Container chest = scene.container(5, 0, -9);
				// Not enough for the house, until the mason has made more.
				chest.setItem(0, new ItemStack(Items.STONE_BRICKS, 40));
				chest.setItem(1, new ItemStack(Items.OAK_PLANKS, 20));
				chest.setItem(2, new ItemStack(Items.TORCH, 4));
				chest.setItem(3, new ItemStack(Items.OAK_LOG, 16));
				chest.setItem(4, new ItemStack(Items.GLASS_PANE, 8));
				for (BlockPos pos : BlockPos.betweenClosed(scene.bell().offset(-20, -2, -20), scene.bell().offset(20, 9, 20))) before.put(pos.immutable(), scene.level().getBlockState(pos));

				order(scene, "dig 6", -13, 0, 9, Side.NORTH, -11, 2, 9, Side.NORTH);
				order(scene, "dig 4", -16, 4, 16, Side.UP, -14, 4, 17, Side.UP);
				order(scene, "stairs", -9, 4, 17, Side.UP, -9, 4, 14, Side.UP);
				order(scene, "house 2 stone_bricks", 0, -1, 10, Side.UP, 4, -1, 14, Side.UP);
				order(scene, "walls 2 oak_planks", -4, -1, 16, Side.UP, 1, -1, 16, Side.UP);
				order(scene, "fell", 13, 0, 12, Side.UP, 18, 0, 18, Side.UP);
				scene.fort().orders.forEach(o -> plans.add(o.plan()));
				check(scene.living().forts().order(scene.player(), new Plan(PlanKind.DIG, new Spot(0, 0, 0), new Spot(1, 1, 1), Side.DOWN, "")).isPresent(), "They work anywhere in the world");
				var saved = FortData.CODEC.encodeStart(JsonOps.INSTANCE, FortData.of(scene.level())).getOrThrow();
				check(FortData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().at(scene.fort().site).orElseThrow().orders.equals(scene.fort().orders), "The orders were not saved");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.mobs().stream().anyMatch(m -> m.getMainHandItem().is(Items.IRON_PICKAXE)), "Nobody took a pickaxe"))
			.thenWaitUntil(() -> helper.assertTrue(waitingFor(scene).contains("more stone bricks"), "The mason does not run out: " + waitingFor(scene)))
			.thenExecute(() -> scene.container(5, 0, -9).setItem(20, new ItemStack(Items.STONE_BRICKS, 64)))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().orders.isEmpty(), "Not done yet: " + waitingFor(scene)))
			.thenExecute(() -> {
				before.forEach((pos, state) -> {
					Spot spot = Groundwork.spotOf(pos);
					boolean marked = plans.stream().anyMatch(p -> {
						// Its roof sticks out.
						int out = p.kind() == PlanKind.HOUSE ? 1 : 0;
						return spot.x() >= p.low().x() - out && spot.y() >= p.low().y() && spot.z() >= p.low().z() - out
							&& spot.x() <= p.high().x() + out && spot.y() <= p.high().y() && spot.z() <= p.high().z() + out;
					});
					BlockState now = scene.level().getBlockState(pos);
					// Doors open, wheat grows, grass dies, leaves fall, and water tells its neighbours.
					boolean same = now.is(state.getBlock()) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.OAK_LEAVES) || state.is(Blocks.FARMLAND) || state.is(Blocks.WHEAT);
					check(marked || same, "Changed what was not marked, at " + pos.subtract(scene.bell()) + ": " + state + " to " + now);
				});
				for (int dz = 9; dz < 12; dz++) check(scene.level().getBlockState(scene.bell().offset(-12, 0, dz)).isAir(), "No tunnel at " + dz);
				check(scene.level().getBlockState(scene.bell().offset(-15, 1, 17)).isAir() && scene.level().getBlockState(scene.bell().offset(-15, 0, 17)).is(Blocks.STONE), "No pit, or too deep");
				check(scene.level().getBlockState(scene.bell().offset(-13, 0, 11)).is(Blocks.STONE_BRICKS), "They dug away what a player built");
				check(scene.level().getBlockState(scene.bell().offset(-11, 1, 13)).is(Blocks.STONE), "They let the water in");
				check(scene.level().getBlockState(scene.bell().offset(-9, 4, 17)).is(Blocks.COBBLESTONE_STAIRS) && scene.level().getBlockState(scene.bell().offset(-9, 1, 14)).is(Blocks.COBBLESTONE_STAIRS), "No stairs");
				check(scene.stored(Items.RAW_IRON) > 0 && scene.stored(Items.COBBLESTONE) > 0, "What they dug out is gone");
				check(scene.level().getBlockState(scene.bell().offset(0, 1, 16)).is(Blocks.OAK_PLANKS), "No wall");
				check(scene.level().getBlockState(scene.bell().offset(16, 4, 14)).isAir() && scene.level().getBlockState(scene.bell().offset(13, 2, 18)).is(Blocks.OAK_LOG), "Not the tree, or the cabin too");
				BlockPos house = scene.bell().offset(0, 0, 10);
				check(scene.level().getBlockState(house.offset(2, 4, 2)).is(Blocks.STONE_BRICK_SLAB) && scene.level().getBlockState(house.offset(0, 2, 2)).is(Blocks.STONE_BRICK_STAIRS), "No roof");
				check(scene.level().getBlockState(house.offset(0, 1, 0)).is(BlockTags.LOGS) && scene.level().getBlockState(house.offset(0, 1, 2)).is(Blocks.GLASS_PANE), "No posts or windows");
				check(scene.level().getBlockState(house.offset(2, 0, 0)).getBlock() instanceof DoorBlock && scene.level().getBlockState(house.offset(2, 1, 0)).getBlock() instanceof DoorBlock, "No door to the bell");
				check(scene.level().getBlockState(house.offset(2, 1, 3)).is(Blocks.WALL_TORCH), "No light");
				// What they built counts as a room.
				scene.level().setBlockAndUpdate(house.offset(1, 0, 3), Blocks.GRINDSTONE.defaultBlockState());
				check(scene.living().forts().view(scene.player()).rooms().contains("Barracks"), "The house is no room: " + scene.living().forts().view(scene.player()).rooms());
			})
			.thenWaitUntil(() -> helper.assertTrue(arrived(scene.level()) == 5 && scene.mobs().stream().noneMatch(m -> m.getMainHandItem().is(Items.IRON_PICKAXE)), "They do not come back"))
			.thenExecute(scene::close).thenSucceed();
	}

	/** Lets the place reach the end of this day of its own. */
	private static void endOf(Scene scene, long day) {
		scene.fort().clock = day * Forts.DAY - SHIFT / 2;
		scene.shifts(1);
	}

	/** The next demand of this kind from the noble, which they have just made. */
	private static Demand waitForDemand(Scene scene, boolean luxury) {
		FortData.Fort fort = scene.fort();
		String race = scene.living().story().world().figure(fort.noble.figure).race();
		for (long day = fort.clock / Forts.DAY + 1; day < 1000; day++) {
			Demand demand = Demand.on(fort.noble.figure, race, day);
			if (demand == null || demand.luxury() != luxury || demand.until() - day < 5 || demand.key().equals(fort.noble.last)) continue;
			endOf(scene, day);
			check(demand.key().equals(fort.noble.wish), "The noble wants " + fort.noble.wish + ", not " + demand);
			return demand;
		}
		throw new IllegalStateException("A noble who wants nothing");
	}

	private static void put(Scene scene, String item, int count) {
		int slot = 0;
		for (int left = count; left > 0; slot++) {
			Container chest = scene.container(5, 0, -9);
			if (!chest.getItem(slot).isEmpty()) continue;
			ItemStack stack = new ItemStack(Purse.item(item));
			stack.setCount(Math.min(left, stack.getMaxStackSize()));
			left -= stack.getCount();
			chest.setItem(slot, stack);
		}
	}

	@GameTest(environment = "dfworlds-test:fortress_court", maxTicks = 6000)
	public void traderAndNobleComeToALargerPlace(GameTestHelper helper) {
		Scene scene = prepare(helper);
		build(scene);
		// Eight more beds, and a bedroom.
		scene.house(-14, 2, 9, 8, Blocks.OAK_DOOR);
		for (int i = 0; i < 7; i++) scene.bed(-13 + i, 3);
		scene.bed(-13, 6);
		scene.house(-4, -10, 5, 5, Blocks.OAK_DOOR);
		scene.bed(-3, -9);
		LivingWorld living = scene.living();
		Caravans caravans = living.caravans();
		caravans.quiet = true;
		CaravanData.Caravan[] guests = new CaravanData.Caravan[1];
		Deal[] deals = new Deal[2];
		int[] noble = new int[1], before = new int[2];
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(scene.level(), scene.bell(), 32) == 14, "The beds are not found: " + Forts.beds(scene.level(), scene.bell(), 32)))
			.thenExecute(() -> check(Founding.found(scene.player(), scene.bell(), "Courthold"), "Not founded"))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort() != null && scene.fort().settlers.size() == 7 && living.isIdle(), "Nobody has come"))
			.thenExecute(() -> {
				put(scene, "bread", 640);
				endOf(scene, 1);
				check(scene.fort().noble == null && !scene.fort().awaitsNoble, "A noble in a hamlet");
			})
			.thenWaitUntil(() -> helper.assertTrue(living.isIdle(), "History is busy"))
			.thenExecute(() -> living.settle(scene.fort().site, 12 - scene.living().story().residents().of(scene.fort().site).size()))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().settlers.size() == 12 && living.isIdle(), scene.fort().settlers.size() + " people"))
			.thenExecute(() -> endOf(scene, 2))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().noble != null && living.isIdle() && scene.fort().settlers.containsKey(scene.fort().noble.figure), "No noble has come"))
			.thenExecute(() -> {
				noble[0] = scene.fort().noble.figure;
				for (String words : List.of("2 blocks of iron", "4 bottles o' enchanting", "84 wheat", "2 lanterns", "3 oak saplings")) {
					String item = switch (words.substring(2, 4)) { case "bl" -> "iron_block"; case "bo" -> "experience_bottle"; case " w" -> "wheat"; case "la" -> "lantern"; default -> "oak_sapling"; };
					check(Purse.describe(item, Integer.parseInt(words.substring(0, words.indexOf(' ')))).equals(words), "Said wrongly: " + words);
				}
				check(scene.fort().settlers.get(noble[0]).job == Job.NONE, "A noble with a job");
				living.forts().assign(scene.player(), noble[0], Job.MINER);
				check(scene.fort().settlers.get(noble[0]).job == Job.NONE, "A noble in the mines");
				FortressView view = living.forts().view(scene.player());
				check(view.settlers().getFirst().office().startsWith("Baron") && view.mostDeals() == 4, "Shown wrongly: " + view);

				Demand mandate = waitForDemand(scene, false);
				var speaker = living.story().world().figure(noble[0]);
				check(living.forts().court().replies(scene.player(), speaker).size() == 2, "Nothing to say to a noble");
				check(living.forts().court().answer(scene.player(), speaker, "court.ask").words().contains(Purse.describe(mandate)), "They do not say what they want");
				int others = (int) scene.fort().settlers.values().stream().filter(s -> s.restsUntil > scene.fort().clock).count();
				check(others == 0, "Someone was beaten too early");
				endOf(scene, mandate.until());
				check(scene.fort().noble.unmet == 1 && scene.fort().settlers.values().stream().filter(s -> s.restsUntil > scene.fort().clock).count() == 1, "Nobody was beaten");

				Demand luxury = waitForDemand(scene, true);
				put(scene, luxury.item(), luxury.count());
				endOf(scene, scene.fort().clock / Forts.DAY + 1);
				check(scene.fort().noble.unmet == 0 && scene.fort().noble.wish.isEmpty(), "They do not take what lies in the stores");
				check(scene.stored(Mint.item(Coins.Coin.SILVER)) == luxury.reward() && scene.stored(Purse.item(luxury.item())) == 0, "They did not pay");

				Demand other = waitForDemand(scene, true);
				scene.player().addItem(new ItemStack(Purse.item(other.item()), other.count()));
				living.forts().court().answer(scene.player(), speaker, "court.give");
				check(scene.fort().noble.wish.isEmpty() && Money.of(scene.player()) / 10 == other.reward(), "They do not take it from the player's hand");

				scene.level().getGameRules().set(HistoryRules.CARAVANS, true, scene.level().getServer());
				// The bell stands too far from everything for a caravan to come by itself.
				int home = living.story().places().stream().map(p -> p.site().id()).filter(id -> id != scene.fort().site && caravans.commerce().holderOf(id).isPresent()).findFirst().orElseThrow();
				Road way = new Road(List.of(new Road.Point(scene.bell().getX() - 200, scene.bell().getZ() + 3), new Road.Point(scene.bell().getX(), scene.bell().getZ() + 3)));
				guests[0] = caravans.send(home, scene.fort().site, way, way.length() - 1);
				guests[0].holdup = null;
			})
			.thenWaitUntil(() -> helper.assertTrue(guests[0].isResting() && caravans.trainOf(guests[0]).isPresent(), "The traders do not arrive"))
			.thenExecute(() -> {
				Bargains bargains = living.forts().bargains();
				List<Deal> offers = bargains.offers(scene.fort(), guests[0]);
				check(offers.size() == Deal.OFFERS, "Offers: " + offers);
				deals[0] = offers.stream().filter(o -> !o.given().equals(Work.ALE)).findFirst().orElseThrow();
				deals[1] = offers.stream().filter(o -> o != deals[0]).findFirst().orElseThrow();
				CaravanTalk talk = new CaravanTalk(caravans, scene.level(), living.story(), scene.player(), caravans.trainOf(guests[0]).orElseThrow());
				talk.reply(CaravanTalk.DEAL);
				talk.reply(CaravanTalk.AGREE + "nothing/everything");
				check(scene.fort().deals.isEmpty(), "A deal that nobody offered");
				talk.reply(CaravanTalk.AGREE + deals[0].given() + "/" + deals[0].gotten());
				check(scene.fort().deals.size() == 1 && bargains.offers(scene.fort(), guests[0]).size() == Deal.OFFERS - 1, "No deal");
				Container chest = scene.container(5, 0, -9);
				chest.clearContent();
				put(scene, deals[0].given(), deals[0].givenCount() + 3);
				// Nobody makes or uses up any of it meanwhile.
				List.copyOf(scene.fort().settlers.keySet()).forEach(id -> living.forts().assign(scene.player(), id, Job.NONE));
				before[0] = scene.stored(Purse.item(deals[0].given()));
				before[1] = scene.stored(Purse.item(deals[0].gotten()));
				var saved = FortData.CODEC.encodeStart(JsonOps.INSTANCE, FortData.of(scene.level())).getOrThrow();
				FortData.Fort loaded = FortData.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow().at(scene.fort().site).orElseThrow();
				check(loaded.deals.equals(scene.fort().deals) && loaded.noble.figure == noble[0] && loaded.noble.last.equals(scene.fort().noble.last), "Deals and nobles were not saved");
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.fort().deals.getFirst().served() == guests[0].id, "Nobody brings the goods"))
			.thenExecute(() -> {
				check(scene.stored(Purse.item(deals[0].given())) == before[0] - deals[0].givenCount() && scene.stored(Purse.item(deals[0].gotten())) == before[1] + deals[0].gottenCount(), "Exchanged wrongly: " + deals[0]);
				Bargains bargains = living.forts().bargains();
				scene.emptyStores();
				check(bargains.agree(scene.fort(), guests[0], deals[1]), "No second deal");
				FortressView view = living.forts().view(scene.player());
				check(view.deals().size() == 2 && view.deals().get(1).stuck(), "Shown wrongly: " + view.deals());
				bargains.departing(guests[0]);
				check(scene.fort().deals.get(1).missed() == 0, "The first visit counts already");
				for (int visit = 1; visit <= Deal.PATIENCE; visit++) {
					check(scene.fort().deals.size() == 2, "Out of patience after " + visit);
					bargains.departing(new CaravanData.Caravan(guests[0].id + visit, guests[0].home, guests[0].market, guests[0].civ, -1, guests[0].way, 1));
				}
				check(scene.fort().deals.isEmpty(), "They wait forever: " + scene.fort().deals);

				check(living.forts().court().answer(scene.player(), living.story().world().figure(noble[0]), "court.leave") != null && scene.fort().noble == null, "The noble stays");
				scene.level().getGameRules().set(HistoryRules.CARAVANS, false, scene.level().getServer());
			})
			.thenWaitUntil(() -> helper.assertTrue(living.isIdle() && !scene.fort().settlers.containsKey(noble[0]), "The noble does not leave"))
			.thenExecute(scene::close).thenSucceed();
	}

	/** For the test in the real client: one settler is a noble who wants something, and one deal is made. */
	public static void prepareCourt(ServerPlayer player) {
		Scene scene = new Scene(player.level(), player, bellOf(player.level()));
		Forts forts = scene.living().forts();
		forts.court().ennoble(scene.fort(), List.copyOf(scene.fort().settlers.keySet()).getLast());
		waitForDemand(scene, true);
	}

	/** Has traders arrive at the bell. */
	public static void bringTraders(ServerPlayer player) {
		player.level().getGameRules().set(HistoryRules.CARAVANS, true, player.level().getServer());
		Scene scene = new Scene(player.level(), player, bellOf(player.level()));
		Caravans caravans = scene.living().caravans();
		CaravanData.Caravan guests = caravans.visit(scene.fort().site, caravans.commerce()).orElseThrow();
		guests.holdup = null;
		guests.travelled = guests.way.length() - 1;
	}

	private static CaravanData.Caravan guests(ServerLevel level) {
		int site = FortData.of(level).all().iterator().next().site;
		return StoryModule.livingOf(level).orElseThrow().caravans().all().stream().filter(c -> c.market == site && c.isResting()).findFirst().orElse(null);
	}

	public static boolean tradersRest(ServerLevel level) {
		return guests(level) != null && StoryModule.livingOf(level).orElseThrow().caravans().trainOf(guests(level)).isPresent();
	}

	/** Asks the traders for a deal, or takes the first that they offer. */
	public static void deal(ServerPlayer player, boolean agree) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		CaravanData.Caravan guests = guests(player.level());
		Deal first = living.forts().bargains().offers(FortData.of(player.level()).all().iterator().next(), guests).getFirst();
		new CaravanTalk(living.caravans(), player.level(), living.story(), player, living.caravans().trainOf(guests).orElseThrow())
			.reply(agree ? CaravanTalk.AGREE + first.given() + "/" + first.gotten() : CaravanTalk.DEAL);
	}

	@GameTest(environment = "dfworlds-test:fortress_siege", maxTicks = 3600)
	public void guardsAndWallsHoldAFortress(GameTestHelper helper) {
		Scene scene = prepare(helper);
		build(scene);
		LivingData[] data = {LivingData.of(scene.level())};
		BlockState alarm = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "siege_alarm")).defaultBlockState();
		helper.startSequence()
			.thenWaitUntil(() -> helper.assertTrue(Forts.beds(scene.level(), scene.bell(), 32) == 5, "The beds are not found"))
			.thenExecute(() -> check(Founding.found(scene.player(), scene.bell(), "Wallhold"), "Not founded"))
			.thenWaitUntil(() -> helper.assertTrue(scene.fort() != null && scene.fort().settlers.keySet().stream().allMatch(id -> scene.body(id) != null) && scene.fort().settlers.size() == 5, "Nobody has come"))
			.thenExecute(() -> {
				Container chest = scene.container(5, 0, -9);
				chest.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
				chest.setItem(1, new ItemStack(Items.IRON_SWORD));
				chest.setItem(2, new ItemStack(Items.IRON_CHESTPLATE));
				chest.setItem(3, new ItemStack(Items.GOLD_INGOT, 30));
				List<Integer> people = List.copyOf(scene.fort().settlers.keySet());
				people.forEach(id -> scene.living().forts().assign(scene.player(), id, Job.NONE));
				scene.set(-3, 0, 5, alarm);
				scene.living().forts().assign(scene.player(), people.getFirst(), Job.GUARD);
				scene.shifts(1);
				Villager guard = scene.body(people.getFirst());
				check(Guards.isGuard(guard) && guard.getMainHandItem().is(Items.DIAMOND_SWORD) && guard.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE),
					"The guard has " + guard.getMainHandItem() + " and " + guard.getItemBySlot(EquipmentSlot.CHEST));
				check(!chest.getItem(1).isEmpty() && chest.getItem(0).isEmpty(), "The guard's sword is still in the chest");
				// Back to other work, and the weapons go back too.
				scene.living().forts().assign(scene.player(), people.getFirst(), Job.MINER);
				check(guard.getMainHandItem().isEmpty() && scene.stored(Items.DIAMOND_SWORD) == 1 && !Guards.isGuard(guard), "The sword is gone");
				for (int i = 0; i < 3; i++) scene.living().forts().assign(scene.player(), people.get(i), Job.GUARD);
				scene.shifts(1);

				boolean coming = false;
				for (int season = 0; season < 100 && !coming; season++) {
					coming = scene.living().raidNow(scene.fort().site) && !data[0].assault().orElseThrow().raid().isBeast();
					if (!coming) {
						data[0].setAssault(null);
						scene.living().passNow(1);
					}
				}
				check(coming, "No enemies in all these years");
				Raid raid = data[0].assault().orElseThrow().raid();
				check(raid.size() == Growth.besiegers(scene.fort().settlers.size()), "An army of " + raid.size());
			})
			.thenWaitUntil(() -> helper.assertTrue(data[0].assault().orElseThrow().hasArrived(), "They do not come"))
			.thenIdle(40)
			.thenExecute(() -> {
				check(scene.level().getSignal(scene.bell().offset(-3, 0, 5), Direction.NORTH) > 0, "The alarm is silent");
				List<Mob> raiders = scene.living().raids().raiders();
				check(!raiders.isEmpty() && raiders.stream().allMatch(r -> r.blockPosition().distSqr(scene.bell()) > 30 * 30), "Raiders came out of nowhere");
				check(scene.mobs().stream().noneMatch(m -> m.entityTags().contains("dfworlds.defender")), "Defenders came out of nowhere");
				// Closer, so that the guards meet them now.
				raiders.forEach(r -> r.teleportTo(scene.bell().getX() + 6.5, GROUND + 1, scene.bell().getZ() + 12.5));
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.mobs().stream().anyMatch(m -> m instanceof Villager v && Guards.isFighting(v)), "No guard fights"))
			.thenWaitUntil(() -> helper.assertTrue(scene.living().raids().raiders().stream().anyMatch(r -> r.getHealth() < r.getMaxHealth())
				|| data[0].assault().filter(a -> a.fallen() > 0).isPresent(), "No guard hits anyone"))
			.thenExecute(() -> scene.living().raids().raiders().forEach(r -> r.hurtServer(scene.level(), scene.level().damageSources().playerAttack(scene.player()), 10_000)))
			.thenWaitUntil(() -> helper.assertTrue(data[0].assault().isEmpty() && scene.living().isIdle(), "The siege goes on without raiders"))
			.thenWaitUntil(() -> helper.assertTrue(scene.level().getBlockState(scene.bell().offset(-3, 0, 5)).equals(alarm), "The alarm does not stop"))
			.thenExecute(() -> {
				check(scene.stored(Items.GOLD_INGOT) == 30, "They lost and took the gold");
				check(scene.living().since().stream().anyMatch(e -> History.id(e, History.SITE) == scene.fort().site && History.text(e, "held").equals("true")), "History does not know that it held");
				// The next ones find a door of wood, and nobody to stop them.
				List.copyOf(scene.fort().settlers.keySet()).forEach(id -> scene.living().forts().assign(scene.player(), id, Job.NONE));
				boolean coming = false;
				for (int season = 0; season < 100 && !coming; season++) {
					coming = scene.living().raidNow(scene.fort().site) && !data[0].assault().orElseThrow().raid().isBeast();
					if (!coming) {
						data[0].setAssault(null);
						scene.living().passNow(1);
					}
				}
				check(coming, "No enemies in all these years");
			})
			.thenWaitUntil(() -> helper.assertTrue(data[0].assault().orElseThrow().hasArrived(), "They do not come"))
			.thenExecute(() -> {
				List<Mob> raiders = scene.living().raids().raiders();
				scene.mobs().stream().filter(m -> m instanceof Villager).forEach(Mob::discard);
				// A settler may have left it open, and nobody breaks an open door. Fast raiders may have broken it already.
				BlockPos door = scene.bell().offset(8, 0, -3);
				BlockState state = scene.level().getBlockState(door);
				if (state.getBlock() instanceof DoorBlock wood) wood.setOpen(null, scene.level(), state, door, false);
				raiders.forEach(r -> r.teleportTo(scene.bell().getX() + 8.5, GROUND + 1, scene.bell().getZ() - 1.5));
			})
			.thenWaitUntil(() -> helper.assertTrue(scene.level().getBlockState(scene.bell().offset(8, 0, -3)).isAir(), "The door holds: " + scene.living().raids().raiders().stream()
				.map(m -> m.getName().getString() + " at " + m.blockPosition().subtract(scene.bell()) + " after " + m.getTarget()).toList()))
			.thenExecute(() -> {
				scene.living().raids().raiders().forEach(r -> r.teleportTo(scene.bell().getX() + 3.5, GROUND + 1, scene.bell().getZ() + 0.5));
				data[0].setAssault(data[0].assault().orElseThrow().fighting(5 * 60 * 20));
			})
			.thenWaitUntil(() -> helper.assertTrue(data[0].assault().isEmpty() && scene.living().isIdle(), "The siege does not end"))
			.thenExecute(() -> {
				check(scene.stored(Items.GOLD_INGOT) == 20, "They won, and left " + scene.stored(Items.GOLD_INGOT) + " gold");
				check(scene.place().plan().fate().kind() == SiteFate.Kind.STANDING, "One defeat ended the fortress");
			})
			.thenExecute(scene::close).thenSucceed();
	}
}
