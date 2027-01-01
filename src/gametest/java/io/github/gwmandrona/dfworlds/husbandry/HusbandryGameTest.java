package io.github.gwmandrona.dfworlds.husbandry;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.cavern.CavernBeast;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Catches, teaches, rides and fights with animals. */
public class HusbandryGameTest {
	private static final int DAY = 24_000;
	private static final int HIGH = 21;

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	/** A long bridge above the other tests. */
	/** The far end takes a moment to run, which is thousands of ticks here, so tests on a bridge need a generous maxTicks. */
	private static void bridge(GameTestHelper helper) {
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, HIGH - 1, z, Blocks.STONE);
			}
		}
		CreatureGameTest.keepRunning(helper, 32);
	}

	private static Mob spawn(GameTestHelper helper, Species species, int x, int z) {
		return spawn(helper, species, x, 1, z);
	}

	private static Mob spawn(GameTestHelper helper, Species species, int x, int y, int z) {
		BlockPos pos = helper.absolutePos(new BlockPos(x, y, z));
		Mob mob = Animals.create(helper.getLevel(), pos, species);
		mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
		check(helper.getLevel().addFreshEntity(mob), "No " + species);
		return mob;
	}

	private static Mob trained(GameTestHelper helper, Species species, int x, int z, ServerPlayer owner, Stage stage, boolean war, Training.Order order) {
		Mob mob = spawn(helper, species, x, z);
		Animals.set(mob, Training.of(owner.getUUID(), stage, war).told(order));
		return mob;
	}

	private static ItemStack hold(ServerPlayer player, Item item, int count) {
		ItemStack stack = new ItemStack(item, count);
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		return stack;
	}

	/** A right click, first ours and then Minecraft's. */
	private static void use(ServerPlayer player, Mob mob) {
		if (UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, mob, new EntityHitResult(mob)) == InteractionResult.PASS) {
			player.interactOn(mob, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
	}

	private static void rested(Mob mob) {
		Training training = Animals.trainingOf(mob);
		Animals.set(mob, new Training(training.owner(), training.stage(), training.idle(), 0, training.war(), training.drilled(), training.order()));
	}

	/** Chance decides about lessons, so this tries more than once. */
	private static void teachUntil(ServerPlayer player, Mob mob, BooleanSupplier done) {
		for (int i = 0; i < 200 && !done.getAsBoolean(); i++) {
			if (Animals.isTrained(mob)) {
				rested(mob);
			}
			use(player, mob);
		}
		check(done.getAsBoolean(), "It learns nothing: " + Animals.trainingOf(mob));
	}

	private static BlockPos place(ServerPlayer player, BlockPos pos, ItemStack cage) {
		player.setItemInHand(InteractionHand.MAIN_HAND, cage);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false);
		cage.useOn(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, cage, hit));
		check(player.level().getBlockState(pos).is(Cages.CAGE), "The cage was not placed");
		return pos;
	}

	private static CageBlockEntity cageAt(ServerLevel level, BlockPos pos) {
		return (CageBlockEntity) level.getBlockEntity(pos);
	}

	private static ItemStack drop(ServerLevel level, BlockPos pos) {
		List<ItemStack> drops = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos), null, ItemStack.EMPTY);
		check(drops.size() == 1, "A cage drops " + drops);
		level.removeBlock(pos, false);
		return drops.getFirst();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 200)
	public void trapsCatchWildAnimalsAndKeepThem(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 1.5, 6.5);
		BlockPos pos = place(player, helper.absolutePos(new BlockPos(4, 1, 4)), new ItemStack(Cages.CAGE));
		check(player.getMainHandItem().isEmpty(), "The trap is still in the hand");
		// Neither someone's own animal nor a cow is what it waits for.
		Mob own = trained(helper, Species.PANDA, 4, 4, player, Stage.TRAINED, false, Training.Order.STAY);
		Mob cow = helper.spawnWithNoFreeWill(EntityTypes.COW, 4, 1, 4);
		Mob[] bear = new Mob[1];
		helper.startSequence().thenIdle(20)
			.thenExecute(() -> {
				check(own.isAlive() && cow.isAlive() && cageAt(level, pos).isEmpty(), "The trap caught an animal that is not wild");
				own.discard();
				cow.discard();
				bear[0] = spawn(helper, Species.CAVE_BEAR, 4, 4);
				bear[0].setHealth(11);
			})
			.thenWaitUntil(() -> helper.assertTrue(!cageAt(level, pos).isEmpty() && level.getBlockState(pos).getValue(CageBlock.CLOSED), "The trap is still open"))
			.thenExecute(() -> {
				check(bear[0].isRemoved(), "The bear is in the cage and outside of it");
				Mob shown = cageAt(level, pos).shown();
				check(CavernBodies.beastOf(shown) == CavernBeast.CAVE_BEAR && shown.getHealth() == 11, "Another animal is in the cage: " + shown);

				// It learns its first lesson in there.
				ItemStack beef = hold(player, Items.BEEF, 64);
				for (int i = 0; i < 60 && !Animals.isTrained(cageAt(level, pos).wake(level)); i++) {
					Cages.feed(player, cageAt(level, pos), beef);
				}
				Training training = Animals.trainingOf(cageAt(level, pos).wake(level));
				check(training != null && training.stage() == Stage.SEMI_WILD && player.getUUID().equals(training.owner()), "It learned nothing: " + training);
				check(beef.getCount() < 64 && PlayerSkills.of(player).experience(Skill.ANIMAL_TRAINER) > 0, "Nothing eaten, or no practice");

				// Carried somewhere else.
				ItemStack packed = drop(level, pos);
				check(packed.getHoverName().getString().equals("Blind Cave Bear in a Cage") && packed.getMaxStackSize() == 1, "It is called " + packed.getHoverName().getString());
				ItemStack saved = ItemStack.CODEC.parse(level.registryAccess().createSerializationContext(NbtOps.INSTANCE),
					ItemStack.CODEC.encodeStart(level.registryAccess().createSerializationContext(NbtOps.INSTANCE), packed).getOrThrow()).getOrThrow();
				BlockPos there = place(player, helper.absolutePos(new BlockPos(6, 1, 1)), saved);
				check(level.getBlockState(there).getValue(CageBlock.CLOSED) && Animals.trainingOf(cageAt(level, there).wake(level)).equals(training), "It forgot everything on the way");
				Mob free = Cages.open(player, cageAt(level, there));
				check(free != null && level.getEntity(free.getUUID()) == free && Animals.isTrained(free) && free.getHealth() == 11, "It does not come out");
				check(cageAt(level, there).isEmpty() && drop(level, there).getComponentsPatch().isEmpty(), "The empty cage is not empty");
				free.discard();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void lessonsTakeFoodTimeAndTheRightAnimal(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Mob elkBird = spawn(helper, Species.ELK_BIRD, 4, 4);
		check(Wildlife.isWild((Animal) elkBird), "An elk bird is not wild");
		hold(player, Items.BEEF, 5);
		use(player, elkBird);
		check(!Animals.isTrained(elkBird) && player.getMainHandItem().getCount() == 5, "It eats meat");
		hold(player, Items.WHEAT, 64);
		teachUntil(player, elkBird, () -> Animals.isTrained(elkBird));
		check(Animals.trainingOf(elkBird).stage() == Stage.SEMI_WILD && !Riding.carries(elkBird), "One lesson is enough for everything");
		int left = player.getMainHandItem().getCount();
		use(player, elkBird);
		check(player.getMainHandItem().getCount() == left && Animals.trainingOf(elkBird).stage() == Stage.SEMI_WILD, "It learns without a rest");
		teachUntil(player, elkBird, () -> Animals.trainingOf(elkBird).stage() == Stage.TRAINED);
		check(Riding.carries(elkBird) && Animals.follows(elkBird, player) && MobRoles.of(elkBird) == null && !Wildlife.isWild((Animal) elkBird), "It does not obey");

		// Someone else has nothing to say.
		ServerPlayer other = survivor(helper, 6.5, 1.5);
		rested(elkBird);
		hold(other, Items.WHEAT, 5);
		use(other, elkBird);
		check(other.getMainHandItem().getCount() == 5 && !HusbandryModule.mount(other, elkBird), "It listens to a stranger");

		// Without lessons it forgets, one stage at a time.
		ServerLevel level = helper.getLevel();
		HusbandryModule.pass(level.getServer(), elkBird, DAY);
		check(Animals.trainingOf(elkBird).stage() == Stage.TRAINED, "It forgets too soon");
		HusbandryModule.pass(level.getServer(), elkBird, DAY);
		check(Animals.trainingOf(elkBird).stage() == Stage.SEMI_WILD && !Riding.carries(elkBird), "It does not forget: " + Animals.trainingOf(elkBird));
		HusbandryModule.pass(level.getServer(), elkBird, DAY);
		check(!Animals.isTrained(elkBird) && Wildlife.isWild((Animal) elkBird), "It never goes wild again");

		// A fierce one has to be caught first, but not if it is young.
		Mob bear = spawn(helper, Species.BEAR, 6, 6);
		hold(player, Items.BEEF, 64);
		for (int i = 0; i < 30; i++) {
			use(player, bear);
		}
		check(!Animals.isTrained(bear) && player.getMainHandItem().getCount() == 64, "Anyone can tame a bear in the open");
		Mob cub = spawn(helper, Species.BEAR, 2, 6);
		cub.setBaby(true);
		teachUntil(player, cub, () -> Animals.isTrained(cub));
		check(Animals.trainingOf(cub).stage() == Stage.TAME, "The young do not learn it for life");
		HusbandryModule.pass(level.getServer(), cub, 100 * DAY);
		check(Animals.trainingOf(cub).stage() == Stage.TAME, "A tame one forgets");
		List.of(elkBird, bear, cub).forEach(Mob::discard);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry_settings", maxTicks = 100)
	public void settingsTurnItOff(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Mob elkBird = trained(helper, Species.ELK_BIRD, 4, 4, player, Stage.TRAINED, false, Training.Order.STAY);
		level.getGameRules().set(WorldSettings.TRAINING_FADES, false, level.getServer());
		level.getGameRules().set(WorldSettings.WAR_ANIMALS, false, level.getServer());
		HusbandryModule.pass(level.getServer(), elkBird, 50 * DAY);
		check(Animals.trainingOf(elkBird).stage() == Stage.TRAINED, "It forgets, although nothing is forgotten in this world");
		Mob soldier = NamedCreatures.spawnSoldier(level, helper.absolutePos(new BlockPos(6, 1, 6)), null, 81, "HUMAN");
		for (int i = 0; i < 100; i++) {
			check(Cavalry.equip(level, soldier, 81, "HUMAN", true) == null, "War animals come all the same");
		}
		level.getGameRules().set(WorldSettings.TRAINING_FADES, true, level.getServer());
		level.getGameRules().set(WorldSettings.WAR_ANIMALS, true, level.getServer());
		boolean any = false;
		for (int i = 0; i < 200 && !any; i++) {
			any = Cavalry.equip(level, soldier, 81, "HUMAN", true) != null;
		}
		check(any, "No people ever brings animals");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 500)
	public void warAnimalsDefendTheirOwnerAndSpareFriends(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Mob bear = trained(helper, Species.BEAR, 2, 3, player, Stage.TRAINED, false, Training.Order.FOLLOW);
		double before = bear.getAttributeValue(Attributes.ATTACK_DAMAGE);
		float health = bear.getMaxHealth();
		Animals.set(bear, Animals.trainingOf(bear).drill(true));
		hold(player, Items.BEEF, 64);
		teachUntil(player, bear, () -> Animals.trainingOf(bear).war());
		check(bear.getAttributeValue(Attributes.ATTACK_DAMAGE) == before * 1.5 && bear.getMaxHealth() > health * 1.29F, "War training makes no difference");
		Mob villager = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, 6, 1, 2);
		Mob pet = trained(helper, Species.PANDA, 6, 5, player, Stage.TRAINED, false, Training.Order.STAY);
		check(!bear.canAttack(villager) && !bear.canAttack(player) && !bear.canAttack(pet), "It attacks friends");
		check(!villager.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(bear), 5), "It hurts friends");
		Zombie[] zombie = new Zombie[1];
		helper.startSequence().thenIdle(30)
			.thenExecute(() -> {
				check(bear.getTarget() == null, "It attacks " + bear.getTarget());
				zombie[0] = helper.spawn(EntityTypes.ZOMBIE, 6, 1, 6);
				zombie[0].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				zombie[0].setTarget(player);
			})
			.thenWaitUntil(() -> helper.assertTrue(!zombie[0].isAlive() || zombie[0].getLastHurtByMob() == bear, "The bear does not defend its owner"))
			.thenExecute(() -> {
				check(player.isAlive() && villager.isAlive() && pet.isAlive(), "It fought the wrong ones: player " + player.getHealth() + ", villager " + villager.getHealth() + " hurt by " + villager.getLastDamageSource() + ", pet " + pet.getHealth());
				zombie[0].discard();
				bear.discard();
				pet.discard();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void spidersComeWithoutSkeletons(GameTestHelper helper) {
		// Minecraft puts a skeleton on one in a hundred.
		for (int i = 0; i < 1500; i++) check(Animals.create(helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 1)), Species.SPIDER).getPassengers().isEmpty(), "Someone rides on it");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 20_000)
	public void trainedAnimalsComeAlongAndWait(GameTestHelper helper) {
		prepare(helper);
		bridge(helper);
		ServerPlayer player = survivor(helper, 1, 1);
		Vec3 there = helper.absoluteVec(new Vec3(18.5, HIGH, 3.5));
		player.teleportTo(there.x, there.y, there.z);
		List<Mob> coming = new ArrayList<>();
		for (Species species : List.of(Species.ELK_BIRD, Species.SPIDER, Species.DRALTHA)) {
			Mob mob = spawn(helper, species, 1 + 2 * coming.size(), HIGH, 1 + 2 * coming.size());
			Animals.set(mob, Training.of(player.getUUID(), Stage.TRAINED, false).told(Training.Order.FOLLOW));
			coming.add(mob);
		}
		Mob waiting = spawn(helper, Species.PANDA, 10, HIGH, 6);
		Animals.set(waiting, Training.of(player.getUUID(), Stage.TRAINED, false));
		Vec3 spot = waiting.position();
		helper.succeedWhen(() -> {
			for (Mob mob : coming) {
				helper.assertTrue(mob.distanceTo(player) < 7, mob + " does not come to " + player.position() + ", told " + Animals.trainingOf(mob) + ", target " + mob.getTarget()
					+ ", its ground runs " + helper.getLevel().isPositionEntityTicking(mob.blockPosition()) + ", ridden " + mob.getPassengers() + ", players " + helper.getLevel().players().stream().filter(p -> p.getUUID().equals(player.getUUID())).map(ServerPlayer::position).toList());
			}
			check(waiting.position().distanceTo(spot) < 1.5, "It does not wait");
			coming.forEach(Mob::discard);
			waiting.discard();
		});
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 200)
	public void ridersSteerTheirAnimals(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Mob elkBird = spawn(helper, Species.ELK_BIRD, 4, 2);
		use(player, elkBird);
		check(!player.isPassenger(), "A wild one can be ridden");
		Animals.set(elkBird, Training.of(player.getUUID(), Stage.TRAINED, false));
		use(player, elkBird);
		check(player.getVehicle() == elkBird && elkBird.getControllingPassenger() == player, "The rider is not in control");
		player.zza = 1;
		player.setYRot(0);
		Vec3 input = Riding.input(elkBird, player);
		check(input.z == 1 && Riding.speed(elkBird) > 0.2F, "It goes nowhere: " + input);
		player.stopRiding();
		check(elkBird.getControllingPassenger() == null, "It is still steered");

		// The draltha has a camel's saddle, but wants lessons first.
		Camel draltha = (Camel) spawn(helper, Species.DRALTHA, 4, 5);
		hold(player, Items.STICK, 1);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		use(player, draltha);
		check(!player.isPassenger(), "A wild draltha can be ridden");
		Animals.set(draltha, Training.of(player.getUUID(), Stage.TRAINED, false));
		use(player, draltha);
		check(player.getVehicle() == draltha, "Nobody can sit on a draltha");
		player.stopRiding();
		// It throws its rider off once it is wild again.
		use(player, elkBird);
		Animals.set(elkBird, null);
		check(!player.isPassenger(), "The rider stays on a wild animal");
		elkBird.discard();
		draltha.discard();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void minecraftsOwnTamingStillWorks(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Wolf wolf = helper.spawnWithNoFreeWill(EntityTypes.WOLF, 4, 1, 4);
		wolf.setBaby(false);
		hold(player, Items.BONE, 64);
		for (int i = 0; i < 64 && !wolf.isTame(); i++) {
			use(player, wolf);
		}
		check(wolf.isTame() && wolf.isOwnedBy(player) && !Animals.isTrained(wolf), "Bones do not tame wolves");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		boolean sat = wolf.isOrderedToSit();
		use(player, wolf);
		check(wolf.isOrderedToSit() != sat, "It does not sit");

		// It can learn to fight better, and stays what it is.
		double before = wolf.getAttributeValue(Attributes.ATTACK_DAMAGE);
		Animals.set(wolf, Training.of(player.getUUID(), Stage.TAME, false).drill(true));
		hold(player, Items.BEEF, 64);
		teachUntil(player, wolf, () -> Animals.trainingOf(wolf).war());
		check(wolf.getAttributeValue(Attributes.ATTACK_DAMAGE) > before && wolf.isTame(), "The lessons were for nothing");
		HusbandryModule.pass(helper.getLevel().getServer(), wolf, 100 * DAY);
		check(Animals.trainingOf(wolf).war(), "A dog forgets");

		Horse horse = helper.spawnWithNoFreeWill(EntityTypes.HORSE, 6, 1, 6);
		horse.setBaby(false);
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		use(player, horse);
		check(player.getVehicle() == horse && Animals.speciesOf(horse) == null, "Horses are broken in some other way");
		player.stopRiding();
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void theYoungTakeAfterTheirParents(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		Animal hen = (Animal) trained(helper, Species.ELK_BIRD, 3, 3, player, Stage.TRAINED, false, Training.Order.STAY);
		Animal cock = (Animal) trained(helper, Species.ELK_BIRD, 4, 4, player, Stage.TRAINED, false, Training.Order.STAY);
		Animal chick = (Animal) hen.getBreedOffspring(level, cock);
		chick.setBaby(true);
		hen.finalizeSpawnChildFromBreeding(level, cock, chick);
		chick.snapTo(hen.position());
		level.addFreshEntity(chick);
		check(CavernBodies.beastOf(chick) == CavernBeast.ELK_BIRD && chick.isBaby() && Animals.isOwnedBy(chick, player), "Elk birds lay chickens: " + chick);
		hold(player, Items.WHEAT, 64);
		teachUntil(player, chick, () -> Animals.trainingOf(chick).stage() == Stage.TAME);
		List.of(hen, cock, chick).forEach(Mob::discard);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry_war")
	public void warAnimalsKnowTheirMasterAfterLoading(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		Mob soldier = NamedCreatures.spawnSoldier(level, helper.absolutePos(new BlockPos(3, 1, 3)), null, 82, "ELF");
		Mob dog = Cavalry.bring(level, soldier, 82, Mounts.WAR_DOG);
		CompoundTag saved = CreatureGameTest.save(dog);
		Mob loaded = CreatureGameTest.reload(level, dog, saved);
		check(Cavalry.isWarAnimal(loaded) && !Cavalry.isAbandoned(loaded), "It forgot its master: " + saved.getCompoundOrEmpty("fabric:attachments"));
		// Older saves have the master under a name that the risen dead used as well.
		CompoundTag attached = saved.getCompoundOrEmpty("fabric:attachments");
		attached.remove("dfworlds:war_master");
		attached.store("dfworlds:master", UUIDUtil.STRING_CODEC, soldier.getUUID());
		loaded = CreatureGameTest.reload(level, loaded, saved);
		check(Cavalry.isWarAnimal(loaded) && !Cavalry.isAbandoned(loaded), "One from an older save forgot its master");
		check(!CreatureGameTest.save(loaded).getCompoundOrEmpty("fabric:attachments").contains("dfworlds:master"), "The old name is still in use");
		soldier.discard();
		check(Cavalry.isAbandoned(loaded), "It does not mind that its master is gone");
		loaded.discard();
		helper.succeed();
	}

	/** Goblins and their beasts attack whoever they see, so this has a time of its own. */
	@GameTest(environment = "dfworlds-test:husbandry_war", maxTicks = 20_000)
	public void everyPeopleHasItsWarAnimals(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		BlockPos middle = helper.absolutePos(new BlockPos(3, 1, 3));
		for (Mounts kind : Mounts.values()) {
			Mob soldier = NamedCreatures.spawnSoldier(level, middle, null, 82, kind == Mounts.BEAK_DOG ? "GOBLIN" : "ELF");
			Mob animal = Cavalry.bring(level, soldier, 82, kind);
			check(animal != null && Cavalry.isWarAnimal(animal), "No " + kind);
			check(kind.isRidden() == (soldier.getVehicle() == animal), kind + " is ridden wrongly");
			check(MobRoles.civilizationOf(animal) == 82 && Animals.speciesOf(animal) == (kind == Mounts.BEAK_DOG ? Species.BEAK_DOG : null), kind + " belongs to nobody");
			if (kind == Mounts.WAR_DOG || kind == Mounts.WAR_BEAR) {
				check(MobRoles.of(animal) == Role.WAR_ANIMAL, kind + " is a " + MobRoles.of(animal));
			}
			check(!Cavalry.isAbandoned(animal), kind + " has no master");
			check(!soldier.canAttack(animal) || MobRoles.of(animal) == null || !MobRoles.areEnemies(soldier, animal), kind + " and its master are enemies");
			soldier.discard();
			check(Cavalry.isAbandoned(animal), kind + " does not mind that its master is gone");
			animal.discard();
		}
		// Players from tests that are over still stand about, and a goblin would stop to shoot at them.
		List.copyOf(level.players()).forEach(player -> player.setGameMode(GameType.SPECTATOR));
		// A rider marches on the back of its mount.
		bridge(helper);
		Mob rider = NamedCreatures.spawnSoldier(level, helper.absolutePos(new BlockPos(1, HIGH, 2)), null, 83, "GOBLIN");
		Mob dog = Cavalry.bring(level, rider, 83, Mounts.BEAK_DOG);
		BlockPos far = helper.absolutePos(new BlockPos(28, HIGH, 2));
		March.sendTo(rider, far);
		ServerPlayer[] visitor = new ServerPlayer[1];
		AABB sight = new AABB(helper.absolutePos(new BlockPos(16, HIGH, 4))).inflate(80);
		helper.startSequence()
			.thenWaitUntil(() -> {
				// So do soldiers and townspeople, some of whom load late. If the rider sees one it can't get to, it waits at the edge of the bridge forever.
				level.getEntitiesOfClass(Mob.class, sight, mob -> mob != rider && mob != dog).forEach(Mob::discard);
				helper.assertTrue(dog.blockPosition().closerThan(far, 8) && rider.getVehicle() == dog, "The rider has not arrived, but is at " + rider.position() + ", after " + rider.getTarget() + ", its mount after " + dog.getTarget() + ", removed " + dog.isRemoved());
			})
			.thenExecute(() -> {
				rider.discard();
				check(!Animals.isTrained(dog), "It is trained for whoever comes");
				ServerPlayer player = survivor(helper, 1, 1);
				visitor[0] = player;
				player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, -1, 4));
				player.teleportTo(dog.getX() - 5, dog.getY(), dog.getZ());
			})
			// Without its rider it fights on.
			.thenWaitUntil(() -> helper.assertTrue(visitor[0].getLastHurtByMob() == dog, "It does not fight without its rider: " + dog.getTarget() + ", " + dog.position() + ", removed " + dog.isRemoved() + ", player " + visitor[0].position() + visitor[0].isAlive()))
			.thenExecute(() -> {
				ServerPlayer player = visitor[0];
				BlockPos trap = place(player, helper.absolutePos(new BlockPos(20, HIGH, 6)), new ItemStack(Cages.CAGE));
				player.teleportTo(trap.getX() + 0.5, trap.getY(), trap.getZ() - 1.5);
				Cages.shut(level, trap, dog);
				CageBlockEntity cage = cageAt(level, trap);
				ItemStack beef = hold(player, Items.BEEF, 64);
				for (int i = 0; i < 64 && !Animals.isTrained(cage.wake(level)); i++) {
					Cages.feed(player, cage, beef);
				}
				Mob own = Cages.open(player, cage);
				check(Animals.isOwnedBy(own, player) && !own.canAttack(player) && Animals.speciesOf(own) == Species.BEAK_DOG, "Nobody can win over a beak dog");
				own.discard();
				player.discard();
			}).thenSucceed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void trainersOfAFortressTeachItsAnimals(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		AABB area = new AABB(helper.absolutePos(new BlockPos(3, 1, 3))).inflate(6);
		check(!Keepers.work(level, area, player.getUUID(), 0.5, wanted -> ItemStack.EMPTY).done(), "Work without animals");
		BlockPos pos = place(player, helper.absolutePos(new BlockPos(5, 1, 5)), Cages.with(level, Species.SPIDER, null));
		check(Keepers.work(level, area, player.getUUID(), 0.5, wanted -> ItemStack.EMPTY).words().equals("No meat in the stores"), "They teach without food");
		ItemStack beef = new ItemStack(Items.BEEF, 64);
		for (int i = 0; i < 60 && !Animals.isTrained(cageAt(level, pos).wake(level)); i++) {
			check(Keepers.work(level, area, player.getUUID(), 0.5, wanted -> wanted.test(beef) ? beef.split(1) : ItemStack.EMPTY).done(), "No lesson");
		}
		check(Animals.isOwnedBy(cageAt(level, pos).wake(level), player), "The spider learns nothing");
		check(Keepers.work(level, area, player.getUUID(), 0.5, wanted -> ItemStack.EMPTY).words().equals("The animals are doing well"), "They teach it again and again");
		level.removeBlock(pos, false);
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:husbandry", maxTicks = 100)
	public void animalsFromTheMarketBelongToWhoeverOpensTheCage(GameTestHelper helper) {
		prepare(helper);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = survivor(helper, 1.5, 1.5);
		ItemStack bought = Cages.with(level, Species.ELK_BIRD, Training.of(null, Stage.WELL_TRAINED, false));
		check(bought.has(DataComponents.BLOCK_ENTITY_DATA) && bought.getHoverName().getString().equals("Elk Bird in a Cage"), "They sell " + bought);
		BlockPos pos = place(player, helper.absolutePos(new BlockPos(3, 1, 3)), bought);
		AnimalTalk.act(player, -1, pos, "open");
		Mob own = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(3), mob -> Animals.isOwnedBy(mob, player)).stream().findFirst().orElse(null);
		check(own != null && Animals.trainingOf(own).stage() == Stage.WELL_TRAINED && Animals.follows(own, player), "It belongs to nobody");
		AnimalTalk.act(player, own.getId(), own.blockPosition(), "order.STAY");
		check(Animals.trainingOf(own).order() == Training.Order.STAY, "It does not listen");
		AnimalTalk.act(player, own.getId(), own.blockPosition(), "ride");
		check(player.getVehicle() == own, "It does not carry anyone");
		AnimalTalk.act(player, own.getId(), own.blockPosition(), "free");
		check(Animals.isTrained(own), "It is gone without a question");
		AnimalTalk.act(player, own.getId(), own.blockPosition(), "free.sure");
		check(!Animals.isTrained(own), "It cannot be set free");
		own.discard();
		helper.succeed();
	}
}
