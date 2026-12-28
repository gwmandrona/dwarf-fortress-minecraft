package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Fellowship;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.injury.BodyPart;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Treatment;
import io.github.gwmandrona.dfworlds.injury.Wound;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.OptionalInt;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Checks lasting wounds on a real server. The test environment turns the setting on, except where a test needs it off. */
public class InjuryGameTest {
	private static final String ON = "dfworlds-test:injuries";
	/** Also on, but apart from the others, so a test can turn it off. */
	private static final String SWITCHED = "dfworlds-test:injuries_off";
	private static final Wound LEG = Wound.fresh(BodyPart.LEFT_LEG, Wound.Kind.FRACTURE);
	private static final Wound HEAD = Wound.fresh(BodyPart.HEAD, Wound.Kind.CUT);
	/** Ashenlantern, a human town in the sample world. */
	private static final int TOWN = 5;

	/** The game protects a player until their client says it has loaded the world. */
	private static ServerPlayer player(GameTestHelper helper) {
		ServerPlayer player = CreatureGameTest.survivor(helper, 2.5, 2.5);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		return player;
	}

	private static void hitHard(ServerLevel level, LivingEntity victim, LivingEntity attacker, int times) {
		for (int i = 0; i < times; i++) {
			victim.setHealth(victim.getMaxHealth());
			victim.damageCooldownTime = 0;
			victim.hurtServer(level, level.damageSources().mobAttack(attacker), 12);
		}
	}

	@GameTest(maxTicks = 200)
	public void nothingHappensWhileTheSettingIsOff(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = player(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 5, 1, 5);
		hitHard(helper.getLevel(), player, zombie, 60);
		helper.assertTrue(Injuries.of(player).isEmpty() && !Injuries.isOn(player), "Wounded with the setting off");
		helper.assertValueEqual(8F, player.getHealth(), "health after the last hit");
		helper.assertValueEqual(20F, player.getMaxHealth(), "greatest health");
		helper.succeed();
	}

