package io.github.gwmandrona.dfworlds.creature;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.keepRunning;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.reload;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.save;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.sendAway;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Move;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Checks dragons, giants and the others of their rank on a real server. */
public class LegendaryGameTest {
	private static final int NEAR = 5, FAR = 13;

	private static LegendaryBeast beast(GameTestHelper helper, int y, Breed breed, boolean still) {
		for (int x = 0; x < 20; x++) {
			for (int z = 0; z < 8; z++) helper.setBlock(x, y, z, Blocks.STONE);
		}
		return LegendaryScenes.place(helper.getLevel(), helper.absolutePos(new BlockPos(3, y + 1, 4)), breed, 1, still);
	}

	private static Villager victim(GameTestHelper helper, int x, int y) {
		Villager victim = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, x, y + 1, 4);
		victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		victim.setHealth(1000);
		return victim;
	}

	private static void put(GameTestHelper helper, Mob mob, int x, int y) {
		Vec3 at = helper.absoluteVec(new Vec3(x + 0.5, y + 1, 4.5));
		mob.stopRiding();
		mob.setDeltaMovement(Vec3.ZERO);
		mob.teleportTo(at.x, at.y, at.z);
	}

	/** Floors of tests that are over may hang above this one, and a roc dives only under the open sky. */
	private static void openSky(GameTestHelper helper, int above) {
		int top = helper.getLevel().getMaxY() - helper.absolutePos(BlockPos.ZERO).getY();
		for (BlockPos pos : BlockPos.betweenClosed(0, above, 0, 24, top, 8)) {
			if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
		}
	}

	/** Each stands on a floor of its own with someone who is now near and now far. The roc has the highest, for it needs the sky. */
	@GameTest(environment = "dfworlds-test:legendary_moves", maxTicks = 2400)
	public void eachMonsterFightsInItsOwnWay(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 32);
		openSky(helper, 181);
		List<Breed> order = List.of(Breed.DRAGON, Breed.HYDRA, Breed.COLOSSUS, Breed.GIANT, Breed.CYCLOPS, Breed.ETTIN, Breed.MINOTAUR, Breed.ROC);
		Map<Breed, LegendaryBeast> beasts = new EnumMap<>(Breed.class);
		Map<Breed, Villager> victims = new EnumMap<>(Breed.class);
		Map<Breed, Float> health = new EnumMap<>(Breed.class);
		Map<Breed, Move> last = new EnumMap<>(Breed.class);
		Set<Move> worked = EnumSet.noneOf(Move.class);
		Set<Breed> struck = EnumSet.noneOf(Breed.class);
		for (Breed breed : order) {
			int y = 40 + order.indexOf(breed) * 20;
			LegendaryBeast beast = beast(helper, y, breed, false);
			beast.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
			beasts.put(breed, beast);
			Villager victim = victim(helper, NEAR, y);
			// Without a will of its own it would hang in the air after the first blow. Only a gust has to move it.
			victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(breed == Breed.ROC ? 0 : 1);
			victims.put(breed, victim);
		}
		int[] age = {0};
		helper.onEachTick(() -> {
			boolean moveThem = age[0]++ % 200 == 0, near = age[0] / 200 % 2 == 0;
			beasts.forEach((breed, beast) -> {
				Villager victim = victims.get(breed);
				int y = 40 + order.indexOf(breed) * 20;
				if (moveThem) {
					put(helper, beast, 3, y);
					put(helper, victim, near ? NEAR : FAR, y);
					beast.setTarget(victim);
				}
				Move move = beast.move();
				if (move != null) last.put(breed, move);
				boolean hurt = victim.getHealth() < health.getOrDefault(breed, 1000F);
				health.put(breed, victim.getHealth());
				if (hurt && move == null) struck.add(breed);
				Move latest = last.get(breed);
				if (latest == null) return;
				// The boulder is still in the air when its thrower is through.
				if (hurt && (move != null || latest == Move.HURL) && latest != Move.SNATCH
					|| latest == Move.GUST && victim.getDeltaMovement().horizontalDistance() > 0.3
					|| latest == Move.SNATCH && victim.getVehicle() == beast && victim.getY() > helper.absolutePos(new BlockPos(0, y + 5, 0)).getY()) worked.add(latest);
			});
		});
		helper.succeedWhen(() -> {
			Set<Move> missing = EnumSet.complementOf(EnumSet.of(Move.DAZED));
			missing.removeAll(worked);
			helper.assertTrue(missing.isEmpty(), "These never hurt anyone: " + missing);
			Set<Breed> idle = EnumSet.complementOf(EnumSet.copyOf(struck));
			helper.assertTrue(idle.isEmpty(), "No plain blow from " + idle);
			beasts.values().forEach(beast -> helper.assertTrue(beast.getHealth() == beast.getMaxHealth(), "Someone hurt the " + beast.breed()));
		});
	}

	private static float blow(GameTestHelper helper, LegendaryBeast beast, ServerPlayer player, Item weapon) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
		beast.setHealth(beast.getMaxHealth());
		// Otherwise a second blow in the same moment would not count.
		beast.damageCooldownTime = 0;
		beast.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 10);
		return beast.getMaxHealth() - beast.getHealth();
	}

	@GameTest
	public void bronzeFearsOnlyTheMace(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		LegendaryBeast colossus = beast(helper, 210, Breed.COLOSSUS, true);
		helper.assertTrue(blow(helper, colossus, player, Items.MACE) > 2 * blow(helper, colossus, player, Items.IRON_SWORD), "A sword is as good as a mace against bronze");
		helper.assertFalse(colossus.hurtServer(helper.getLevel(), colossus.damageSources().lava(), 10), "Lava hurt bronze");
		helper.assertFalse(colossus.addEffect(new MobEffectInstance(MobEffects.POISON, 100)), "Bronze was poisoned");
		colossus.discard();
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void aHydraHealsWhenItIsLeftAlone(GameTestHelper helper) {
		prepare(helper);
		keepRunning(helper, 16);
		LegendaryBeast hydra = beast(helper, 225, Breed.HYDRA, false);
		hydra.hurtServer(helper.getLevel(), hydra.damageSources().generic(), 100);
		float health = hydra.getHealth();
		helper.assertTrue(hydra.headsLeft() == 5, "Heads left: " + hydra.headsLeft());
		helper.runAfterDelay(60, () -> helper.assertTrue(hydra.getHealth() == health, "It healed while the wound was fresh"));
		helper.runAfterDelay(170, () -> {
			helper.assertTrue(hydra.getHealth() > health + 5, "It did not heal: " + hydra.getHealth());
			hydra.discard();
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:legendary_eye", maxTicks = 300)
	public void anArrowInTheEyeBlindsACyclops(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 32);
		LegendaryBeast cyclops = beast(helper, 60, Breed.CYCLOPS, false);
		cyclops.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		cyclops.setTarget(victim(helper, FAR, 60));
		helper.runAfterDelay(20, () -> {
			var arrow = EntityTypes.ARROW.create(helper.getLevel(), EntitySpawnReason.EVENT);
			Vec3 ahead = Vec3.directionFromRotation(0, cyclops.getYHeadRot());
			arrow.setPos(cyclops.position().add(ahead.scale(3)).add(0, 1, 0));
			arrow.setDeltaMovement(ahead.scale(-2));
			cyclops.hurtServer(helper.getLevel(), cyclops.damageSources().arrow(arrow, null), 1);
			helper.assertFalse(cyclops.isBlind(), "An arrow in the leg blinded it");
			arrow.setPos(cyclops.position().add(ahead.scale(3)).add(0, cyclops.getBbHeight() * 0.9, 0));
			cyclops.damageCooldownTime = 0;
			cyclops.hurtServer(helper.getLevel(), cyclops.damageSources().arrow(arrow, null), 1);
			helper.assertTrue(cyclops.isBlind(), "It still sees");
		});
		helper.runAfterDelay(80, () -> helper.assertTrue(cyclops.isBlind() && cyclops.move() == null, "It throws at what it cannot see: " + cyclops.move()));
		helper.runAfterDelay(140, () -> {
			helper.assertFalse(cyclops.isBlind(), "It never sees again");
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:legendary_wall", maxTicks = 600)
	public void aMinotaurRunsIntoTheWall(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 32);
		LegendaryBeast minotaur = beast(helper, 60, Breed.MINOTAUR, false);
		minotaur.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		for (int z = 0; z < 8; z++) {
			for (int y = 61; y < 67; y++) helper.setBlock(16, y, z, Blocks.STONE);
		}
		Villager victim = victim(helper, FAR, 60);
		minotaur.setTarget(victim);
		helper.onEachTick(() -> {
			// Whoever it runs for steps aside at the last moment.
			if (minotaur.move() == Move.CHARGE && minotaur.getDeltaMovement().horizontalDistance() > 0.4) victim.discard();
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(minotaur.isDazed() && minotaur.move() == Move.DAZED, "It is still on its feet, doing " + minotaur.move() + " at " + helper.relativePos(minotaur.blockPosition()));
			minotaur.damageCooldownTime = 0;
			float before = minotaur.getHealth();
			minotaur.hurtServer(helper.getLevel(), minotaur.damageSources().generic(), 10);
			helper.assertTrue(before - minotaur.getHealth() > 12, "It can take as much as ever");
		});
	}

	@GameTest(environment = "dfworlds-test:legendary_claws", maxTicks = 900)
	public void aGoodBlowMakesTheRocLetGo(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 32);
		openSky(helper, 201);
		LegendaryBeast roc = beast(helper, 200, Breed.ROC, false);
		roc.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
		player.setHealth(500);
		Vec3 at = helper.absoluteVec(new Vec3(FAR + 0.5, 201, 4.5));
		player.teleportTo(at.x, at.y, at.z);
		roc.setTarget(player);
		boolean[] caught = {false};
		helper.succeedWhen(() -> {
			if (!caught[0]) {
				helper.assertTrue(player.getVehicle() == roc, "It never caught anyone");
				caught[0] = true;
				helper.assertFalse(roc.hasExactlyOnePlayerPassenger(), "The roc would leave the world with the player");
				roc.damageCooldownTime = 0;
				roc.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 9);
			}
			helper.assertTrue(player.getVehicle() == null, "It still has the player");
			roc.discard();
			player.discard();
		});
	}

	private static HistoricalFigure figure(int id, String race) {
		return new HistoricalFigure(id, "smunstu the test", race, "MALE", HistoricalFigure.MALE, 1, -1, "", false, false, List.of(), List.of(), List.of(), List.of(), List.of(),
			List.of(), List.of(), Fields.EMPTY);
	}

	@GameTest
	public void aMonsterIsTheSameAfterEveryLoad(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		int id = 9100;
		for (String race : List.of("DRAGON", "HYDRA", "BIRD_ROC", "COLOSSUS_BRONZE", "GIANT", "CYCLOPS", "ETTIN", "MINOTAUR")) {
			Breed breed = Breed.of(race).orElseThrow();
			LegendaryBeast beast = (LegendaryBeast) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(3, 240, 4)), figure(id++, race));
			helper.assertTrue(beast.breed() == breed && beast.getMaxHealth() == (float) breed.health(), "A " + race + " became " + beast.breed());
			helper.assertTrue(Math.abs(beast.getBbHeight() - breed.height()) < 0.01, "Its size is " + beast.getBbHeight());
			beast.setNoAi(true);
			beast.setHealth(50);
			beast.showTo(survivor(helper, 2.5, 2.5));
			int twist = beast.twist();
			LegendaryBeast again = (LegendaryBeast) reload(level, beast, save(beast));
			helper.assertTrue(again.breed() == breed && again.twist() == twist && again.getHealth() == 50 && again.getBbHeight() == beast.getBbHeight(),
				"It changed: " + again.breed() + ", health " + again.getHealth());
			helper.assertTrue(save(again).toString().contains("Witnesses"), "It forgot who has seen it");
			again.discard();
		}
		helper.succeed();
	}

	/** Until now they had the bodies of ravagers, iron golems and vindicators. */
	@GameTest(maxTicks = 100)
	public void oldMonstersGetTheirOwnBody(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		HistoricalFigure figure = ExportedWorld.of(level).world().figures().stream().filter(f -> Breed.of(f.race()).isPresent()).findFirst().orElseThrow();
		BlockPos pos = helper.absolutePos(new BlockPos(3, 251, 4));
		for (EntityType<? extends Mob> type : List.of(EntityTypes.RAVAGER, EntityTypes.IRON_GOLEM, EntityTypes.VINDICATOR)) {
			Mob old = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
			old.setAttached(CreatureData.ROLE, Role.BEAST);
			Megabeasts.setRace(old, figure.race());
			old.addTag(NamedCreatures.FIGURE_TAG + figure.id());
			old.addTag("dfworlds.legend_test");
			old.setNoAi(true);
			old.setPersistenceRequired();
			old.setHealth(old.getMaxHealth() / 2);
			level.addFreshEntity(old);
		}
		helper.succeedWhen(() -> {
			List<Mob> now = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(12), mob -> mob.entityTags().contains("dfworlds.legend_test"));
			helper.assertTrue(now.size() == 3 && now.stream().allMatch(mob -> mob instanceof LegendaryBeast), "Still in old bodies, or gone: " + now);
			for (Mob mob : now) {
				LegendaryBeast beast = (LegendaryBeast) mob;
				helper.assertTrue(beast.breed() == Breed.of(figure.race()).orElseThrow() && NamedCreatures.figureId(beast) == figure.id()
					&& beast.getHealth() <= beast.getMaxHealth() * 0.51, "It lost its name or its wounds: " + beast.getHealth());
			}
			now.forEach(Mob::discard);
		});
	}

	@GameTest(maxTicks = 100)
	public void eachMonsterLeavesATrophy(GameTestHelper helper) {
		prepare(helper);
		BlockPos pos = helper.absolutePos(new BlockPos(3, 266, 4));
		for (Breed breed : Breed.values()) beast(helper, 265, breed, true).kill(helper.getLevel());
		helper.succeedWhen(() -> {
			List<ItemStack> left = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(8)).stream().map(ItemEntity::getItem).toList();
			long trophies = left.stream().filter(item -> item.has(DataComponents.CUSTOM_NAME) && item.has(DataComponents.LORE)).count();
			helper.assertTrue(trophies == Breed.values().length, "Trophies: " + trophies + " in " + left);
		});
	}
}
