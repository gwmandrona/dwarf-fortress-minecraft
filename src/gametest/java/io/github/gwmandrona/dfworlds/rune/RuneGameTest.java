package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Carves runes, lets them work, pays for them and reads old ones. */
public class RuneGameTest {
	private static void check(boolean condition, String message) {
		// Fails this test alone. Any other exception would end the whole run.
		if (!condition) throw new GameTestAssertException(Component.literal(message), 0);
	}

	private static ServerPlayer bearer(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 2, 2);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		return player;
	}

	private static void leave(ServerPlayer player) { player.level().getServer().getPlayerList().remove(player); }

	private static Mob foe(GameTestHelper helper, double x, double z) {
		Mob mob = helper.spawn(EntityTypes.HUSK, new Vec3(x, 1, z));
		mob.setBaby(false);
		mob.setNoAi(true);
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(90);
		mob.setHealth(90);
		return mob;
	}

	private static void hit(LivingEntity victim, ServerPlayer player) {
		victim.damageCooldownTime = 0;
		victim.hurtServer(player.level(), player.damageSources().playerAttack(player), 1);
	}

	private static void hold(ServerPlayer player, List<Integer> signs) { player.setItemInHand(InteractionHand.MAIN_HAND, RuneScenes.carved(new ItemStack(Items.IRON_SWORD), signs)); }

	@GameTest(environment = "dfworlds-test:rune")
	public void runesStrikeForAPriceAndThenRest(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Mob foe = foe(helper, 4, 4);
		hold(player, RuneScenes.write(level, Sense.FIRE, true, Sense.STRIKE, Sense.BLOOD));
		hit(foe, player);
		check(foe.isOnFire() && foe.getHealth() < 88, "Nothing burns, health " + foe.getHealth());
		check(player.getHealth() == 17, "It cost " + (20 - player.getHealth()));
		float left = foe.getHealth();
		hit(foe, player);
		check(player.getHealth() == 17 && left - foe.getHealth() < 2.5, "The runes do not rest: " + player.getHealth() + ", " + left + " to " + foe.getHealth());
		Cipher book = RuneScenes.book(player);
		check(book.knowsDirection() && book.clues().size() == 1 && book.clues().getFirst().isWhole(), "Watching taught nothing");
		// Too little blood.
		Bearers.rested(player);
		foe.clearFire();
		player.setHealth(3);
		hit(foe, player);
		check(player.getHealth() == 3 && !foe.isOnFire(), "It takes what the player cannot spare");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:rune")
	public void everyPriceIsPaid(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Mob foe = foe(helper, 4, 4);
		player.getFoodData().setFoodLevel(20);
		player.giveExperiencePoints(100);
		Money.give(player, 50);
		int experience = player.totalExperience, money = Money.of(player);
		hold(player, RuneScenes.write(level, Sense.STONE, true, Sense.STRIKE, Sense.HUNGER, Sense.RUST));
		hit(foe, player);
		check(foe.hasEffect(MobEffects.WEAKNESS), "It does not stagger");
		check(player.getFoodData().getFoodLevel() == 17 && player.getMainHandItem().getDamageValue() == 10, "Food " + player.getFoodData().getFoodLevel() + ", wear " + player.getMainHandItem().getDamageValue());
		Bearers.rested(player);
		hold(player, RuneScenes.write(level, Sense.STONE, true, Sense.STRIKE, Sense.MEMORY, Sense.TRIBUTE));
		hit(foe, player);
		check(player.totalExperience == experience - 15 && Money.of(player) == money - 5, "Experience " + player.totalExperience + ", money " + Money.of(player));
		// Unpaid, the runes choose.
		Bearers.rested(player);
		hold(player, RuneScenes.write(level, Sense.STONE, true, Sense.STRIKE));
		hit(foe, player);
		check(RuneScenes.book(player).knowsToll(Sense.STONE), "Nobody noticed what it took");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:rune")
	public void armorAnswersAndCatchesAFall(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Mob foe = foe(helper, 4, 4);
		player.setItemSlot(EquipmentSlot.FEET, RuneScenes.carved(new ItemStack(Items.IRON_BOOTS), RuneScenes.write(level, Sense.STORM, false, Sense.LANDING, Sense.HUNGER)));
		player.setItemSlot(EquipmentSlot.CHEST, RuneScenes.carved(new ItemStack(Items.IRON_CHESTPLATE), RuneScenes.write(level, Sense.FROST, false, Sense.WOUND, Sense.HUNGER)));
		player.hurtServer(level, level.damageSources().fall(), 6);
		check(player.getHealth() == 20 && player.hasEffect(MobEffects.SPEED), "The fall hurt, health " + player.getHealth());
		player.hurtServer(level, level.damageSources().mobAttack(foe), 4);
		check(player.getAbsorptionAmount() >= 4, "No shell of ice");
		// Only three things speak at once.
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.LEGS}) {
			player.setItemSlot(slot, RuneScenes.carved(new ItemStack(slot == EquipmentSlot.HEAD ? Items.IRON_HELMET : Items.IRON_LEGGINGS), RuneScenes.write(level, Sense.LIFE, false, Sense.WOUND, Sense.HUNGER)));
		}
		Bearers.rested(player);
		player.setHealth(20);
		player.removeAllEffects();
		check(!Bearers.hear(player, Sense.LANDING, null), "A fourth thing speaks");
		check(Bearers.hear(player, Sense.WOUND, foe), "The first three are silent");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:rune", maxTicks = 200)
	public void everythingWorksOnItsOwn(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Mob foe = foe(helper, 4, 4);
		Vec3 from = player.position();
		for (Sense power : Sense.of(Sense.Kind.POWER)) {
			for (boolean outward : new boolean[] {true, false}) {
				float before = foe.getHealth();
				player.setHealth(10);
				foe.removeAllEffects();
				player.removeAllEffects();
				foe.setDeltaMovement(Vec3.ZERO);
				Bearers.rested(player);
				hold(player, RuneScenes.write(level, power, outward, Sense.STRIKE, Sense.PATIENCE));
				hit(foe, player);
				boolean did = outward ? foe.getHealth() < before - 1 || !foe.getActiveEffects().isEmpty() || foe.getDeltaMovement().length() > 0.3 : player.getHealth() > 10 || !player.getActiveEffects().isEmpty() || player.distanceToSqr(from) > 0.1;
				check(did, power + (outward ? " does nothing to others" : " does nothing for its bearer"));
				player.teleportTo(from.x, from.y, from.z);
				foe.setHealth(90);
			}
		}
		for (Great word : Great.values()) {
			foe.igniteForSeconds(5);
			Workings.speak(level, player, foe, new Reading.Phrase(Sense.STRIKE, List.of(), List.of(), Optional.of(word), 1), 1);
			player.teleportTo(from.x, from.y, from.z);
		}
		check(Workings.isAsleep(player) && !player.hurtServer(level, level.damageSources().mobAttack(foe), 5), "Winter sleep protects nobody");
		foe.setHealth(90);
		helper.startSequence().thenIdle(60).thenExecute(() -> {
			check(foe.getHealth() < 85, "Blizzard and tempest leave " + foe.getHealth());
			leave(player);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:rune")
	public void carvingTakesSkillAndLapis(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Script script = Runes.script(level);
		List<Integer> fire = RuneScenes.write(level, Sense.FIRE, true, Sense.STRIKE);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runes.CHISEL));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
		check(Workbench.carve(player, null, Inlay.LAPIS, fire).isEmpty(), "Carves what nobody has seen");
		RuneScenes.learn(player, Sense.FIRE, Sense.STRIKE, Sense.BLOOD);
		check(Workbench.carve(player, null, Inlay.LAPIS, fire).startsWith("You need 2"), "Carves without lapis");
		player.getInventory().add(new ItemStack(Items.LAPIS_LAZULI, 10));
		check(Workbench.room(player) == 2 && Workbench.carve(player, null, Inlay.LAPIS, RuneScenes.write(level, Sense.FIRE, true, Sense.STRIKE, Sense.BLOOD)).isEmpty(), "Beginners carve three");
		check(Workbench.carve(player, null, Inlay.LAPIS, fire).contains("glow"), "It does not work");
		check(RuneScenes.isCarved(player) && player.getInventory().countItem(Items.LAPIS_LAZULI) == 8 && RuneScenes.didCarve(player), "No runes, or no price: " + player.getInventory().countItem(Items.LAPIS_LAZULI) + " " + io.github.gwmandrona.dfworlds.guide.Progress.known(player));
		check(Workbench.carve(player, null, Inlay.LAPIS, fire).contains("already"), "Carves over old runes");
		Workbench.scrape(player, null);
		check(!RuneScenes.isCarved(player), "The runes stay");
		RuneScenes.learn(player, Sense.values());
		PlayerSkills.practice(player, Skill.ENGRAVER, SkillLevels.experienceFor(6));
		check(Workbench.room(player) == 4, "A good carver has room for " + Workbench.room(player));
		float before = player.getHealth();
		check(Workbench.carve(player, null, Inlay.LAPIS, RuneScenes.write(level, Sense.FIRE, script.foe(Sense.FIRE), Sense.STRIKE)).startsWith("They burst"), "Enemies stand side by side");
		check(player.getHealth() < before && player.isAlive() && RuneScenes.book(player).knowsFeud(Sense.FIRE), "It teaches nothing");
		// A thing that nobody can carve.
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BREAD));
		check(Workbench.carve(player, null, Inlay.LAPIS, fire).startsWith("There is nothing"), "Carves bread");
		for (Item each : new Item[] {Items.BOW, Items.SHIELD, Items.IRON_CHESTPLATE, Items.TRIDENT, Items.DIAMOND_AXE}) check(Runes.fits(new ItemStack(each)), "Nothing fits on " + each);
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:rune")
	public void aStoneWorksForWhoeverIsNear(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(5, 1, 5));
		level.setBlockAndUpdate(pos, Runes.STONE.defaultBlockState());
		RunestoneBlockEntity stone = (RunestoneBlockEntity) level.getBlockEntity(pos);
		stone.carve(new Carving(RuneScenes.write(level, Sense.STONE, false, Sense.STILLNESS, Sense.HUNGER), 1, 1));
		helper.startSequence().thenIdle(5).thenExecute(() -> {
			check(Bearers.hear(player, Sense.STILLNESS, null) && player.hasEffect(MobEffects.RESISTANCE), "The stone is silent");
			level.destroyBlock(pos, false);
		}).thenIdle(5).thenExecute(() -> {
			Bearers.rested(player);
			check(!Bearers.hear(player, Sense.STILLNESS, null), "It works after it is gone");
			leave(player);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:rune")
	public void oldStonesAreReadAndSpokenAloud(GameTestHelper helper) {
		ServerPlayer player = bearer(helper);
		ServerLevel level = helper.getLevel();
		Script script = Runes.script(level);
		BlockPos pos = helper.absolutePos(new BlockPos(5, 1, 5));
		List<Integer> signs = RuneScenes.write(level, Sense.LIFE, Sense.PERIL, Sense.BLOOD);
		Runestones.put(level, pos, Direction.NORTH, new Clue("A stone", signs, List.of(Sense.LIFE), "Somebody was here."));
		RunestoneBlockEntity stone = (RunestoneBlockEntity) level.getBlockEntity(pos);
		stone.read(player);
		Cipher book = RuneScenes.book(player);
		check(book.clues().size() == 1 && book.seen().containsAll(signs), "Nothing was written down");
		check(Runebook.aloud(player, signs) == Cipher.Answer.UNFINISHED, "Reads what nobody can read");
		Runebook.change(player, cipher -> {
			cipher.pencil(signs.get(0), Sense.LIFE);
			cipher.pencil(signs.get(1), Sense.STRIKE);
			cipher.pencil(signs.get(2), Sense.BLOOD);
			return null;
		});
		check(Runebook.aloud(player, signs) == Cipher.Answer.WRONG && player.getHealth() == 17, "A wrong word costs nothing");
		Runebook.change(player, cipher -> {
			cipher.pencil(signs.get(1), Sense.PERIL);
			return null;
		});
		check(Runebook.aloud(player, signs) == Cipher.Answer.UNFINISHED, "The tongue is not numb");
		Runebook.forgetSting(player);
		check(Runebook.aloud(player, signs) == Cipher.Answer.RIGHT && RuneScenes.book(player).knowsAll(signs), "The right words do nothing");
		check(RuneScenes.book(player).known(script.sign(Sense.PERIL)) == Sense.PERIL, "Forgot it at once");
		player.setItemInHand(InteractionHand.MAIN_HAND, RubbingItem.create(level, new Random(5)));
		player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
		check(RuneScenes.book(player).clues().size() == 2, "The rubbing says nothing");
		Runebook.forget(player);
		check(RuneScenes.book(player).seen().isEmpty(), "Another character knows it still");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:rune_world", maxTicks = 1200)
	public void stonesStandBesidePlaces(GameTestHelper helper) {
		ServerLevel level = LivingGameTest.export(helper);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		StoryLevel.PlacedSite place = story.places().stream().filter(p -> p.plan().radius() < 60).findFirst().orElseThrow();
		String key = "site" + place.site().id();
		int far = place.plan().radius() + 70;
		for (int x = -far >> 4; x <= far >> 4; x++) for (int z = -far >> 4; z <= far >> 4; z++) level.setChunkForced(x + (place.centerX() >> 4), z + (place.centerZ() >> 4), true);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		player.setNoGravity(true);
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, place.centerX() + 0.5, 250, place.centerZ() + 0.5, java.util.Set.of(), 0, 0, false);
		helper.startSequence().thenWaitUntil(() -> helper.assertTrue(Runestones.Placed.of(level).stones().containsKey(key), "No stone by " + place.site().name())).thenExecute(() -> {
			BlockPos pos = Runestones.Placed.of(level).stones().get(key);
			check(level.getBlockEntity(pos) instanceof RunestoneBlockEntity stone && stone.isOld() && stone.clue().title().startsWith("The stone by"), "Nothing stands at " + pos);
			check(!story.isBuilt(pos) && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP), "It stands on " + level.getBlockState(pos.below()));
			for (int x = -far >> 4; x <= far >> 4; x++) for (int z = -far >> 4; z <= far >> 4; z++) level.setChunkForced(x + (place.centerX() >> 4), z + (place.centerZ() >> 4), false);
			player.discard();
			leave(player);
		}).thenSucceed();
	}
}
