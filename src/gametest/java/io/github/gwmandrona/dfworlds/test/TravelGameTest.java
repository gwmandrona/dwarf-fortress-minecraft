package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.travel.Danger;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import io.github.gwmandrona.dfworlds.travel.TravelPayloads;
import io.github.gwmandrona.dfworlds.travel.TravelRules;
import io.github.gwmandrona.dfworlds.ui.InterfaceModule;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;

/** Journeys across the sample world, on a real server. */
public class TravelGameTest {
	private static StoryLevel story(ServerPlayer player) {
		return StoryModule.storyOf(player.level()).orElseThrow();
	}

	private static TravelView.Goal place(int id) {
		return new TravelView.Goal(false, id);
	}

	/** Standing towns on the surface, from west to east. Other tests let centuries pass, so ask how they fare now. */
	private static List<StoryLevel.PlacedSite> towns(StoryLevel story) {
		return story.places().stream().filter(p -> List.of("town", "hamlet", "forest retreat").contains(p.site().type()) && p.site().ownerId() >= 0
			&& !p.plan().underground() && !p.plan().fate().kind().ruined()).sorted(Comparator.comparingInt(StoryLevel.PlacedSite::centerX)).toList();
	}

	/** Test servers run thousands of ticks a second, and new land takes seconds. */
	private static final int WAIT = 150_000;

	private static final Map<UUID, Set<ChunkPos>> AWAKE = new HashMap<>();

	/**
	 * The test server keeps no land around players awake, so everyone in it would be put away. A real game does.
	 * Returns false while the land is still asleep.
	 */
	private static boolean keepAwake(ServerPlayer player) {
		Set<ChunkPos> awake = AWAKE.computeIfAbsent(player.getUUID(), id -> new HashSet<>());
		ChunkPos.rangeClosed(player.chunkPosition(), 2).filter(awake::add).toList().forEach(chunk -> player.level().setChunkForced(chunk.x(), chunk.z(), true));
		return player.level().isPositionEntityTicking(player.blockPosition());
	}

	private static ServerPlayer traveler(GameTestHelper helper) {
		return traveler(helper, 0);
	}

	/** A player outside one of the {@link #towns}, who knows every town but no other place, and whom nobody hates. */
	private static ServerPlayer traveler(GameTestHelper helper, int town) {
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		player.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		StoryLevel.PlacedSite start = towns(story(player)).get(town);
		BlockPos spot = SafeGround.near(export, story(player).ground(), start.centerX() + start.plan().radius() + 24, start.centerZ(), 24).orElseThrow();
		player.teleportTo(export, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 0, 0, true);
		player.setOnGround(true);
		towns(story(player)).forEach(known -> StoryData.of(export).journal(player.getUUID()).visitedSites().add(known.site().id()));
		return player;
	}

	private static <M extends Mob> M spawn(ServerPlayer player, EntityType<M> type) {
		M mob = type.create(player.level(), null, player.blockPosition(), EntitySpawnReason.EVENT, false, false);
		player.level().addFreshEntity(mob);
		return mob;
	}

	/** Takes the player out of the towns that later tests use. */
	private static void leave(ServerPlayer player) {
		Set<ChunkPos> awake = AWAKE.remove(player.getUUID());
		if (awake != null) {
			// Another test may still need the same land.
			awake.stream().filter(chunk -> AWAKE.values().stream().noneMatch(others -> others.contains(chunk)))
				.forEach(chunk -> player.level().setChunkForced(chunk.x(), chunk.z(), false));
		}
		player.level().getServer().getPlayerList().remove(player);
	}

	private static String problem(ServerPlayer player, TravelView.Goal goal) {
		return Journeys.plan(player, goal).orElseThrow().problem();
	}

