package io.github.gwmandrona.dfworlds.test;

import com.mojang.authlib.GameProfile;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.smithing.Forge;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Checks the behavior on real mobs in a running server. */
public class CreatureGameTest {
	/** The game only runs the ground right around a test. Whoever walks farther than that stands still without this. */
	public static void keepRunning(GameTestHelper helper, int length) {
		for (int x = 0; x <= length + 16; x += 16) {
			// Also a little beyond both sides. Whoever leans over the edge there may stand in the next chunk, and would freeze.
			for (int z = -2; z <= 10; z += 6) {
				BlockPos pos = helper.absolutePos(new BlockPos(x, 0, z));
				helper.getLevel().setChunkForced(pos.getX() >> 4, pos.getZ() >> 4, true);
			}
		}
	}

	/** For tests that run apart. Mobs and players from tests that are over still stand about, and a beast would go for them. */
	public static void sendAway(GameTestHelper helper) {
		helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(128, 300, 128), mob -> true).forEach(Mob::discard);
		helper.getLevel().players().forEach(player -> player.setGameMode(GameType.SPECTATOR));
	}

	public static void prepare(GameTestHelper helper) {
		CreatureModule.setDfLevels(level -> level == helper.getLevel() || ExportTerrain.isExport(level));
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
			}
		}
	}

	/** A helmet keeps the sun from burning the undead during a test. */
	private static <M extends Mob> M spawnShaded(GameTestHelper helper, EntityType<M> type, int x, int z) {
		M mob = helper.spawn(type, x, 1, z);
		mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		return mob;
	}

	@GameTest(maxTicks = 200)
	public void goblinsAndUndeadFight(GameTestHelper helper) {
		prepare(helper);
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 2, 1, 2);
		Zombie zombie = spawnShaded(helper, EntityTypes.ZOMBIE, 5, 5);
		boolean[] seen = new boolean[2];
		helper.onEachTick(() -> {
			seen[0] |= goblin.getTarget() == zombie;
			seen[1] |= zombie.getTarget() == goblin;
		});
		helper.succeedWhen(() -> helper.assertTrue(seen[0] && seen[1], "They did not target each other"));
	}

	@GameTest(maxTicks = 200)
	public void beatenGoblinRunsInsteadOfFighting(GameTestHelper helper) {
		prepare(helper);
		Pillager goblin = helper.spawn(EntityTypes.PILLAGER, 2, 1, 2);
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 5, 1, 5);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		// Its own civilization, so goblins in neighboring tests do not count as its squad.
		MobRoles.joinCivilization(goblin, 99, "GOBLIN");
		goblin.setHealth(goblin.getMaxHealth() * 0.2F);
		goblin.setLastHurtByMob(zombie);
		double before = goblin.distanceTo(zombie);
		helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == null && goblin.distanceTo(zombie) > before + 1,
			"The goblin did not run"));
	}

	@GameTest(maxTicks = 300)
	public void squadBreaksWhenMostOfItIsDead(GameTestHelper helper) {
		prepare(helper);
		Mob survivor = helper.spawn(EntityTypes.VINDICATOR, 2, 1, 2);
		MobRoles.joinCivilization(survivor, 98, "GOBLIN");
		Mob[] fallen = {helper.spawn(EntityTypes.VINDICATOR, 3, 1, 2), helper.spawn(EntityTypes.VINDICATOR, 2, 1, 3)};
		for (Mob mob : fallen) {
			MobRoles.joinCivilization(mob, 98, "GOBLIN");
		}
		Zombie zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 6, 1, 6);
		zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		zombie.setHealth(1000);
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(survivor.getTarget() == zombie, "The full squad is not fighting");
			for (Mob mob : fallen) {
				mob.kill(helper.getLevel());
			}
		});
		// Unhurt, so only the squad's losses can make it run.
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(survivor.getTarget() == null && survivor.getHealth() == survivor.getMaxHealth(),
				"The survivor is still fighting");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 300)
	public void wolvesAttackTheLoneButNotAGroup(GameTestHelper helper) {
		prepare(helper);
		Mob wolf = helper.spawn(EntityTypes.WOLF, 1, 1, 1);
		Villager first = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 6);
		Villager second = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 6);
		Villager third = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 5);
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(!(wolf.getTarget() instanceof Villager), "The wolf attacked a group");
			second.discard();
			third.discard();
			helper.succeedWhen(() -> helper.assertTrue(wolf.getTarget() == first || !first.isAlive(),
				"The wolf ignores a lone villager"));
		});
	}

	@GameTest
	public void dwarvesAreShortAndBelongToTheirCivilization(GameTestHelper helper) {
		prepare(helper);
		Villager dwarf = helper.spawn(EntityTypes.VILLAGER, 2, 1, 2);
		MobRoles.joinCivilization(dwarf, 7, "DWARF");
		helper.assertValueEqual(7, MobRoles.civilizationOf(dwarf), "civilization");
		helper.assertTrue(dwarf.getScale() < 1, "The dwarf is not short");
		helper.succeed();
	}

	@GameTest(maxTicks = 200)
	public void namedPeopleAndBeastsGetFittingBodies(GameTestHelper helper) {
		prepare(helper);
		Mob dwarf = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 2)), figure(41, "Urist", "DWARF"));
		Mob beast = NamedCreatures.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 1, 5)), figure(42, "Smunstu", "DRAGON"));
		helper.assertTrue(dwarf instanceof Villager && dwarf.getScale() < 1, "The dwarf has the wrong body");
		helper.assertValueEqual(7, MobRoles.civilizationOf(dwarf), "civilization");
		helper.assertTrue(dwarf.entityTags().contains("dfworlds.figure.41"), "The figure tag is missing");
		helper.assertTrue(beast.getBbHeight() > 3 && beast.getHealth() == beast.getMaxHealth(), "The beast has the wrong body");
		helper.succeedWhen(() -> helper.assertTrue(beast.getTarget() == dwarf || !dwarf.isAlive(), "The beast ignores the dwarf"));
	}

	static int civilization(String race) {
		return DfWorldsMod.world().entities().stream()
			.filter(entity -> entity.type().equals("civilization") && entity.race().equals(race)).findFirst().orElseThrow().id();
	}

	/** In the sample world the goblins are at war with the dwarves and have made peace with the humans. */
	@GameTest(maxTicks = 200)
	public void goblinsKeepThePeaceTheExportDescribes(GameTestHelper helper) {
		prepare(helper);
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 1, 1, 1);
		MobRoles.joinCivilization(goblin, civilization("GOBLIN"), "GOBLIN");
		Villager human = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
		MobRoles.joinCivilization(human, civilization("HUMAN"), "HUMAN");
		helper.runAfterDelay(80, () -> {
			helper.assertTrue(goblin.getTarget() != human && human.getHealth() == human.getMaxHealth(), "The goblin broke the peace");
			Villager dwarf = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 2);
			MobRoles.joinCivilization(dwarf, civilization("DWARF"), "DWARF");
			helper.succeedWhen(() -> helper.assertTrue(goblin.getTarget() == dwarf || !dwarf.isAlive(), "The goblin ignores the war"));
		});
	}

	@GameTest(maxTicks = 200)
	public void wildCowsRunFromPeople(GameTestHelper helper) {
		prepare(helper);
		Cow cow = helper.spawn(EntityTypes.COW, 3, 1, 3);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		double before = cow.distanceTo(player);
		helper.assertTrue(Wildlife.isWild(cow), "The cow is not wild");
		helper.succeedWhen(() -> helper.assertTrue(cow.distanceTo(player) > before + 2, "The cow did not run"));
	}

	@GameTest
	public void cuttingASavageForestAgitatesIt(GameTestHelper helper) {
		prepare(helper);
		DfWorld world = DfWorldsMod.world();
		WorldLookup lookup = new WorldLookup(world);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		BlockPos savage = middleOf(lookup, world, true);
		BlockPos calm = middleOf(lookup, world, false);
		// The test server keeps its world between runs.
		Wildlife.calmEverywhere(helper.getLevel());
		Wildlife.disturb(helper.getLevel(), savage, 90, player);
		helper.assertFalse(Wildlife.isAgitated(helper.getLevel(), savage), "Agitated too early");
		Wildlife.disturb(helper.getLevel(), savage, 20, player);
		Wildlife.disturb(helper.getLevel(), calm, 200, player);
		helper.assertTrue(Wildlife.isAgitated(helper.getLevel(), savage), "The savage region stayed calm");
		if (lookup.regionAt(calm.getX(), calm.getZ()) != lookup.regionAt(savage.getX(), savage.getZ())) {
			helper.assertFalse(Wildlife.isAgitated(helper.getLevel(), calm), "The calm region was agitated");
		}
		helper.succeed();
	}

	/** Joins a real survival player. The test framework's own mock player is always in creative mode, and mobs ignore those. */
	public static ServerPlayer survivor(GameTestHelper helper, double x, double z) {
		MinecraftServer server = helper.getLevel().getServer();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "survivor"), false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		// Everyone gets the guide book when they join, but most tests want empty hands.
		player.getInventory().clearContent();
		player.setGameMode(GameType.SURVIVAL);
		Vec3 spot = helper.absoluteVec(new Vec3(x, 1, z));
		player.teleportTo(spot.x, spot.y, spot.z);
		return player;
	}

	@GameTest(maxTicks = 200)
	public void townsRememberMurderAndSendGuards(GameTestHelper helper) {
		prepare(helper);
		int humans = civilization("HUMAN");
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager victim = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 3, 1, 2);
		Villager witness = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
		MobRoles.joinCivilization(victim, humans, "HUMAN");
		MobRoles.joinCivilization(witness, humans, "HUMAN");
		victim.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1);
		helper.assertValueEqual(-10, Standing.of(player, humans), "standing after an assault");
		victim.setInvulnerableTime(0);
		victim.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 100);
		helper.assertTrue(Standing.isEnemy(player, humans), "Murder went unpunished");
		Mob guard = helper.spawn(EntityTypes.IRON_GOLEM, 6, 1, 2);
		MobRoles.joinCivilization(guard, humans, "HUMAN");
		helper.succeedWhen(() -> helper.assertTrue(guard.getTarget() == player, "The guard ignores a murderer"));
	}

	@GameTest
	public void unseenMurderStaysSecret(GameTestHelper helper) {
		prepare(helper);
		int civ = 54_321;
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager victim = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 3, 1, 2);
		MobRoles.joinCivilization(victim, civ, "HUMAN");
		victim.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 100);
		helper.assertFalse(victim.isAlive(), "The victim survived");
		helper.assertValueEqual(0, Standing.of(player, civ), "standing");
		helper.succeed();
	}

	@GameTest
	public void takingFromAnOwnedChestIsTheft(GameTestHelper helper) {
		prepare(helper);
		int civ = 54_322;
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Villager witness = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
		MobRoles.joinCivilization(witness, civ, "HUMAN");
		BlockPos pos = new BlockPos(3, 1, 3);
		helper.setBlock(pos, Blocks.CHEST);
		ChestBlockEntity chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
		chest.setItem(0, new ItemStack(Items.BREAD, 3));
		Crime.markOwned(chest, civ);
		player.openMenu(chest);
		helper.runAfterDelay(3, player::closeContainer);
		helper.runAfterDelay(6, () -> {
			helper.assertValueEqual(0, Standing.of(player, civ), "standing after only looking");
			player.openMenu(chest);
		});
		helper.runAfterDelay(9, () -> {
			chest.removeItem(0, 1);
			player.closeContainer();
		});
		helper.runAfterDelay(12, () -> {
			helper.assertValueEqual(-15, Standing.of(player, civ), "standing after a theft");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void beatenGoblinSurrendersAndCanBeSpared(GameTestHelper helper) {
		prepare(helper);
		int civ = 54_323;
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 4, 1, 2);
		MobRoles.joinCivilization(goblin, civ, "GOBLIN");
		goblin.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
		goblin.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), goblin.getMaxHealth() * 0.9F);
		helper.assertTrue(goblin.isAlive() && Surrender.hasSurrendered(goblin), "The goblin did not surrender");
		helper.assertTrue(goblin.getMainHandItem().isEmpty(), "The goblin kept its axe");
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(goblin.getTarget() == null, "The goblin fights on");
			UseEntityCallback.EVENT.invoker().interact(player, helper.getLevel(), InteractionHand.MAIN_HAND, goblin, null);
			helper.assertValueEqual(10, Standing.of(player, civ), "standing after sparing it");
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 200)
	public void wolvesHuntALonePlayer(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 6.5, 6.5);
		Mob wolf = helper.spawn(EntityTypes.WOLF, 1, 1, 1);
		helper.succeedWhen(() -> helper.assertTrue(wolf.getTarget() == player, "The wolf ignores a lone player"));
	}

	/** In a level made from an export, townspeople belong to the civilization that holds the town. */
	@GameTest(maxTicks = 1200)
	public void villagersInAnExportedTownJoinItsCivilization(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		ExportTerrain export = ExportTerrain.of(level).orElseThrow();
		WorldLookup lookup = new WorldLookup(export.world());
		Site fortress = export.world().sites().stream().filter(site -> site.type().equals("fortress")).findFirst().orElseThrow();
		WorldScale.Area area = lookup.scale().areaOf(fortress);
		int x = (area.minX() + area.maxX()) / 2;
		int z = (area.minZ() + area.maxZ()) / 2;
		BlockPos pos = new BlockPos(x, export.terrain().column(x, z).groundY() + 1, z);
		level.setChunkForced(x >> 4, z >> 4, true);
		// Nobody joins the level before the land around them is there, and test ticks do not wait for it.
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) level.getChunk((x >> 4) + dx, (z >> 4) + dz);
		}
		Villager villager = EntityTypes.VILLAGER.spawn(level, pos, EntitySpawnReason.EVENT);
		helper.succeedWhen(() -> {
			helper.assertValueEqual(lookup.civilizationOf(fortress).id(), MobRoles.civilizationOf(villager), "civilization");
			helper.assertTrue(villager.getScale() < 1, "The dwarf is not short");
			villager.discard();
			level.setChunkForced(x >> 4, z >> 4, false);
		});
	}

	private static Mob bandit(GameTestHelper helper, int x, int z, int gang, HistoricalFigure figure) {
		return NamedCreatures.spawnBandit(helper.getLevel(), helper.absolutePos(new BlockPos(x, 1, z)), figure, gang, "HUMAN");
	}

	@GameTest(maxTicks = 200)
	public void banditsAttackPlayersAndAreNoCitizens(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 6.5, 6.5);
		Mob leader = bandit(helper, 1, 1, 61, figure(43, "tuka crimsonhall", "HUMAN"));
		helper.assertTrue(leader.getMainHandItem().is(Forge.METALWORK) && leader.getMainHandItem().getCustomName() != null, "The leader has no weapon of their own");
		helper.assertTrue(leader.entityTags().contains("dfworlds.figure.43"), "The figure tag is missing");
		helper.succeedWhen(() -> {
			helper.assertTrue(leader.getTarget() == player, "The bandit ignores the player");
			leader.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 1000);
			helper.assertValueEqual(0, Standing.of(player, 61), "standing after killing a bandit");
		});
	}

	@GameTest(maxTicks = 200)
	public void banditsFightGoblinsButNotTheirGang(GameTestHelper helper) {
		prepare(helper);
		Mob first = bandit(helper, 1, 1, 62, figure(44, "one", "HUMAN"));
		Mob second = bandit(helper, 2, 1, 62, figure(45, "two", "HUMAN"));
		Mob goblin = helper.spawn(EntityTypes.VINDICATOR, 6, 1, 6);
		MobRoles.joinCivilization(goblin, civilization("GOBLIN"), "GOBLIN");
		boolean[] seen = new boolean[2];
		helper.onEachTick(() -> {
			helper.assertTrue(first.getTarget() != second && second.getTarget() != first, "The gang fights itself");
			seen[0] |= first.getTarget() == goblin;
			seen[1] |= goblin.getTarget() == first || goblin.getTarget() == second;
		});
		helper.succeedWhen(() -> helper.assertTrue(seen[0] && seen[1], "Bandits and goblins do not fight"));
	}

	private static BlockPos middleOf(WorldLookup lookup, DfWorld world, boolean savage) {
		WorldTile tile = world.tiles().stream().filter(t -> t.isSavage() == savage).findFirst().orElseThrow();
		return new BlockPos(lookup.scale().blockX(tile.x()) + 128, 64, lookup.scale().blockZ(tile.y()) + 128);
	}

	public static HistoricalFigure figure(int id, String name, String race) {
		return new HistoricalFigure(id, name, race, "MALE", HistoricalFigure.MALE, 50, -1, "", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", 7, 100)), List.of(), List.of(), List.of(), List.of(),
			List.of(), Fields.EMPTY);
	}

	@GameTest
	public void practiceMakesTheWeaponHitHarder(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 6.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
		double[] untrained = new double[1];
		helper.runAfterDelay(5, () -> {
			untrained[0] = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			PlayerSkills.practice(player, Skill.SWORDSMAN, SkillLevels.experienceFor(SkillLevels.LEGENDARY));
		});
		helper.runAfterDelay(10, () -> {
			double trained = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			helper.assertTrue(Math.abs(trained - untrained[0] * 1.25) < 0.001,
				"Damage went from " + untrained[0] + " to " + trained);
			helper.succeed();
		});
	}

	@GameTest
	public void hittingAnEnemyTeachesTheWeapon(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 6.5, 6.5);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
		LivingEntity zombie = helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, 2, 1, 2);
		player.attack(zombie);
		helper.assertTrue(PlayerSkills.of(player).experience(Skill.AXEMAN) > 0, "No axe experience");
		helper.assertTrue(PlayerSkills.of(player).experience(Skill.FIGHTER) > 0, "No fighter experience");
		helper.succeed();
	}

	/** What the game writes down about a creature when its chunk is saved. */
	public static CompoundTag save(Mob mob) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, mob.registryAccess());
		mob.save(output);
		return output.buildResult();
	}

	/** Takes a creature out of the world and brings it back from what was saved about it. */
	public static Mob reload(ServerLevel level, Mob mob, CompoundTag saved) {
		mob.discard();
		Entity loaded = EntityType.loadEntityRecursive(saved, level, new EntitySpawnRequest(EntitySpawnReason.LOAD, false), EntityProcessor.NOP);
		// A creature with the id of one that has just gone is not let in.
		loaded.setUUID(UUID.randomUUID());
		level.addFreshEntity(loaded);
		return (Mob) loaded;
	}
}
