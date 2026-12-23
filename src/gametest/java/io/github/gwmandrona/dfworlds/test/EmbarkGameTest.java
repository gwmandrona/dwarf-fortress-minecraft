package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.Good;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.People;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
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
import net.minecraft.world.phys.Vec3;

/** Starts new characters in the sample world, on a real server. */
public class EmbarkGameTest {
	private static final int DWARVES = 0, GOBLINS = 3;
	private static final int FORTRESS = 1, HUMAN_TOWN = 5, GOBLIN_FORTRESS = 13, RUIN = 17, KOBOLD_CAVE = 16, CAMP = 25;

	/** A player in the exported world who has yet to choose. */
	private static ServerPlayer newcomer(GameTestHelper helper) {
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		ServerLevel export = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		player.teleportTo(export, 0.5, 200, 0.5, Set.of(), 0, 0, true);
		EmbarkModule.startChoosing(player);
		return player;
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
		EmbarkPayloads.Offer offer = new EmbarkPayloads.Offer(125, List.of(new People(3, "The Halls", "DWARF", List.of("The Claws"),
			List.of(new People.Home(7, "Oakhall", "town", 4, -300, 900, "It was founded.")))), "Choose again.");
		EmbarkPayloads.Offer.CODEC.encode(buffer, offer);
		helper.assertValueEqual(offer, EmbarkPayloads.Offer.CODEC.decode(buffer), "offer");
		EmbarkPayloads.SetOut choice = new EmbarkPayloads.SetOut(-1, Loadout.usual("ELF"));
		EmbarkPayloads.SetOut.CODEC.encode(buffer, choice);
		helper.assertValueEqual(choice, EmbarkPayloads.SetOut.CODEC.decode(buffer), "choice");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest(maxTicks = 1200)
	public void charactersStartAtHomeWithTheirThings(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		Loadout loadout = new Loadout(Map.of(Skill.SWORDSMAN, 3),
			Map.of(Good.STONE_SWORD, 1, Good.SHIELD, 1, Good.LEATHER_CHESTPLATE, 1, Good.BREAD, 2, Good.DOG, 1));
		helper.assertTrue(EmbarkModule.setOut(player, HUMAN_TOWN, loadout), "The choice was refused");
		StoryLevel.PlacedSite home = story.place(HUMAN_TOWN).orElseThrow();
		helper.assertTrue(home.distance(player.getBlockX(), player.getBlockZ()) <= 16, "The player is not in the middle of town");
		helper.assertTrue(player.level().noCollision(player) && !player.isInWater(), "The player is stuck in something");
		helper.assertTrue(player.blockPosition().equals(player.getRespawnConfig().respawnData().pos()), "Death would not lead home");
		helper.assertValueEqual(3, PlayerSkills.of(player).level(Skill.SWORDSMAN), "sword skill");
		helper.assertTrue(player.getOffhandItem().is(Items.SHIELD) && player.getItemBySlot(EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE),
			"The armor is not worn");
		helper.assertValueEqual(8, player.getInventory().countItem(Items.BREAD), "bread");
		helper.assertValueEqual(1, player.getInventory().countItem(Items.STONE_SWORD), "swords");
		helper.assertTrue(Origins.of(player).orElseThrow().siteId() == HUMAN_TOWN, "The origin was forgotten");
		helper.assertFalse(EmbarkModule.setOut(player, HUMAN_TOWN, loadout), "The player could choose twice");
		// The land around the player only comes to life a moment later.
		helper.succeedWhen(() -> helper.assertTrue(player.level().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(12),
			wolf -> wolf.isOwnedBy(player)).size() == 1, "The dog stayed behind"));
	}

	/** The way in is a gate on the mountainside. */
	@GameTest(maxTicks = 1200)
	public void dwarvesStartBeforeTheGate(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		helper.assertTrue(EmbarkModule.setOut(player, FORTRESS, Loadout.usual("DWARF")), "The choice was refused");
		helper.assertTrue(player.level().noCollision(player) && !player.isInWater(), "The player is stuck in something");
		int gate = story.place(FORTRESS).orElseThrow().gateY();
		helper.assertTrue(Math.abs(player.getBlockY() - gate) <= 12, "The player is at " + player.getBlockY() + " and the gate at " + gate);
		helper.assertValueEqual(Reputation.Rank.RESPECTED, Standing.rank(player, DWARVES), "rank at home");
		helper.assertValueEqual(Reputation.Rank.ENEMY, Standing.rank(player, GOBLINS), "rank with those at war");
		helper.succeed();
	}

	@GameTest(maxTicks = 1200)
	public void impossibleChoicesAreRefused(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		for (int site : new int[] {RUIN, KOBOLD_CAVE, CAMP, 9999}) {
			helper.assertFalse(EmbarkModule.setOut(player, site, Loadout.EMPTY), "Someone came from site " + site);
		}
		helper.assertFalse(EmbarkModule.setOut(player, HUMAN_TOWN, Loadout.EMPTY.with(Good.EMERALD, 5)), "Too many emeralds were allowed");
		helper.assertFalse(EmbarkModule.setOut(player, HUMAN_TOWN, Loadout.usual("DWARF")), "Humans got dwarven ale");
		helper.assertTrue(Origins.isChoosing(player), "A refusal ended the choice");
		helper.succeed();
	}

	@GameTest(maxTicks = 1200)
	public void outsidersBelongNowhere(GameTestHelper helper) {
		ServerPlayer player = newcomer(helper);
		BlockPos before = player.blockPosition();
		helper.assertTrue(EmbarkModule.setOut(player, -1, Loadout.usual("")), "The choice was refused");
		helper.assertTrue(Origins.of(player).isEmpty() && !Origins.isChoosing(player), "An outsider has an origin");
		helper.assertTrue(player.blockPosition().equals(before), "An outsider was moved");
		helper.assertValueEqual(0, Standing.of(player, DWARVES), "standing");
		helper.assertFalse(PlayerSkills.of(player).equals(SkillSheet.EMPTY), "An outsider learned nothing");
		helper.succeed();
	}

	@GameTest(maxTicks = 1200)
	public void goblinsSpareTheirOwnUntilHit(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = newcomer(helper);
		helper.assertTrue(EmbarkModule.setOut(player, GOBLIN_FORTRESS, Loadout.EMPTY), "The choice was refused");
		Vec3 spot = helper.absoluteVec(new Vec3(5.5, 1, 5.5));
		player.teleportTo(helper.getLevel(), spot.x, spot.y, spot.z, Set.of(), 0, 0, true);
		Mob goblin = NamedCreatures.spawnSoldier(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), null, GOBLINS, "GOBLIN");
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(goblin.getTarget() == null, "A goblin attacks its own");
			goblin.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
			helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == player, "The goblin does not fight back"));
		});
	}
}
