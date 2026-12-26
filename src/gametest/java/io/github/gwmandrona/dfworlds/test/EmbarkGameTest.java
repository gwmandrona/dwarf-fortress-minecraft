package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.Arrival;
import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.FirstSteps;
import io.github.gwmandrona.dfworlds.embark.Good;
import io.github.gwmandrona.dfworlds.embark.Introduction;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.People;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import io.github.gwmandrona.dfworlds.embark.Setting;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Starts new characters in the sample world, on a real server. These tests run apart from the others, because history
 * leaves every town alone that a player is in.
 */
public class EmbarkGameTest {
	private static final int KOBOLD_CAVE = 16;

	/** A player in the exported world who has yet to choose. */
	private static ServerPlayer newcomer(GameTestHelper helper) {
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		player.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		EmbarkModule.startChoosing(player);
		return player;
	}

	private static People people(StoryLevel story, String race) {
		return new Peoples(story.history(), story.residents()).living().stream().filter(p -> p.race().equals(race)).findFirst().orElseThrow();
	}

	/** Other tests let history pass in this level, so ask who lives where now. */
	private static int home(ServerPlayer player, String race) {
		return people(StoryModule.storyOf(player.level()).orElseThrow(), race).homes().getFirst().siteId();
	}

	/** Takes away what other tests have built in the air above the middle of a town. Newcomers would start on top of it. */
	private static void clearSky(ServerLevel level, StoryLevel.PlacedSite town) {
		BlockPos middle = Arrival.meetingPoint(town);
		for (int x = middle.getX() - 16; x <= middle.getX() + 16; x++) {
			for (int z = middle.getZ() - 16; z <= middle.getZ() + 16; z++) {
				for (int y = SafeGround.top(level, x, z).getY(); y > town.gateY() + 60; y--) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
			}
		}
	}

	/** Ends the test, and takes the player out of the towns that later tests use. */
	private static void leave(GameTestHelper helper, ServerPlayer player) {
		player.level().getServer().getPlayerList().remove(player);
		helper.succeed();
	}

