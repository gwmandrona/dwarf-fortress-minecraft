package io.github.gwmandrona.dfworlds.test;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.creature.Megabeasts;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Checks the named monsters on a real server. */
public class BeastGameTest {
	/** Puts the beast on its own platform high above the other tests, because it attacks everyone it sees. */
	private static Mob beast(GameTestHelper helper, int id, String race, int y) {
		prepare(helper);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, y, z, Blocks.STONE);
			}
		}
		HistoricalFigure figure = new HistoricalFigure(id, "smunstu the test", race, "MALE", HistoricalFigure.MALE, 1, -1, "", false,
			false, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
		Mob mob = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(3, y + 1, 4)), figure);
		return mob;
	}

	/** Neither attacks at first sight in this short time, so they need no environment of their own. */
	@GameTest
	public void guardiansFightAndAnimalPeopleDoNot(GameTestHelper helper) {
		prepare(helper);
		BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 4));
		HistoricalFigure guardian = new HistoricalFigure(9031, "mub the watcher", "HUMAN", "MALE", HistoricalFigure.MALE, 1, -1, "", false, false, List.of(), List.of(),
			List.of(), List.of(), List.of(), List.of(), List.of(), new Fields(List.of("active_interaction"), List.of("MYTHICAL_1_3")));
		Mob fighter = NamedCreatures.spawnGuardian(helper.getLevel(), pos, guardian);
		helper.assertTrue(fighter.getMaxHealth() == 160 && !(fighter instanceof Villager), "The guardian is weak: " + fighter);
		fighter.discard();
		HistoricalFigure jaguar = new HistoricalFigure(9032, "asno the spotted", "JAGUAR_MAN", "MALE", HistoricalFigure.MALE, 1, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", 1, 100)), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
		Mob neighbor = NamedCreatures.spawn(helper.getLevel(), pos, jaguar);
		helper.assertTrue(neighbor instanceof Villager, "A jaguar man of the town became " + neighbor);
		neighbor.discard();
		helper.succeed();
	}

	/** Keeps it where it is, so only its breath can reach far. A ravager sets its base speed every tick, so changing that does nothing. */
	private static void root(Mob mob) {
		mob.getAttribute(Attributes.MOVEMENT_SPEED).addPermanentModifier(new AttributeModifier(
			Identifier.fromNamespaceAndPath("dfworlds-test", "rooted"), -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
	}

	/** For tests that run apart. People from tests that are over still stand about, and a beast would go for them. */
	private static void sendAway(GameTestHelper helper) {
		helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(128, 256, 128), mob -> true).forEach(Mob::discard);
	}

	private static ServerPlayer visitor(GameTestHelper helper, int x, int y) {
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		BlockPos pos = helper.absolutePos(new BlockPos(x, y + 1, 4));
		player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		return player;
	}

	/**
	 * Runs apart from the other tests, or the dragon may go for someone else's companion. A new player cannot be hurt for
	 * three seconds, so sometimes only the second breath counts.
	 */
	@GameTest(environment = "dfworlds-test:beast_fire", maxTicks = 600)
	public void dragonsBreatheFireAndShowTheirHealth(GameTestHelper helper) {
		sendAway(helper);
		Mob dragon = beast(helper, 9001, "DRAGON", 50);
		root(dragon);
		ServerPlayer player = visitor(helper, 11, 50);
		helper.assertFalse(dragon.hurtServer(helper.getLevel(), dragon.damageSources().lava(), 10), "Lava hurt a dragon");
		helper.succeedWhen(() -> {
			helper.assertTrue(Megabeasts.showsBar(dragon, player), "No health bar");
			helper.assertTrue(player.isOnFire(), "The dragon breathed no fire, its target is " + dragon.getTarget() + " from " + dragon.position());
		});
	}

	/** Runs apart from the other tests, so that nobody else hurts the player. */
	@GameTest(environment = "dfworlds-test:beast_wall", maxTicks = 300)
	public void wallsStopABreath(GameTestHelper helper) {
		sendAway(helper);
		Mob beast = beast(helper, 9002, "DRAGON", 70);
		root(beast);
		ServerPlayer player = visitor(helper, 11, 70);
		for (int z = 0; z < 8; z++) {
			for (int y = 71; y < 77; y++) {
				helper.setBlock(8, y, z, Blocks.STONE);
			}
		}
		String[] cause = {"nothing"};
		helper.onEachTick(() -> {
			if (player.getLastDamageSource() != null) cause[0] = player.getLastDamageSource() + " from " + player.getLastDamageSource().getEntity();
		});
		helper.runAfterDelay(200, () -> {
			helper.assertTrue(player.getHealth() == player.getMaxHealth(), "The player behind the wall was hurt by " + cause[0]);
			helper.assertFalse(Megabeasts.showsBar(beast, player), "The bar gave the beast away");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void hydrasBiteEveryoneAround(GameTestHelper helper) {
		Mob hydra = beast(helper, 9003, "HYDRA", 90);
		Villager[] people = new Villager[3];
		for (int i = 0; i < people.length; i++) {
			people[i] = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 91, 2 + i * 2);
			people[i].getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
			people[i].setHealth(1000);
		}
		helper.succeedWhen(() -> {
			for (Villager person : people) {
				helper.assertTrue(person.getHealth() < 1000, "The hydra spared someone");
			}
			helper.assertTrue(hydra.isAlive(), "The hydra died");
		});
	}

	@GameTest
	public void arrowsGlanceOffBronze(GameTestHelper helper) {
		Mob colossus = beast(helper, 9004, "COLOSSUS_BRONZE", 110);
		ServerPlayer player = visitor(helper, 14, 110);
		var arrow = EntityTypes.ARROW.create(helper.getLevel(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
		helper.assertFalse(colossus.hurtServer(helper.getLevel(), player.damageSources().arrow(arrow, player), 10), "The arrow hurt it");
		helper.assertTrue(colossus.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 10), "The sword did not");
		helper.succeed();
	}

	@GameTest
	public void giantsAreGiant(GameTestHelper helper) {
		Mob giant = beast(helper, 9005, "GIANT", 130);
		helper.assertTrue(giant.getType() == EntityTypes.VINDICATOR && giant.getScale() > 2, "The giant has the wrong body");
		helper.succeed();
	}
}
