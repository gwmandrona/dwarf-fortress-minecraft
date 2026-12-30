package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Boils, drinks, throws and tastes. */
public class AlchemyGameTest {
	private static void check(boolean condition, String message) {
		// Fails this test alone. Any other exception would end the whole run.
		if (!condition) throw new GameTestAssertException(Component.literal(message), 0);
	}

	private static ServerPlayer player(GameTestHelper helper, double x, double z) {
		ServerPlayer player = CreatureGameTest.survivor(helper, x, z);
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		helper.getLevel().getGameRules().set(WorldSettings.ALCHEMY, true, helper.getLevel().getServer());
		return player;
	}

	private static void leave(ServerPlayer player) {
		ServerLevel level = player.level();
		level.getServer().getPlayerList().remove(player);
		// Whoever is last closes the door: bandits of other tests should throw nothing.
		if (level.getServer().getPlayerList().getPlayerCount() == 0) level.getGameRules().set(WorldSettings.ALCHEMY, false, level.getServer());
	}

	private static Vial vial(Form form, Virtue virtue, Temper temper, int strength) {
		return new Vial(new Brew(form, virtue, Optional.ofNullable(temper), Optional.empty(), strength, Grade.PLAIN, 0x80C080), 30, form == Form.OIL ? 10 : 0);
	}

	private static AlembicBlockEntity alembic(GameTestHelper helper, BlockPos at) {
		helper.setBlock(at, Alchemy.ALEMBIC);
		return (AlembicBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(at));
	}

	private static List<Substance> mixture(Rules rules, Predicate<Outcome> wanted) {
		Random random = new Random(7);
		for (int i = 0; i < 20000; i++) {
			List<Substance> parts = new ArrayList<>();
			while (parts.size() < 3) {
				Substance next = Substance.ALL.get(random.nextInt(Substance.ALL.size()));
				if (!parts.contains(next)) parts.add(next);
			}
			if (wanted.test(rules.mix(parts))) return parts;
		}
		throw new GameTestAssertException(Component.literal("No such mixture"), 0);
	}

	private static void fill(AlembicBlockEntity still, List<Substance> parts, Form form) {
		for (Substance part : parts) check(still.put(Alchemy.stackOf(part.item())) == null, "Does not take " + part);
		check(still.put(Alchemy.stackOf(form.bases().getFirst())) == null, "Does not take what it is boiled with");
	}