	@GameTest
	public void everyGoodExists(GameTestHelper helper) {
		for (Good good : Good.values()) {
			helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(good.item())), "Minecraft has no " + good.item());
		}
		helper.succeed();
	}

	@GameTest
	public void choicesSurviveSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		EmbarkPayloads.Offer offer = new EmbarkPayloads.Offer(new Setting("The Green Lands", 125, 12, 5, 3), List.of(new People(3, "The Halls", "DWARF", List.of("The Claws"),
			List.of(new People.Home(7, "Oakhall", "town", 4, -300, 900, "A large town.", "It was founded.")))), "Choose again.", Map.of(-1, "Stranger", 3, "Zasit Stoutheart"));
		EmbarkPayloads.Offer.CODEC.encode(buffer, offer);
		helper.assertValueEqual(offer, EmbarkPayloads.Offer.CODEC.decode(buffer), "offer");
		EmbarkPayloads.SetOut choice = new EmbarkPayloads.SetOut(-1, Loadout.usual("ELF"), "Zasit Stoutheart");
		EmbarkPayloads.SetOut.CODEC.encode(buffer, choice);
		helper.assertValueEqual(choice, EmbarkPayloads.SetOut.CODEC.decode(buffer), "choice");
		EmbarkPayloads.Introduce introduce = new EmbarkPayloads.Introduce(new Introduction(List.of("You are new here."),
			List.of(new Introduction.Step("Talk", "Right-click someone.", true))));
		EmbarkPayloads.Introduce.CODEC.encode(buffer, introduce);
		helper.assertValueEqual(introduce, EmbarkPayloads.Introduce.CODEC.decode(buffer), "introduction");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void charactersStartAtHomeWithTheirThings(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		Loadout loadout = new Loadout(Map.of(Skill.SWORDSMAN, 3),
			Map.of(Good.STONE_SWORD, 1, Good.SHIELD, 1, Good.LEATHER_CHESTPLATE, 1, Good.BREAD, 2, Good.DOG, 1));
		int town = home(player, "HUMAN");
		helper.assertTrue(EmbarkModule.setOut(player, town, loadout), "The choice was refused");
		StoryLevel.PlacedSite home = story.place(town).orElseThrow();
		helper.assertTrue(home.distance(player.getBlockX(), player.getBlockZ()) <= 16, "The player is not in the middle of town");
		helper.assertTrue(player.level().noCollision(player) && !player.isInWater(), "The player is stuck in something");
		helper.assertTrue(player.blockPosition().equals(player.getRespawnConfig().respawnData().pos()), "Death would not lead home");
		helper.assertValueEqual(3, PlayerSkills.of(player).level(Skill.SWORDSMAN), "sword skill");
		helper.assertTrue(player.getOffhandItem().is(Items.SHIELD) && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE),
			"The armor is not worn");
		helper.assertValueEqual(8, player.getInventory().countItem(Items.BREAD), "bread");
		helper.assertValueEqual(1, player.getInventory().countItem(Items.STONE_SWORD), "swords");
		helper.assertTrue(Origins.of(player).orElseThrow().siteId() == town, "The origin was forgotten");
		helper.assertValueEqual("human of " + Names.title(home.site().name()), AdventurerViews.of(player, story).origin(), "origin in the journal");
		helper.assertFalse(EmbarkModule.setOut(player, town, loadout), "The player could choose twice");
		// The land around the player only comes to life a moment later.
		// The land around the player only comes to life a moment later.
		helper.succeedWhen(() -> {
			helper.assertTrue(player.level().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(12),
				wolf -> wolf.isOwnedBy(player)).size() == 1, "The dog stayed behind");
			player.level().getServer().getPlayerList().remove(player);
		});
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void friendsDoNotArriveInsideEachOther(GameTestHelper helper) {
		ServerPlayer first = newcomer(helper), second = newcomer(helper);
		int town = home(first, "HUMAN");
		helper.assertTrue(EmbarkModule.setOut(first, town, Loadout.EMPTY) && EmbarkModule.setOut(second, town, Loadout.EMPTY), "The choice was refused");
		double apart = first.position().distanceTo(second.position());
		helper.assertTrue(apart > 1 && apart < 16, "They start " + apart + " blocks apart");
		helper.assertTrue(second.level().noCollision(second), "The second player is stuck in something");
		first.level().getServer().getPlayerList().remove(first);
		leave(helper, second);
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void firstStepsTickOffAsTheyAreDone(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		int town = home(player, "HUMAN");
		helper.assertTrue(EmbarkModule.setOut(player, town, Loadout.usual("HUMAN")), "The choice was refused");
		Introduction before = FirstSteps.introductionFor(player).orElseThrow();
		String name = Names.title(story.history().siteName(town));
		helper.assertTrue(before.past().getFirst().startsWith("You are a human of " + name), "Wrong: " + before.past());
		helper.assertTrue(before.steps().stream().noneMatch(Introduction.Step::done), "Something is done already: " + before.steps());
		StoryData data = StoryData.of(player.level());
		data.journal(player.getUUID()).accepted().add(story.questMaker().open(data.deeds()).getFirst().key());
		FirstSteps.talked(player);
		helper.assertValueEqual(List.of("Talk to someone", "Make a promise"),
			FirstSteps.introductionFor(player).orElseThrow().steps().stream().filter(Introduction.Step::done).map(Introduction.Step::title).toList(), "steps done");
		data.journal(player.getUUID()).accepted().clear();
		leave(helper, player);
	}

	/** The way in is a gate on the mountainside. */
	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void dwarvesStartBeforeTheGate(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		People dwarves = people(story, "DWARF");
		// Not every dwarven town is inside a mountain, but the oldest ones are.
		int fortress = dwarves.homes().stream().map(People.Home::siteId).filter(id -> story.place(id).orElseThrow().plan().underground())
			.findFirst().orElse(dwarves.homes().getFirst().siteId());
		clearSky(player.level(), story.place(fortress).orElseThrow());
		helper.assertTrue(EmbarkModule.setOut(player, fortress, Loadout.usual("DWARF")), "The choice was refused");
		helper.assertTrue(player.level().noCollision(player) && !player.isInWater(), "The player is stuck in something");
		int gate = story.place(fortress).orElseThrow().gateY();
		helper.assertTrue(Math.abs(player.getBlockY() - gate) <= 12, "The player is at " + player.getBlockY() + " and the gate at " + gate);
		helper.assertValueEqual(Reputation.Rank.RESPECTED, Standing.rank(player, dwarves.civId()), "rank at home");
		People goblins = people(story, "GOBLIN");
		helper.assertValueEqual(dwarves.enemies().contains(goblins.name()), Standing.isEnemy(player, goblins.civId()), "being an enemy of goblins");
		leave(helper, player);
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void impossibleChoicesAreRefused(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		for (int site : new int[] {KOBOLD_CAVE, 9999}) {
			helper.assertFalse(EmbarkModule.setOut(player, site, Loadout.EMPTY), "Someone came from site " + site);
		}
		for (StoryLevel.PlacedSite place : StoryModule.storyOf(player.level()).orElseThrow().places()) {
			if (place.plan().fate().kind() != SiteFate.Kind.STANDING) {
				helper.assertFalse(EmbarkModule.setOut(player, place.site().id(), Loadout.EMPTY), "Someone came from the ruins of " + place.site().name());
			}
		}
		int town = home(player, "HUMAN");
		helper.assertFalse(EmbarkModule.setOut(player, town, Loadout.EMPTY.with(Good.EMERALD, 5)), "Too many emeralds were allowed");
		helper.assertFalse(EmbarkModule.setOut(player, town, Loadout.usual("DWARF")), "Humans got dwarven ale");
		helper.assertTrue(Origins.isChoosing(player), "A refusal ended the choice");
		leave(helper, player);
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void outsidersBelongNowhere(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		BlockPos before = player.blockPosition();
		helper.assertTrue(EmbarkModule.setOut(player, -1, Loadout.usual("")), "The choice was refused");
		helper.assertTrue(Origins.of(player).isEmpty() && !Origins.isChoosing(player), "An outsider has an origin");
		helper.assertTrue(player.blockPosition().equals(before), "An outsider was moved");
		helper.assertValueEqual(0, Standing.of(player, 0), "standing");
		helper.assertFalse(PlayerSkills.of(player).equals(SkillSheet.EMPTY), "An outsider learned nothing");
		leave(helper, player);
	}

	@GameTest(environment = "dfworlds-test:embark", maxTicks = 1200)
	public void goblinsSpareTheirOwnUntilHit(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = newcomer(helper);
		helper.assertTrue(EmbarkModule.setOut(player, home(player, "GOBLIN"), Loadout.EMPTY), "The choice was refused");
		Vec3 spot = helper.absoluteVec(new Vec3(5.5, 1, 5.5));
		player.teleportTo(helper.getLevel(), spot.x, spot.y, spot.z, Set.of(), 0, 0, true);
		Mob goblin = NamedCreatures.spawnSoldier(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), null,
			Origins.of(player).orElseThrow().civId(), "GOBLIN");
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(goblin.getTarget() == null, "A goblin attacks its own");
			goblin.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
			helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == player, "The goblin does not fight back"));
		});
	}
}