	@GameTest
	public void journeysSurviveSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		TravelPayloads.Ask ask = new TravelPayloads.Ask(new TravelView.Goal(true, 3), true);
		TravelPayloads.Ask.CODEC.encode(buffer, ask);
		helper.assertValueEqual(ask, TravelPayloads.Ask.CODEC.decode(buffer), "question");
		List<TravelView.Point> path = List.of(new TravelView.Point(-3000, 20), new TravelView.Point(5, -8));
		TravelPayloads.Offer offer = new TravelPayloads.Offer(new TravelView(place(7), "Oakhall", "", 3000, "about 12 hours", "at dawn", Danger.Level.HIGH,
			List.of("bandits"), "Nambi", "Urist", path));
		TravelPayloads.Offer.CODEC.encode(buffer, offer);
		helper.assertValueEqual(offer, TravelPayloads.Offer.CODEC.decode(buffer), "offer");
		TravelPayloads.Underway underway = new TravelPayloads.Underway("Oakhall", 50, path);
		TravelPayloads.Underway.CODEC.encode(buffer, underway);
		helper.assertValueEqual(underway, TravelPayloads.Underway.CODEC.decode(buffer), "journey");
		TravelPayloads.Arrived.CODEC.encode(buffer, new TravelPayloads.Arrived(true));
		helper.assertTrue(TravelPayloads.Arrived.CODEC.decode(buffer).there(), "The arrival changed on the way");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:travel", maxTicks = WAIT)
	public void everyoneWhoFollowsComesAlong(GameTestHelper helper) {
		ServerPlayer player = traveler(helper);
		ServerLevel level = player.level();
		level.getGameRules().set(TravelRules.AMBUSHES, false, level.getServer());
		StoryLevel.PlacedSite goal = towns(story(player)).getLast();
		HistoricalFigure friend = new HistoricalFigure(8800, "urist lancerock", "DWARF", "MALE", HistoricalFigure.MALE, 50, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", 8800, 100)), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
		Standing.change(player, 8800, Fellowship.TRUSTED);
		player.getFoodData().setSaturation(0);
		List<Mob> mobs = new ArrayList<>();
		helper.succeedWhen(() -> {
			helper.assertTrue(keepAwake(player), "The land is not awake");
			if (mobs.isEmpty()) {
				Villager joins = (Villager) NamedCreatures.spawn(level, player.blockPosition(), friend);
				helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, joins, friend, false), "answer");
				mobs.add(joins);
				for (int i = 0; i < 3; i++) {
					Wolf wolf = spawn(player, EntityTypes.WOLF);
					mobs.add(wolf);
					if (i < 2) {
						wolf.tame(player);
						wolf.setOrderedToSit(i == 1);
					}
				}
				TravelView view = Journeys.setOut(player, place(goal.site().id())).orElseThrow();
				helper.assertValueEqual("", view.problem(), "problem");
				helper.assertTrue(view.company().startsWith(joins.getName().getString() + " and "), "Wrong company: " + view);
				helper.assertTrue(view.blocks() > 1000 && view.path().size() > 3, "This is no journey: " + view);
				helper.assertValueEqual("You are on your way already.", problem(player, place(goal.site().id())), "problem on the way");
			}
			Villager companion = (Villager) mobs.getFirst();
			Mob dog = mobs.get(1), sitting = mobs.get(2), wild = mobs.get(3);
			helper.assertTrue(goal.distance(player.getBlockX(), player.getBlockZ()) <= 24, "Not there yet");
			helper.assertTrue(level.noCollision(player) && !player.isInWater(), "The player is stuck in something");
			helper.assertTrue(companion.distanceTo(player) < 12 && dog.distanceTo(player) < 12, "A friend was left behind");
			helper.assertFalse(companion.isInWall() || dog.isInWall(), "A friend is stuck in something");
			helper.assertTrue(sitting.distanceTo(player) > 500 && wild.distanceTo(player) > 500, "Someone came who should not have");
			int food = player.getFoodData().getFoodLevel();
			helper.assertTrue(food < 20 && food >= 7, "Food is " + food);
			helper.assertValueEqual("You are already there.", problem(player, place(goal.site().id())), "problem at the goal");
			Companions.part(companion);
			mobs.forEach(Mob::discard);
			level.getGameRules().set(TravelRules.AMBUSHES, true, level.getServer());
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:travel", maxTicks = WAIT)
	public void ridersStayInTheSaddle(GameTestHelper helper) {
		ServerPlayer player = traveler(helper);
		ServerLevel level = player.level();
		level.getGameRules().set(TravelRules.AMBUSHES, false, level.getServer());
		StoryLevel.PlacedSite goal = towns(story(player)).get(1);
		String onFoot = Journeys.plan(player, place(goal.site().id())).orElseThrow().hours();
		List<Horse> horses = new ArrayList<>();
		helper.succeedWhen(() -> {
			helper.assertTrue(keepAwake(player), "The land is not awake");
			if (horses.isEmpty()) {
				horses.add(spawn(player, EntityTypes.HORSE));
				// A wild one throws its rider off.
				horses.getFirst().setTamed(true);
				helper.assertTrue(player.startRiding(horses.getFirst(), true, true), "The player cannot ride");
				TravelView view = Journeys.setOut(player, place(goal.site().id())).orElseThrow();
				helper.assertTrue(view.company().contains("horse") && !view.hours().equals(onFoot), "Riding changes nothing: " + view);
			}
			Horse horse = horses.getFirst();
			helper.assertTrue(goal.distance(player.getBlockX(), player.getBlockZ()) <= 24, "Not there yet");
			helper.assertTrue(player.getVehicle() == horse && horse.distanceTo(player) < 4, "The horse was left behind");
			horse.discard();
			level.getGameRules().set(TravelRules.AMBUSHES, true, level.getServer());
			leave(player);
		});
	}

	/** Alone, because other journeys turn ambushes off. */
	@GameTest(environment = "dfworlds-test:travel_strength", maxTicks = WAIT)
	public void theMapKnowsHowStrongAmbushesAre(GameTestHelper helper) {
		ServerPlayer player = traveler(helper);
		ServerLevel level = player.level();
		int[] danger = new int[Strength.values().length];
		for (Strength strength : Strength.values()) {
			level.getGameRules().set(WorldSettings.AMBUSH_STRENGTH, strength, level.getServer());
			// On most ways here, little can happen, so one of them would not tell.
			for (StoryLevel.PlacedSite town : towns(story(player))) {
				TravelView view = Journeys.plan(player, place(town.site().id())).orElseThrow();
				if (view.problem().isEmpty()) danger[strength.ordinal()] += view.danger().ordinal();
			}
		}
		level.getGameRules().set(WorldSettings.AMBUSH_STRENGTH, Strength.USUAL, level.getServer());
		leave(player);
		helper.assertTrue(danger[0] <= danger[1] && danger[1] <= danger[2] && danger[0] < danger[2], "Dangers: " + Arrays.toString(danger));
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:travel", maxTicks = WAIT)
	public void banditsStopTheJourneyHalfway(GameTestHelper helper) {
		ServerPlayer player = traveler(helper);
		ServerLevel level = player.level();
		StoryLevel.PlacedSite goal = towns(story(player)).getLast();
		StoryLevel.PlacedSite camp = story(player).places().stream().filter(p -> Outlaws.isCamp(p.site())).findFirst().orElseThrow();
		helper.assertTrue(Journeys.setOutInto(player, place(goal.site().id()), new Peril(Peril.Kind.BANDITS, camp.site().ownerId(), camp.site().id(), 1)),
			"There is no room for an ambush");
		BlockPos start = player.blockPosition();
		helper.succeedWhen(() -> {
			helper.assertTrue(keepAwake(player), "The land is not awake");
			helper.assertTrue(player.blockPosition().distSqr(start) > 60 * 60, "Not there yet");
			helper.assertTrue(goal.distance(player.getBlockX(), player.getBlockZ()) > 60, "Nobody stopped the player");
			List<Mob> foes = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40), mob -> mob.getTarget() == player);
			helper.assertTrue(foes.size() >= 2, "Only " + foes.size() + " bandits");
			helper.assertTrue(level.noCollision(player) && !player.isInWater(), "The player is stuck in something");
			helper.assertValueEqual("Not while enemies are after you.", problem(player, place(goal.site().id())), "problem in a fight");
			foes.forEach(Mob::discard);
			leave(player);
		});
	}

	/** Every other kind of ambush has somebody in it, who goes for the player. */
	@GameTest(environment = "dfworlds-test:travel", maxTicks = WAIT)
	public void wolvesAttackTheirPrey(GameTestHelper helper) {
		// Bandits wait on the way from the first town in another test, and would fight the wolves.
		ServerPlayer player = traveler(helper, 2);
		// Wolves lose interest in a player who cannot be hurt at all.
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
		StoryLevel.PlacedSite goal = towns(story(player)).getLast();
		helper.assertTrue(Journeys.setOutInto(player, place(goal.site().id()), new Peril(Peril.Kind.ANIMALS, -1, -1, 1)), "There is no room for an ambush");
		BlockPos start = player.blockPosition();
		helper.succeedWhen(() -> {
			helper.assertTrue(keepAwake(player), "The land is not awake");
			helper.assertTrue(player.blockPosition().distSqr(start) > 60 * 60, "Not there yet");
			List<Mob> foes = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(4), mob -> mob.getTarget() == player);
			helper.assertTrue(!foes.isEmpty(), "No animal came close");
			player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40), mob -> mob.getTarget() == player).forEach(Mob::discard);
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:travel", maxTicks = 400)
	public void someJourneysAreRefused(GameTestHelper helper) {
		ServerPlayer player = traveler(helper);
		ServerLevel level = player.level();
		StoryLevel story = story(player);
		TravelView.Goal town = place(towns(story).getLast().site().id());
		helper.assertValueEqual("", problem(player, town), "problem");

		Quest hunt = story.questMaker().open(StoryData.of(level).deeds()).stream()
			.filter(q -> story.place(q.targetSiteId()).filter(p -> p.site().type().equals("lair")).isPresent()).findFirst().orElseThrow();
		StoryLevel.PlacedSite unknown = story.place(hunt.targetSiteId()).orElseThrow();
		helper.assertTrue(Journeys.plan(player, place(unknown.site().id())).isEmpty(), "The player was told about a place they do not know");
		StoryData.of(level).journal(player.getUUID()).accepted().add(hunt.key());
		helper.assertTrue(problem(player, place(unknown.site().id())).startsWith("You have only heard"), "Hearsay is enough");
		level.getGameRules().set(TravelRules.TRAVEL_UNSEEN, true, level.getServer());
		TravelView lair = Journeys.plan(player, place(unknown.site().id())).orElseThrow();
		TravelView.Point end = lair.path().getLast();
		helper.assertTrue(unknown.distance(end.x(), end.z()) >= unknown.plan().radius() + 30, "The journey ends in the lair");
		level.getGameRules().set(TravelRules.TRAVEL_UNSEEN, false, level.getServer());

		// One marker on land that nobody has seen, and one that the player walked past.
		InterfaceModule.saveMarker(player, new MapMarker(MapMarker.NEW, "Far", player.getBlockX(), 0, player.getBlockZ() + 1500, MapMarker.Color.RED, false));
		int far = MapMarkers.of(level).of(player.getUUID()).getLast().id();
		String farProblem = problem(player, new TravelView.Goal(true, far));
		helper.assertTrue(farProblem.startsWith("You have never seen") || farProblem.startsWith("There is only water"), "Unseen land: " + farProblem);
		helper.assertTrue(Journeys.plan(player, new TravelView.Goal(true, 999)).isEmpty(), "There is a marker nobody made");

		BlockPos home = player.blockPosition();
		player.teleportTo(home.getX() + 0.5, home.getY() - 30, home.getZ() + 0.5);
		player.setOnGround(true);
		helper.assertValueEqual("You are underground. Find the way out first.", problem(player, town), "problem in a cave");
		player.teleportTo(home.getX() + 0.5, home.getY() + 30, home.getZ() + 0.5);
		player.setOnGround(false);
		helper.assertValueEqual("Travel from firm ground.", problem(player, town), "problem in the air");
		player.setOnGround(true);
		level.getGameRules().set(TravelRules.FAST_TRAVEL, false, level.getServer());
		helper.assertValueEqual("Fast travel is turned off in this world.", problem(player, town), "problem with the rule off");
		level.getGameRules().set(TravelRules.FAST_TRAVEL, true, level.getServer());

		// An attack before the land is ready ends it.
		player.teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
		player.setOnGround(true);
		helper.assertValueEqual("", Journeys.setOut(player, town).orElseThrow().problem(), "problem");
		player.setHealth(player.getHealth() - 4);
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(player.blockPosition().distSqr(home) < 100, "The player left in the middle of a fight");
			leave(player);
			helper.succeed();
		});
	}
}