	private static Mob mob(GameTestHelper helper, net.minecraft.world.entity.EntityType<? extends Mob> type, double x, double z) {
		Mob mob = helper.spawn(type, new Vec3(x, 1, z));
		mob.setNoAi(true);
		return mob;
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void everythingInTheListsExists(GameTestHelper helper) {
		for (Substance substance : Substance.ALL) check(BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.Identifier.parse(substance.item())), "There is no " + substance.item());
		for (Form form : Form.values()) for (String base : form.bases()) {
			check(BuiltInRegistries.ITEM.containsKey(net.minecraft.resources.Identifier.parse(base)), "There is no " + base);
			check(Substance.of(base) == null, base + " is both");
		}
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy", maxTicks = 1200)
	public void whoWatchesTheFireGetsAFineBrew(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		Rules rules = Alchemy.rules(player.level());
		AlembicBlockEntity still = alembic(helper, new BlockPos(3, 1, 3));
		List<Substance> parts = mixture(rules, o -> o.kind() == Outcome.Kind.BREW && o.second() >= 0);
		Outcome outcome = rules.mix(parts);
		fill(still, parts, Form.DRAUGHT);
		AlchemyPayloads.Still before = Workbench.view(player, still, true);
		check(before.right() == -1 && before.first() == -1 && !before.sure(), "Shows what nobody knows yet");
		still.light(player);
		int right = still.right(rules, outcome);
		helper.onEachTick(() -> {
			if (!still.isLit() || helper.getTick() % 10 != 0) return;
			// What a careful player does: more air when it is too cold, less when it is too hot.
			if (still.fire().heat() < right - 3 && still.fire().fire() < right + 14) still.blow(true);
			else if (still.fire().heat() > right + 2 && still.fire().fire() > right - 14) still.blow(false);
		});
		helper.startSequence().thenWaitUntil(() -> check(!still.made().isEmpty(), "Not done: " + (still.fire() == null ? still.word() : still.fire().heat() + " for " + right + ", work " + still.fire().work()))).thenExecute(() -> {
			Brew brew = Vial.in(still.made()).orElseThrow().brew();
			check(brew.virtue() == rules.virtue(outcome.first()) && brew.strength() == outcome.strength() && still.made().getCount() == brew.yield(), "Wrong brew: " + brew);
			check(brew.grade().compareTo(Grade.PLAIN) >= 0, "Bad work: " + brew.grade());
			Notes notes = Notebook.of(player);
			check(notes.trials().size() == 1 && notes.knows(Notes.Kind.VIRTUE, outcome.first()) && notes.knows(Notes.Kind.TEMPER, outcome.second()), "Nothing in the notes: " + notes.known());
			check(!CreatureModule.isDfLevel(player.level()) || PlayerSkills.of(player).experience(Skill.ALCHEMIST) > 0, "Learned no skill");
			check(parts.size() == 3 && still.parts().isEmpty() && still.base().isEmpty(), "Something is left");
			Workbench.work(player, still, AlchemyPayloads.Deed.COLLECT, 0);
			check(player.getInventory().contains(stack -> Vial.in(stack).isPresent()), "Did not get it");
			// The same again, as far as there is something to do it with.
			for (Substance part : parts) player.getInventory().add(Alchemy.stackOf(part.item()));
			player.getInventory().add(new ItemStack(Items.GLASS_BOTTLE));
			Workbench.work(player, still, AlchemyPayloads.Deed.REPEAT, 0);
			check(still.substances().equals(parts) && !still.base().isEmpty(), "Does not repeat: " + still.word());
			AlchemyPayloads.Still known = Workbench.view(player, still, true);
			check(known.sure() && known.right() == right && known.hunch().equals(brew.title()), "Does not remember: " + known.hunch());
			leave(player);
		}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:alchemy", maxTicks = 1200)
	public void whatCannotSettleBlowsUpButKillsNobody(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 3);
		player.setHealth(6);
		Rules rules = Alchemy.rules(player.level());
		AlembicBlockEntity still = alembic(helper, new BlockPos(3, 1, 3));
		List<Substance> parts = mixture(rules, o -> o.kind() == Outcome.Kind.UNSETTLED);
		fill(still, parts, Form.SALVE);
		still.light(player);
		for (int i = 0; i < 3; i++) still.blow(true);
		helper.succeedWhen(() -> {
			check(!still.isLit() && still.fire() == null, "Nothing happened yet");
			check(player.isAlive() && player.getHealth() >= 1 && player.getHealth() < 6, "Health " + player.getHealth());
			check(still.made().isEmpty() && still.parts().isEmpty() && !still.isRemoved(), "Should be empty, and whole");
			check(Notebook.of(player).trials().size() == 1, "Learned nothing");
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:alchemy", maxTicks = 600)
	public void nobodyAtTheFireLosesOnlyTime(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		AlembicBlockEntity still = alembic(helper, new BlockPos(3, 1, 3));
		List<Substance> parts = mixture(Alchemy.rules(player.level()), o -> o.kind() == Outcome.Kind.BREW);
		fill(still, parts, Form.OIL);
		still.light(player);
		check(still.takeOut(0).isEmpty(), "Took something out of the boiling pot");
		still.blow(false);
		still.blow(false);
		still.blow(false);
		helper.succeedWhen(() -> {
			check(!still.isLit(), "Still burns");
			check(still.substances().equals(parts), "Lost something");
			var saved = still.saveWithoutMetadata(helper.getLevel().registryAccess());
			AlembicBlockEntity other = alembic(helper, new BlockPos(5, 1, 5));
			other.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved));
			check(other.substances().equals(parts) && !other.base().isEmpty() && other.fire() != null, "Does not remember what is in it");
			Workbench.work(player, still, AlchemyPayloads.Deed.TAKE_OUT, Rules.MOST);
			check(player.getInventory().contains(new ItemStack(Items.SLIME_BALL)), "Did not get it back");
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void tastingTellsWhatIsInIt(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		Rules rules = Alchemy.rules(player.level());
		Substance first = Substance.ALL.get(0), second = Substance.ALL.stream().filter(s -> rules.essence(s) != rules.essence(first)).findFirst().orElseThrow();
		player.getInventory().setItem(0, Alchemy.stackOf(first.item()));
		player.getInventory().setItem(1, Alchemy.stackOf(second.item()));
		Workbench.taste(player, 0);
		Notes notes = Notebook.of(player);
		check(notes.knows(Notes.Fact.of(first)) && notes.knows(Notes.Kind.VIRTUE, rules.essence(first)), "Learned nothing");
		check(player.getInventory().getItem(0).isEmpty(), "Still has it");
		check(Powers.level(player, rules.virtue(rules.essence(first)), false) == 1, "It was harmless");
		// A beginner can do that once a day.
		Workbench.taste(player, 1);
		check(!Notebook.of(player).knows(Notes.Fact.of(second)) && !player.getInventory().getItem(1).isEmpty(), "Tasted twice in a day");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void oldPagesTeachARecipe(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		ItemStack page = PageItem.create(player.level(), new Random(3));
		PageItem.Page text = page.get(PageItem.TYPE);
		check(!PageItem.read(player, text).isEmpty(), "Taught nothing");
		Notes notes = Notebook.of(player);
		check(notes.trials().size() == 1 && notes.trials().getFirst().taught(), "Not in the notes");
		for (String part : text.parts()) check(notes.knows(Notes.Fact.of(Substance.of(part))), "Does not know " + part);
		check(PageItem.read(player, text).isEmpty(), "Taught the same twice");
		Alchemy.forget(player);
		check(Notebook.of(player).known().isEmpty(), "A new character remembers");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void nobodyHoldsMoreThanThreePowers(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		for (Virtue virtue : List.of(Virtue.STONE, Virtue.TIDE, Virtue.SIGHT, Virtue.BLOOD)) Brewing.help(player, vial(Form.DRAUGHT, virtue, null, 1));
		check(Powers.boonsOf(player).size() == Brewing.MOST && Powers.level(player, Virtue.BLOOD, true) == 1, "Holds " + Powers.boonsOf(player));
		// Mending washes out what is bad, and a power keeps its own bad side away.
		Brewing.harm(player.level(), null, player, vial(Form.FLASK, Virtue.STORM, null, 1));
		Brewing.harm(player.level(), null, player, vial(Form.FLASK, Virtue.BLOOD, null, 1));
		check(Powers.level(player, Virtue.STORM, false) == 1 && Powers.level(player, Virtue.BLOOD, false) == 0, "Not kept away");
		Brewing.help(player, vial(Form.DRAUGHT, Virtue.MENDING, null, 1));
		check(Powers.level(player, Virtue.STORM, false) == 0, "Not washed out");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void secondLifeAndPatienceSaveTheirDrinker(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		ServerLevel level = player.level();
		Brewing.help(player, vial(Form.DRAUGHT, Virtue.GRAVE, Temper.PATIENT, 2));
		check(Powers.level(player, Virtue.GRAVE, true) == 0 && Brewing.waiting(player) != null, "Did not wait");
		player.hurtServer(level, level.damageSources().generic(), 12);
		check(Powers.level(player, Virtue.GRAVE, true) == 2 && Brewing.waiting(player) == null, "Did not wake");
		player.damageCooldownTime = 0;
		player.hurtServer(level, level.damageSources().generic(), 100);
		check(player.isAlive() && player.getHealth() >= 9 && Powers.level(player, Virtue.GRAVE, true) == 0, "Health " + player.getHealth());
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy")
	public void goodPowersWork(GameTestHelper helper) {
		ServerPlayer player = player(helper, 2, 2);
		ServerLevel level = player.level();
		for (Virtue virtue : List.of(Virtue.EMBER, Virtue.BLOOD, Virtue.FURY)) Brewing.help(player, vial(Form.DRAUGHT, virtue, null, 2));
		player.hurtServer(level, level.damageSources().inFire(), 5);
		check(player.getHealth() == 20, "Burned");
		Mob zombie = mob(helper, EntityTypes.HUSK, 3, 2);
		player.hurtServer(level, level.damageSources().mobAttack(zombie), 8);
		check(zombie.isOnFire(), "Does not burn");
		float before = player.getHealth();
		double strong = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		zombie.hurtServer(level, level.damageSources().playerAttack(player), 6);
		check(player.getHealth() > before, "Got nothing back");
		check(player.getAttributeValue(Attributes.ATTACK_DAMAGE) > strong, "Is not furious");
		check(Powers.visibility(player) == 1, "Hidden for no reason");
		Brewing.help(player, vial(Form.DRAUGHT, Virtue.SHADE, null, 3));
		check(player.getVisibilityPercent(level, zombie) < 0.3, "Seen from " + player.getVisibilityPercent(level, zombie));
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy_flasks", maxTicks = 200)
	public void flasksHarmAndMercySparesFriends(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		ServerLevel level = player.level();
		Mob zombie = mob(helper, EntityTypes.HUSK, 5, 5);
		Mob villager = mob(helper, EntityTypes.VILLAGER, 6, 5);
		throwAt(player, zombie, vial(Form.FLASK, Virtue.STONE, Temper.MERCIFUL, 1));
		helper.succeedWhen(() -> {
			check(Powers.level(zombie, Virtue.STONE, false) == 1, "Not petrified");
			check(zombie.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "Can still move");
			check(villager.getActiveEffects().isEmpty() && villager.getHealth() == villager.getMaxHealth(), "Hurt a villager");
			check(level.getEntitiesOfClass(ThrownFlask.class, zombie.getBoundingBox().inflate(12)).isEmpty(), "The flask is still there");
			leave(player);
		});
	}

	private static void throwAt(LivingEntity from, LivingEntity to, Vial vial) {
		double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
		Projectile.spawnProjectileUsingShoot(ThrownFlask::new, (ServerLevel) from.level(), BrewItem.stack(vial, 1), from, dx, to.getY(0.5) - from.getEyeY() + 0.4, dz, 0.9F, 0);
	}

	@GameTest(environment = "dfworlds-test:alchemy_flasks", maxTicks = 300)
	public void aPatientFlaskWaitsForAnEnemy(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		ServerLevel level = player.level();
		ThrownFlask flask = new ThrownFlask(level, player, BrewItem.stack(vial(Form.FLASK, Virtue.SIGHT, Temper.PATIENT, 1), 1));
		Vec3 at = helper.absoluteVec(new Vec3(5, 2, 5));
		flask.setPos(at);
		level.addFreshEntity(flask);
		helper.runAfterDelay(60, () -> check(flask.isAlive(), "Did not wait"));
		Mob[] zombie = new Mob[1];
		helper.runAfterDelay(70, () -> zombie[0] = mob(helper, EntityTypes.HUSK, 5, 6));
		helper.succeedWhen(() -> {
			check(zombie[0] != null && Powers.level(zombie[0], Virtue.SIGHT, false) == 1, "It did not burst");
			check(!flask.isAlive(), "It is still there");
			leave(player);
		});
	}

	@GameTest(environment = "dfworlds-test:alchemy_flasks", maxTicks = 200)
	public void badPowersWork(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		ServerLevel level = player.level();
		Mob drowning = mob(helper, EntityTypes.PILLAGER, 2, 5), mad = helper.spawn(EntityTypes.HUSK, new Vec3(5, 1, 2)), doomed = mob(helper, EntityTypes.HUSK, 5, 3), near = mob(helper, EntityTypes.HUSK, 6, 4);
		Brewing.harm(level, player, drowning, vial(Form.FLASK, Virtue.TIDE, null, 1));
		Brewing.harm(level, player, mad, vial(Form.FLASK, Virtue.FURY, null, 1));
		Brewing.harm(level, player, doomed, vial(Form.FLASK, Virtue.GRAVE, null, 2));
		helper.runAfterDelay(45, () -> {
			check(drowning.getHealth() < drowning.getMaxHealth(), "Does not drown");
			check(mad.getTarget() instanceof Mob, "Knows its friends");
			float before = near.getHealth();
			doomed.kill(level);
			check(near.getHealth() < before && Powers.level(near, Virtue.GRAVE, false) == 2, "Took nobody along");
			leave(player);
			helper.succeed();
		});
	}

	@GameTest(environment = "dfworlds-test:alchemy_flasks")
	public void oilStaysOnTheBladeForSomeHits(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		ServerLevel level = player.level();
		ItemStack sword = new ItemStack(Items.IRON_SWORD);
		Vial oil = vial(Form.OIL, Virtue.FROST, null, 1);
		player.setItemInHand(InteractionHand.OFF_HAND, sword);
		player.setItemInHand(InteractionHand.MAIN_HAND, BrewItem.stack(oil, 1));
		player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
		check(sword.has(Vial.COATING) && player.getMainHandItem().isEmpty(), "Not on the blade");
		player.setItemInHand(InteractionHand.MAIN_HAND, sword);
		Mob zombie = mob(helper, EntityTypes.HUSK, 2, 2);
		zombie.hurtServer(level, level.damageSources().playerAttack(player), 1);
		check(Powers.level(zombie, Virtue.FROST, false) == 1 && player.getMainHandItem().get(Vial.COATING).hits() == oil.hits() - 1, "The oil does nothing");
		float before = zombie.getHealth();
		zombie.damageCooldownTime = 0;
		zombie.hurtServer(level, level.damageSources().playerAttack(player), 1);
		check(before - zombie.getHealth() > 1.4, "Frost does not crack: " + (before - zombie.getHealth()));
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy_flasks")
	public void salveHealsOthers(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		Mob villager = mob(helper, EntityTypes.VILLAGER, 2, 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, BrewItem.stack(vial(Form.SALVE, Virtue.MENDING, null, 1), 2));
		check(BrewItem.rub(player, InteractionHand.MAIN_HAND, villager), "Did not work");
		check(Powers.level(villager, Virtue.MENDING, true) == 1 && player.getMainHandItem().getCount() == 1, "Not on the villager");
		check(!BrewItem.rub(player, InteractionHand.MAIN_HAND, mob(helper, EntityTypes.HUSK, 3, 2)), "Rubbed it on an enemy");
		leave(player);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:alchemy_bandits", maxTicks = 400)
	public void someBanditsThrowFlasks(GameTestHelper helper) {
		ServerPlayer player = player(helper, 1, 1);
		var bandit = (net.minecraft.world.entity.PathfinderMob) NamedCreatures.spawnBandit(player.level(), helper.absolutePos(new BlockPos(7, 1, 7)), null, -1, "HUMAN");
		check(MobRoles.of(bandit) == Role.BANDIT, "Is a " + MobRoles.of(bandit));
		bandit.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		Poisoners.arm(bandit, 1);
		bandit.setTarget(player);
		helper.onEachTick(() -> bandit.setTarget(player));
		helper.succeedWhen(() -> {
			check(Poisoners.flasks(bandit) == 0, "Threw nothing");
			check(player.getActiveEffects().stream().anyMatch(e -> BuiltInRegistries.MOB_EFFECT.getKey(e.getEffect().value()).getPath().endsWith("_bane")), "Did not hit");
			leave(player);
		});
	}
}