	@GameTest(environment = ON, maxTicks = 200)
	public void hardHitsWoundPlayersButNotMobs(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 5, 1, 5);
		hitHard(level, player, zombie, 60);
		helper.assertValueEqual(1, Injuries.of(player).list().size(), "wounds from one moment of fighting");
		hitHard(level, zombie, player, 60);
		helper.assertTrue(Injuries.of(zombie).isEmpty(), "A zombie was wounded");
		helper.succeed();
	}

	@GameTest(environment = ON, maxTicks = 200)
	public void fallsBreakLegs(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		double before = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		for (int i = 0; i < 60; i++) {
			player.setHealth(20);
			player.damageCooldownTime = 0;
			player.hurtServer(level, level.damageSources().fall(), 12);
		}
		helper.assertTrue(Injuries.of(player).describe().matches("broken (left|right) leg"), "Wounds: " + Injuries.of(player).describe());
		helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) < before * 0.75, "A broken leg does not slow");
		helper.succeed();
	}

	@GameTest(environment = ON, maxTicks = 300)
	public void bleedingStopsWithADressing(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = player(helper);
		// Too hungry to heal in the meantime.
		player.getFoodData().setFoodLevel(10);
		Injuries.wound(player, HEAD);
		Injuries.wound(player, LEG);
		helper.runAfterDelay(150, () -> {
			helper.assertTrue(player.getHealth() < 20, "Bleeding does nothing");
			helper.assertValueEqual(0, Treatment.treatAll(player, player), "wounds treated with nothing");
			player.addItem(new ItemStack(Items.STRING, 4));
			helper.assertValueEqual(1, Treatment.treatAll(player, player), "wounds treated without sticks");
			helper.assertFalse(Injuries.of(player).areBleeding(), "The dressed wound still bleeds");
			player.addItem(new ItemStack(Items.STICK, 3));
			helper.assertValueEqual(1, Treatment.treatAll(player, player), "wounds treated");
			helper.assertValueEqual(0, player.getInventory().countItem(Items.STRING), "string left");
			helper.assertValueEqual(1, player.getInventory().countItem(Items.STICK), "sticks left");
			helper.assertTrue(PlayerSkills.of(player).experience(Skill.WOUND_DRESSER) > 0, "Dressing taught nothing");
			float health = player.getHealth();
			helper.runAfterDelay(130, () -> {
				helper.assertTrue(player.getHealth() >= health, "Still losing blood");
				helper.succeed();
			});
		});
	}

	@GameTest(environment = ON, maxTicks = 200)
	public void bleedingNeverKills(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = player(helper);
		player.getFoodData().setFoodLevel(10);
		player.setHealth(3);
		Injuries.wound(player, HEAD);
		helper.runAfterDelay(90, () -> {
			helper.assertValueEqual(3F, player.getHealth(), "health");
			helper.succeed();
		});
	}

	@GameTest(environment = ON, maxTicks = 200)
	public void healersTreatPlayersAndTheirCompanions(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		StoryLevel story = new StoryLevel(DfWorldsMod.library().load(ExportLibrary.SAMPLE), (x, z) -> 200, (x, z) -> 200, (x, z) -> OptionalInt.empty());
		HistoricalFigure healer = Healers.among(story.residents().of(TOWN), story.residents(), story.year()).orElseThrow();
		HistoricalFigure friend = story.residents().of(TOWN).stream().filter(f -> f != healer && !story.residents().isLeader(f)
			&& story.year() - f.birthYear() >= 18).findFirst().orElseThrow();
		Villager body = (Villager) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(4, 1, 4)), healer);
		Villager companion = (Villager) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(3, 1, 4)), friend);
		int people = story.history().site(TOWN).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElseThrow();
		// Trusted enough for company, not enough to be treated for nothing.
		Standing.change(player, friend.entityLinks().getFirst().entityId(), Fellowship.TRUSTED);
		helper.assertValueEqual(Fellowship.Answer.JOINS, Companions.ask(player, companion, friend, false), "answer");
		helper.assertTrue(Standing.of(player, people) < 25, "The player is too well known for this test");
		// Its weapon counts from the next tick.
		helper.runAfterDelay(5, () -> {
			double strength = companion.getAttributeValue(Attributes.ATTACK_DAMAGE);
			Injuries.wound(companion, Wound.fresh(BodyPart.SWORD_ARM, Wound.Kind.CUT));
			helper.assertTrue(companion.getAttributeValue(Attributes.ATTACK_DAMAGE) < strength, "The companion is not weaker");
			Injuries.wound(player, LEG);
			Conversation talk = new Conversation(level, story, player, body);
			talk.reply(healer, "heal");
			helper.assertValueEqual(2, Treatment.forHealer(player), "wounds after asking without emeralds");
			Money.give(player, Coins.silver(5));
			talk.reply(healer, "heal");
			helper.assertValueEqual(1, Money.of(player) / 10, "silver left");
			helper.assertTrue(Injuries.of(companion).isEmpty(), "The companion's cut is still there");
			helper.assertValueEqual("broken left leg (treated)", Injuries.of(player).describe(), "wounds");
			helper.assertValueEqual(strength, companion.getAttributeValue(Attributes.ATTACK_DAMAGE), "the companion's strength");
			companion.discard();
			helper.succeed();
		});
	}

	@GameTest(environment = SWITCHED, maxTicks = 200)
	public void turningItOffHealsEveryone(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = player(helper);
		Injuries.wound(player, Wound.fresh(BodyPart.TORSO, Wound.Kind.FRACTURE));
		helper.assertValueEqual(16F, player.getMaxHealth(), "health with a broken rib");
		helper.runAfterDelay(5, () -> {
			level.getGameRules().set(Injuries.INJURIES, false, level.getServer());
			helper.runAfterDelay(25, () -> {
				level.getGameRules().set(Injuries.INJURIES, true, level.getServer());
				helper.assertFalse(Injuries.isOn(player), "Wounds stay after the setting was turned off");
				helper.assertValueEqual(20F, player.getMaxHealth(), "health");
				helper.succeed();
			});
		});
	}
}
