package io.github.gwmandrona.dfworlds.fighting;

import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.MoodGameTest;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Uses every move, gets out of the way of enemies who do, and learns from a master. */
public class FightingGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new GameTestAssertException(Component.literal(message), 0);
		}
	}

	private static ServerPlayer fighter(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerPlayer player = CreatureGameTest.survivor(helper, 3.5, 2.5);
		stand(helper, player, 3.5, 2.5);
		arrive(player);
		return player;
	}

	/** Until the client says so, nothing can hurt a player. Without a client, what they hold adds nothing to their blows either. */
	private static void arrive(ServerPlayer player) {
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		player.hasChangedDimension();
		player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7);
	}

	private static void stand(GameTestHelper helper, ServerPlayer player, double x, double z) {
		Vec3 spot = helper.absoluteVec(new Vec3(x, 1, z));
		// Towards the south, where the enemies stand.
		player.teleportTo(player.level(), spot.x, spot.y, spot.z, Set.of(), 0, 8, true);
		player.setDeltaMovement(Vec3.ZERO);
	}

	private static void arm(ServerPlayer player, Weapon weapon) {
		player.stopUsingItem();
		player.setItemInHand(InteractionHand.MAIN_HAND, weapon == Weapon.FISTS || weapon == Weapon.SHIELD ? ItemStack.EMPTY : Fighting.sample(weapon));
		player.setItemInHand(InteractionHand.OFF_HAND, weapon == Weapon.SHIELD ? new ItemStack(Items.SHIELD) : new ItemStack(Items.ARROW, 16));
		if (weapon == Weapon.SHIELD) {
			player.startUsingItem(InteractionHand.OFF_HAND);
		}
	}

	private static Mob dummy(GameTestHelper helper, double z) {
		Mob mob = helper.spawnWithNoFreeWill(EntityTypes.HUSK, new Vec3(3.5, 1, z));
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(70);
		mob.setHealth(70);
		return mob;
	}

	/** One after the other, against an enemy who only stands there. */
	@GameTest(environment = "dfworlds-test:fighting", maxTicks = 2400)
	public void everyMoveDoesWhatItSays(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		ServerLevel level = helper.getLevel();
		List<String> wrong = new ArrayList<>();
		GameTestSequence all = helper.startSequence();
		for (Move move : Move.values()) {
			Weapon weapon = move.weapons().getFirst();
			Mob[] mob = new Mob[1];
			boolean guard = move == Move.RIPOSTE || move == Move.PARRY || move == Move.WALL;
			all.thenExecute(() -> {
				helper.killAllEntitiesOfClass(Mob.class);
				Techniques.stop(player);
				stand(helper, player, 3.5, 2.5);
				player.setHealth(player.getMaxHealth());
				arm(player, weapon);
				mob[0] = dummy(helper, move == Move.BRACE ? 6.5 : 4.3);
				Combatants.of(player).focus = 3;
			}).thenIdle(move == Move.PARRY || weapon == Weapon.SHIELD ? 8 : 2).thenExecute(() -> {
				check(Fighting.weaponOf(player) == weapon, move + ": holds " + Fighting.weaponOf(player));
				if (!Techniques.use(player, move, weapon)) {
					wrong.add(move + " is refused");
				}
				if (Math.abs(Combatants.focus(player) - (3 - move.cost())) > 0.02) {
					wrong.add(move + " leaves " + Combatants.focus(player) + " focus");
				}
			}).thenIdle(3).thenExecute(() -> {
				if (guard) {
					mob[0].doHurtTarget(level, player);
				} else if (move == Move.BRACE) {
					mob[0].setPos(mob[0].position().add(0, 0, -1.6));
				} else if (move == Move.VAULT) {
					player.setOnGround(true);
				} else if (move == Move.STEP) {
					mob[0].doHurtTarget(level, player);
				}
			}).thenIdle(move == Move.CHAINS || move == Move.RAIN ? 45 : move == Move.VAULT ? 25 : 14).thenExecute(() -> {
				float lost = 70 - mob[0].getHealth();
				if (move.strikes() && lost < 1) {
					wrong.add(move + " does no harm");
				}
				if (lost > 45) {
					wrong.add(move + " does " + lost + " damage");
				}
				if ((guard || move == Move.STEP) && player.getHealth() < player.getMaxHealth()) {
					wrong.add(move + " does not protect");
				}
				boolean slowed = mob[0].hasEffect(MobEffects.SLOWNESS);
				if (Set.of(Move.HAMSTRING, Move.TANGLE, Move.PIN, Move.PALM, Move.BASH, Move.QUAKE, Move.PARRY).contains(move) && !slowed) {
					wrong.add(move + " does not slow them down");
				}
				if ((move == Move.DISARM || move == Move.ROAR) && !Combatants.isWeak(mob[0])) {
					wrong.add(move + " does not weaken them");
				}
				if (move == Move.PARRY && !Combatants.isOpen(mob[0])) {
					wrong.add("PARRY leaves no opening");
				}
				if (move == Move.VANISH && !Combatants.isHidden(player)) {
					wrong.add("VANISH hides nobody");
				}
			}).thenIdle(move == Move.VANISH || move == Move.WALL ? 65 : 2);
		}
		all.thenExecute(() -> check(wrong.isEmpty(), String.join("; ", wrong))).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:fighting", maxTicks = 300)
	public void focusComesFromGoodBlows(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		arm(player, Weapon.SWORD);
		Mob mob = dummy(helper, 4.3);
		Fighting.change(player, training -> {
			training.learn(Move.LUNGE, Weapon.SWORD);
			training.learn(Move.WHIRL, Weapon.SWORD);
		});
		helper.startSequence().thenIdle(30).thenExecute(() -> {
			Combatants.of(player).focus = 1;
			float full = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			mob.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), full);
			float after = Combatants.focus(player);
			check(after > 1.25 && after < 1.45, "A blow gives " + after);
			mob.damageCooldownTime = 0;
			mob.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), full * 0.2F);
			check(Combatants.focus(player) - after < 0.12, "Hasty blows give as much");
			Combatants.of(player).focus = 1;
			Techniques.request(player, false);
			check(Combatants.focus(player) < 0.01 && Techniques.of(player).move == Move.LUNGE, "The key does nothing");
		}).thenIdle(12).thenExecute(() -> {
			check(Fighting.of(player).uses().getOrDefault(Move.LUNGE, 0) == 1, "It did not count");
			float before = Combatants.focus(player);
			Techniques.request(player, true);
			check(Techniques.of(player) == null && Combatants.focus(player) == before, "It works without focus");
			mob.discard();
			Combatants.of(player).focus = 3;
			Combatants.of(player).lastFight = helper.getLevel().getGameTime() - 1000;
		}).thenIdle(210).thenExecute(() -> check(Combatants.focus(player) == 1, "Focus stays at " + Combatants.focus(player))).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:fighting", maxTicks = 100)
	public void whatIsLearnedIsSaved(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		Fighting.change(player, training -> {
			training.learn(Move.QUAKE, Weapon.HAMMER);
			training.used(Move.QUAKE);
			training.read(Move.CLEAVE);
			training.hear(17);
			training.choose(Weapon.HAMMER, true, Move.QUAKE);
		});
		Training before = Fighting.of(player), after = Fighting.CODEC.parse(JsonOps.INSTANCE, Fighting.CODEC.encodeStart(JsonOps.INSTANCE, before).getOrThrow()).getOrThrow();
		check(after.moves().equals(Set.of(Move.QUAKE)) && after.uses().equals(Map.of(Move.QUAKE, 1)) && after.reads().equals(Map.of(Move.CLEAVE, 1)) && after.heard().equals(Set.of(17))
			&& after.choice(Weapon.HAMMER).second() == Move.QUAKE && after.choice(Weapon.HAMMER).first() == null, "Something is lost");
		check(Fighting.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString("{\"moves\":[\"QUAKE\",\"GONE\"],\"uses\":{\"GONE\":3},\"choices\":{\"HAMMER\":{\"first\":\"GONE\"}}}")).getOrThrow().moves().equals(Set.of(Move.QUAKE)), "Something unknown breaks a save");
		Fighting.forget(player);
		check(Fighting.of(player).moves().isEmpty(), "The next character knows it, too");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:fighting", maxTicks = 100)
	public void stancesChangeBlows(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		arm(player, Weapon.AXE);
		Mob mob = dummy(helper, 4.3);
		Fighting.change(player, training -> training.teach(new School(1, "the Test", Weapon.AXE, Move.CLEAVE, Stance.FINISHING, Move.ROAR, "DWARF", 1, 1, "", -1, Demand.HUNT, Demand.DUEL, -1)));
		Fighting.change(player, training -> training.teach(new School(1, "the Test", Weapon.AXE, Move.CLEAVE, Stance.FINISHING, Move.ROAR, "DWARF", 1, 1, "", -1, Demand.HUNT, Demand.DUEL, -1)));
		check(Fighting.of(player).choice(Weapon.AXE).stance() == Stance.FINISHING, "The stance is not used");
		var blow = player.damageSources().playerAttack(player);
		check(Math.abs(Combatants.damageTo(mob, blow, 10) - 9) < 0.01, "Unhurt: " + Combatants.damageTo(mob, blow, 10));
		mob.setHealth(20);
		check(Math.abs(Combatants.damageTo(mob, blow, 10) - 13) < 0.01, "Hurt: " + Combatants.damageTo(mob, blow, 10));
		arm(player, Weapon.SWORD);
		check(Combatants.damageTo(mob, blow, 10) == 10, "It works with a sword, too");
		Combatants.open(mob, 20, player);
		check(Math.abs(Combatants.damageTo(mob, blow, 10) - 13.5) < 0.01, "An opening is worth nothing");
		check(Combatants.cannotStrike(mob) && !mob.doHurtTarget(helper.getLevel(), player), "They strike while they stagger");
		helper.succeed();
	}

	private static PathfinderMob champion(GameTestHelper helper, ItemStack weapon, Move move) {
		PathfinderMob mob = helper.spawn(EntityTypes.VINDICATOR, 3, 1, 4);
		mob.setItemSlot(EquipmentSlot.MAINHAND, weapon);
		mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
		mob.setHealth(200);
		Foes.teach(mob, List.of(move));
		return mob;
	}

	/** First the player stands there, then they step aside, and then they do it often enough to learn it. */
	@GameTest(environment = "dfworlds-test:fighting_foes", maxTicks = 400)
	public void signsCanBeRead(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		arm(player, Weapon.AXE);
		PathfinderMob foe = champion(helper, new ItemStack(Items.IRON_AXE), Move.CLEAVE);
		helper.startSequence().thenIdle(2).thenExecute(() -> {
			foe.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(2);
			Foes.begin(foe, player, Move.CLEAVE, Weapon.AXE, 1);
			check(Foes.isWindingUp(foe) && Combatants.cannotStrike(foe), "There is no sign");
		}).thenExecuteFor(Windup.LENGTH + 4, () -> Foes.go(foe)).thenExecute(() -> {
			check(player.getHealth() < player.getMaxHealth(), "It does not hurt");
			check(Fighting.of(player).reads().isEmpty(), "Standing there is reading it");
			player.setHealth(20);
			Techniques.stop(foe);
			Foes.begin(foe, player, Move.CLEAVE, Weapon.AXE, 1);
		}).thenExecuteFor(Windup.LENGTH - 4, () -> Foes.go(foe)).thenExecute(() -> stand(helper, player, 6.8, 2.5)).thenExecuteFor(9, () -> Foes.go(foe)).thenExecute(() -> {
			check(player.getHealth() == 20, "It hurts those who step aside");
			check(Fighting.of(player).reads().getOrDefault(Move.CLEAVE, 0) == 1, "Nothing was read: " + Fighting.of(player).reads());
			check(Combatants.isOpen(foe) && Combatants.isStaggered(foe), "There is no opening");
			check(PlayerSkills.of(player).experience(Skill.DODGER) > 0, "Nobody learns to dodge");
			for (int i = 1; i < Training.SEEN_THROUGH; i++) {
				Combatants.read(player, foe, Move.CLEAVE);
			}
			check(Fighting.of(player).moves().contains(Move.CLEAVE) && Fighting.of(player).choice(Weapon.AXE).first() == Move.CLEAVE, "Seeing through it teaches nothing");
		}).thenSucceed();
	}

	/** Left alone, a skilled enemy uses a move after a while. With the setting off, nobody does. */
	@GameTest(environment = "dfworlds-test:fighting_foes", maxTicks = 500)
	public void skilledEnemiesUseMoves(GameTestHelper helper) {
		ServerPlayer player = fighter(helper);
		PathfinderMob foe = champion(helper, new ItemStack(Items.IRON_AXE), Move.WHIRL);
		check(Foes.isSkilled(foe), "They forgot it");
		PathfinderMob other = helper.spawn(EntityTypes.VINDICATOR, 6, 1, 6);
		helper.getLevel().getGameRules().set(WorldSettings.SKILLED_FOES, false, helper.getLevel().getServer());
		check(!Foes.isSkilled(other), "The setting does nothing");
		helper.getLevel().getGameRules().set(WorldSettings.SKILLED_FOES, true, helper.getLevel().getServer());
		other.discard();
		boolean[] seen = new boolean[1];
		helper.onEachTick(() -> {
			player.setHealth(20);
			seen[0] |= Foes.isWindingUp(foe);
		});
		helper.succeedWhen(() -> helper.assertTrue(seen[0] && Techniques.isBusy(foe), "No move yet, target " + foe.getTarget()));
	}

	@GameTest(environment = "dfworlds-test:fighting_masters", maxTicks = 700)
	public void mastersTeachThoseWhoEarnIt(GameTestHelper helper) {
		MoodGameTest.Scene scene = MoodGameTest.prepare(helper, "hamlet");
		ServerLevel level = scene.level();
		ServerPlayer player = scene.player();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		int home = scene.town().site().id();
		School school = Fighting.schools(level).at(home).stream().findFirst().orElseThrow(() -> new IllegalStateException("No style in this town"));
		HistoricalFigure master = Masters.of(level, school).orElseThrow(() -> new IllegalStateException("Nobody teaches it"));
		String[] won = new String[1];
		helper.startSequence().thenIdle(20).thenExecute(() -> {
			scene.keepQuiet();
			String rumor = Masters.hearsay(player, story, home);
			check(rumor != null && rumor.contains(school.name()) && Fighting.of(player).heard().contains(school.founder()), "Nobody tells of it: " + rumor);
			check(Masters.reply(player, master, home).isPresent(), "The master has nothing to say about it");
			check(Masters.styles(player).size() == 1 && Masters.styles(player).getFirst().task().startsWith("Ask "), "The page says " + Masters.styles(player));
			check(Masters.answer(player, story, master, home, "news") == null, "They answer everything");
			Answer first = Masters.answer(player, story, master, home, "style");
			check(first.replies().stream().anyMatch(r -> r.id().equals("style:accept")), "There is nothing to accept");
			Masters.answer(player, story, master, home, "style:learn");
			check(Fighting.of(player).moves().isEmpty(), "They teach just anybody");
			Masters.answer(player, story, master, home, "style:accept");
			check(Masters.promises(player, story).size() == 1, "It is not in the journal");
			// What the master asks for depends on the style, so it is simply done here.
			Demand demand = school.trial();
			for (int i = 0; i < demand.count(); i++) {
				Fighting.change(player, training -> training.progress(school, demand));
			}
			check(Masters.answer(player, story, master, home, "style").replies().stream().anyMatch(r -> r.id().equals("style:learn")), "They want more");
			Masters.answer(player, story, master, home, "style:learn");
			check(Fighting.of(player).moves().contains(school.first()) && Fighting.of(player).choice(school.weapon()).first() == school.first(), "Nothing learned");
			Masters.answer(player, story, master, home, "style:learn");
			check(Fighting.of(player).stances().isEmpty(), "They go on without practice");
			for (int i = 0; i < Training.PRACTICE; i++) {
				Fighting.change(player, training -> training.used(school.first()));
			}
			Masters.answer(player, story, master, home, "style:learn");
			check(Fighting.of(player).stances().contains(school.stance()), "No stance");
			// Now a duel.
			Villager body = (Villager) scene.body(master.id());
			player.teleportTo(body.getX(), body.getY(), body.getZ() + 2);
			player.getAbilities().invulnerable = false;
			arrive(player);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
			Duels.begin(body, player, school, result -> won[0] = result.toString());
			check(Duels.isDueling(body) && !Duels.areDueling(body, player), "It begins at once");
			check(Fighting.weaponOf(body.getMainHandItem()) == school.weapon(), "The master has no weapon");
		}).thenIdle(70).thenExecuteFor(200, () -> {
			player.setHealth(20);
			Villager body = (Villager) scene.body(master.id());
			if (won[0] == null && Duels.areDueling(body, player)) {
				body.damageCooldownTime = 0;
				body.hurtServer(level, player.damageSources().playerAttack(player), 9);
				check(body.getHealth() == body.getMaxHealth(), "The master is hurt");
			}
		}).thenExecute(() -> {
			Villager body = (Villager) scene.body(master.id());
			check("true".equals(won[0]), "The duel ended with " + won[0]);
			check(!Duels.isDueling(body) && body.getMainHandItem().isEmpty(), "It is not over");
			Duels.begin(body, player, school, result -> won[0] = "again " + result);
		}).thenIdle(70).thenExecute(() -> {
			player.setHealth(6);
			player.damageCooldownTime = 0;
			player.hurtServer(level, player.damageSources().mobAttack((Villager) scene.body(master.id())), 5);
			check("again false".equals(won[0]) && player.isAlive(), "Losing ends with " + won[0] + ", " + player.getHealth() + ", " + Duels.areDueling(player, scene.body(master.id())) + ", " + player.isInvulnerableTo(level, player.damageSources().generic()) + ", " + player.connection.hasClientLoaded());
			ItemStack manual = ManualItem.any(level, new Random(4));
			check(!manual.isEmpty() && manual.getHoverName().getString().startsWith("Manual of the "), "It is called " + manual.getHoverName().getString());
			player.setItemInHand(InteractionHand.MAIN_HAND, manual);
			int known = Fighting.of(player).moves().size();
			manual.use(level, player, InteractionHand.MAIN_HAND);
			check(Fighting.of(player).moves().size() == known + 1, "The manual teaches nothing");
			manual.use(level, player, InteractionHand.MAIN_HAND);
			check(Fighting.of(player).stances().size() == 1, "The manual asks for no practice");
			scene.close();
		}).thenSucceed();
	}
}
