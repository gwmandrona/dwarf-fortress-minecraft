package io.github.gwmandrona.dfworlds.husbandry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.cavern.CavernBeast;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What wild animals have learned from people. The rules are in {@link Training}. */
public final class Animals {
	private static final Codec<Training> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		UUIDUtil.STRING_CODEC.optionalFieldOf("owner").forGetter(training -> Optional.ofNullable(training.owner())),
		Codec.STRING.xmap(Stage::valueOf, Stage::name).fieldOf("stage").forGetter(Training::stage),
		Codec.INT.optionalFieldOf("idle", 0).forGetter(Training::idle),
		Codec.INT.optionalFieldOf("rest", 0).forGetter(Training::rest),
		Codec.BOOL.optionalFieldOf("war", false).forGetter(Training::war),
		Codec.BOOL.optionalFieldOf("drilled", false).forGetter(Training::drilled),
		Codec.STRING.xmap(Training.Order::valueOf, Training.Order::name).optionalFieldOf("order", Training.Order.STAY).forGetter(Training::order)
	).apply(instance, (owner, stage, idle, rest, war, drilled, order) -> new Training(owner.orElse(null), stage, idle, rest, war, drilled, order)));

	private static final AttachmentType<Training> TRAINING = AttachmentRegistry.createPersistent(id("training"), CODEC);
	/** Where it was told to roam. */
	private static final AttachmentType<BlockPos> RANGE = AttachmentRegistry.createPersistent(id("animal_range"), BlockPos.CODEC);
	/** The name of a {@link Species}, for one that its body does not tell. */
	private static final AttachmentType<String> BREED = AttachmentRegistry.createPersistent(id("breed"), Codec.STRING);
	/** How fast it carries a rider. Players' games know it too, because they are the ones that steer. */
	private static final AttachmentType<Float> PACE = AttachmentRegistry.create(id("pace"),
		builder -> builder.persistent(Codec.FLOAT).syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all()));

	private static final Identifier WAR = id("war_training");
	private static final double WAR_DAMAGE = 0.5;
	private static final double WAR_HEALTH = 0.3;
	private static final int ROAMING = 12;
	private static final float MEAL = 6;
	private static final int GOOD_LESSON = 200;
	private static final int BAD_LESSON = 80;
	/** On every animal of the hunt that a tribe asked for. */
	private static final String HUNTED = "dfworlds.terror.";

	/** Those that are loaded. */
	private static final Set<Mob> TRAINED = Collections.newSetFromMap(new WeakHashMap<>());

	private Animals() {
	}

	/** Loads the class, which registers everything above. */
	static void init() {
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	/** Null for anything that cannot be trained, and for those that belong to someone's army or story. */
	public static Species speciesOf(Entity entity) {
		if (!(entity instanceof Mob mob) || mob.entityTags().stream().anyMatch(tag -> tag.startsWith(HUNTED))) {
			return null;
		}
		String breed = mob.getAttached(BREED);
		if (breed != null) {
			return Species.valueOf(breed);
		}
		CavernBeast beast = CavernBodies.beastOf(mob);
		if (beast != null) {
			return Species.of(beast);
		}
		if (MobRoles.isAssigned(mob) || mob.entityTags().stream().anyMatch(tag -> tag.startsWith("dfworlds."))) {
			return null;
		}
		EntityType<?> type = mob.getType();
		return type == EntityTypes.POLAR_BEAR ? Species.BEAR : type == EntityTypes.PANDA ? Species.PANDA : type == EntityTypes.SPIDER ? Species.SPIDER : null;
	}

	/** Makes one that is not in the world yet. Null if Minecraft refuses. */
	public static Mob create(ServerLevel level, BlockPos pos, Species species) {
		return switch (species) {
			case ELK_BIRD -> CavernBodies.createBeast(level, pos, CavernBeast.ELK_BIRD);
			case DRALTHA -> CavernBodies.createBeast(level, pos, CavernBeast.DRALTHA);
			case GIANT_OLM -> CavernBodies.createBeast(level, pos, CavernBeast.GIANT_OLM);
			case RUTHERER -> CavernBodies.createBeast(level, pos, CavernBeast.RUTHERER);
			case CAVE_BEAR -> CavernBodies.createBeast(level, pos, CavernBeast.CAVE_BEAR);
			case CAVE_CRAWLER -> CavernBodies.createBeast(level, pos, CavernBeast.CAVE_CRAWLER);
			case GIANT_CAVE_SPIDER -> CavernBodies.createBeast(level, pos, CavernBeast.GIANT_CAVE_SPIDER);
			case CAVE_DRAGON -> CavernBodies.createBeast(level, pos, CavernBeast.CAVE_DRAGON);
			case PANDA -> adult(EntityTypes.PANDA.create(level, null, pos, EntitySpawnReason.EVENT, false, false));
			case BEAR -> adult(EntityTypes.POLAR_BEAR.create(level, null, pos, EntitySpawnReason.EVENT, false, false));
			case SPIDER -> riderless(EntityTypes.SPIDER.create(level, null, pos, EntitySpawnReason.EVENT, false, false));
			case BEAK_DOG -> beakDog(level, pos);
		};
	}

	/** One spider in a hundred comes with a skeleton on its back, and would follow nobody. */
	private static Mob riderless(Mob mob) {
		if (mob != null) {
			List.copyOf(mob.getPassengers()).forEach(Entity::discard);
			mob.ejectPassengers();
		}
		return mob;
	}

	private static Mob adult(Mob mob) {
		if (mob != null) {
			mob.setBaby(false);
		}
		return mob;
	}

	private static Mob beakDog(ServerLevel level, BlockPos pos) {
		Mob dog = adult(EntityTypes.WOLF.create(level, null, pos, EntitySpawnReason.EVENT, false, false));
		if (dog != null) {
			dog.setAttached(BREED, Species.BEAK_DOG.name());
			MobRoles.serveGoblins(dog);
			base(dog, Attributes.SCALE, 1.7);
			base(dog, Attributes.MAX_HEALTH, 26);
			base(dog, Attributes.ATTACK_DAMAGE, 5);
			dog.refreshDimensions();
			dog.setHealth(dog.getMaxHealth());
			dog.setCustomName(Component.literal(Species.BEAK_DOG.title()));
		}
		return dog;
	}

	static void base(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	/** Null for a wild one. */
	public static Training trainingOf(Entity entity) {
		return entity.getAttached(TRAINING);
	}

	public static boolean isTrained(Entity entity) {
		return entity.hasAttached(TRAINING);
	}

	public static boolean isOwnedBy(Entity entity, ServerPlayer player) {
		Training training = trainingOf(entity);
		return training != null && player.getUUID().equals(training.owner());
	}

	/** True if it goes wherever this player goes. */
	public static boolean follows(Mob mob, ServerPlayer player) {
		return isOwnedBy(mob, player) && !isHound(mob) && trainingOf(mob).order() == Training.Order.FOLLOW;
	}

	/** True for a wolf that is someone's own in the way Minecraft has it. It can learn to fight better, and needs nothing else from us. */
	static boolean isHound(Entity entity) {
		return entity instanceof Wolf wolf && wolf.isTame() && speciesOf(wolf) == null;
	}

	static boolean canFight(Mob mob) {
		Species species = speciesOf(mob);
		return species == null ? isHound(mob) : species.fights();
	}

	/** Null while they are not in the same world, or if it has none. */
	static ServerPlayer ownerOf(Mob mob) {
		Training training = trainingOf(mob);
		return training == null || training.owner() == null || !(mob.level() instanceof ServerLevel level) ? null
			: level.getPlayerByUUID(training.owner()) instanceof ServerPlayer owner && owner.isAlive() ? owner : null;
	}

	static List<Mob> trained() {
		TRAINED.removeIf(mob -> mob.isRemoved() || !isTrained(mob));
		return List.copyOf(TRAINED);
	}

	/** Changes what it knows. Null makes it wild again. */
	public static void set(Mob mob, Training training) {
		Training before = trainingOf(mob);
		if (training == null) {
			mob.removeAttached(TRAINING);
			mob.removeAttached(RANGE);
			mob.removeAttached(PACE);
			mob.clearHome();
			mob.ejectPassengers();
			harden(mob, false);
			if (mob instanceof Animal animal) {
				Wildlife.setWild(animal, true);
			}
			TRAINED.remove(mob);
			return;
		}
		mob.setAttached(TRAINING, training);
		mob.setPersistenceRequired();
		Species species = speciesOf(mob);
		boolean carries = species != null && species.isRidden() && training.stage().obeys();
		if (carries != mob.hasAttached(PACE)) {
			if (carries) {
				mob.setAttached(PACE, (float) species.pace());
			} else {
				mob.removeAttached(PACE);
				mob.ejectPassengers();
			}
		}
		if (before == null || before.war() != training.war()) {
			harden(mob, training.war());
		}
		if (before == null || before.order() != training.order()) {
			obey(mob, training.order());
		}
		if (before == null) {
			mob.setTarget(null);
			if (mob instanceof Animal animal) {
				Wildlife.setWild(animal, false);
			}
			if (mob.level() instanceof ServerLevel level && level.getEntity(mob.getUUID()) == mob) {
				loaded(mob);
			}
		}
	}

	private static void obey(Mob mob, Training.Order order) {
		mob.getNavigation().stop();
		if (mob instanceof Wolf wolf && isHound(wolf)) {
			wolf.setOrderedToSit(order == Training.Order.STAY);
			return;
		}
		if (order == Training.Order.ROAM) {
			mob.setAttached(RANGE, mob.blockPosition());
			mob.setHomeTo(mob.blockPosition(), ROAMING);
		} else {
			mob.removeAttached(RANGE);
			mob.clearHome();
		}
	}

	/** Call when it comes into the world. */
	static void loaded(Mob mob) {
		if (!isTrained(mob)) {
			return;
		}
		TRAINED.add(mob);
		BlockPos range = mob.getAttached(RANGE);
		if (range != null) {
			mob.setHomeTo(range, ROAMING);
		}
		if (mob instanceof PathfinderMob walker && !isHound(mob)) {
			Obedience.addGoals(walker);
		}
	}

	private static void harden(Mob mob, boolean war) {
		float share = mob.getHealth() / mob.getMaxHealth();
		change(mob, Attributes.ATTACK_DAMAGE, war ? WAR_DAMAGE : 0);
		change(mob, Attributes.MAX_HEALTH, war ? WAR_HEALTH : 0);
		mob.setHealth(mob.getMaxHealth() * share);
	}

	private static void change(Mob mob, Holder<Attribute> attribute, double amount) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(WAR);
			if (amount > 0) {
				instance.addPermanentModifier(new AttributeModifier(WAR, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			}
		}
	}

	/** Its speed under a rider, or 0 if it carries none. The same on the server and in a player's game. */
	public static float paceOf(Entity entity) {
		return entity.getAttachedOrElse(PACE, 0F);
	}

	// --- Lessons -----------------------------------------------------------------------------------------------------

	private static TagKey<Item> food(Species.Diet diet) {
		return TagKey.create(Registries.ITEM, id("animal_food/" + diet.name().toLowerCase(Locale.ROOT)));
	}

	static Species.Diet dietOf(Mob mob) {
		Species species = speciesOf(mob);
		return species == null ? Species.Diet.MEAT : species.diet();
	}

	public static boolean eats(Mob mob, ItemStack stack) {
		return stack.is(food(dietOf(mob)));
	}

	/** One lesson, whoever gives it. Gives true if it went well. */
	static boolean teach(Mob mob, UUID owner, double skill) {
		Training before = trainingOf(mob);
		Species species = speciesOf(mob);
		Species.Temper temper = species == null ? Species.Temper.GENTLE : species.temper();
		boolean young = mob.isBaby();
		if (mob.getRandom().nextDouble() < Training.chance(temper, before, skill)) {
			set(mob, before == null ? Training.begin(owner, young) : before.learned(young));
			return true;
		}
		if (before != null) {
			set(mob, before.refused());
		}
		return false;
	}

	/**
	 * A player holds out something that it eats.
	 *
	 * @param caged where its cage is, or null if it stands free
	 * @return false if there is nothing to be done with the food, so that Minecraft can go on with it
	 */
	static boolean feed(ServerPlayer player, Mob mob, ItemStack food, BlockPos caged) {
		Training training = trainingOf(mob);
		String name = nameOf(mob);
		if (training != null && training.owner() != null && !training.owner().equals(player.getUUID())) {
			player.sendOverlayMessage(Component.literal("It only listens to someone else."));
			return true;
		}
		if (training == null && isHound(mob)) {
			return false;
		}
		if (training != null && mob.getHealth() < mob.getMaxHealth() && (!training.isReady() || mob.getHealth() < mob.getMaxHealth() / 2)) {
			mob.heal(MEAL);
			food.consume(1, player);
			show(mob, caged, true);
			return true;
		}
		if (training != null && (!training.isReady() || !training.needsLessons())) {
			if (training.stage().obeys() && mob instanceof Animal animal && animal.isFood(food)) {
				// So that they can have young.
				return false;
			}
			player.sendOverlayMessage(Component.literal(training.isReady() ? "There is nothing left to teach it." : name + " needs a rest before the next lesson."));
			return true;
		}
		Species species = speciesOf(mob);
		if (training == null && caged == null && species.temper() != Species.Temper.GENTLE && !mob.isBaby()) {
			player.sendOverlayMessage(Component.literal("It is too wild to teach. Catch it in a cage trap first."));
			return true;
		}
		if (training == null && caged == null && mob.getLastHurtByPlayer() == player) {
			player.sendOverlayMessage(Component.literal("It does not trust you."));
			return true;
		}
		food.consume(1, player);
		boolean drilled = training != null && training.drilled();
		boolean went = teach(mob, player.getUUID(), PlayerSkills.of(player).bonus(Skill.ANIMAL_TRAINER));
		if (went) {
			Progress.did(player, Milestone.TAUGHT_ANIMAL);
		}
		if (EverydaySkills.learns(player)) {
			PlayerSkills.practice(player, Skill.ANIMAL_TRAINER, went ? GOOD_LESSON : BAD_LESSON);
		}
		show(mob, caged, went);
		player.sendSystemMessage(Component.literal(went ? name + (drilled ? " is ready for war." : ": " + trainingOf(mob).stage().title() + ".")
			: training == null ? "It takes the food, but not from your hand. Try again." : name + " does not follow the lesson. It can try again later."));
		if (!went && training != null && caged == null && training.stage() == Stage.SEMI_WILD && species != null && species.temper() != Species.Temper.GENTLE
				&& mob.level() instanceof ServerLevel level && mob.getRandom().nextInt(3) == 0) {
			player.hurtServer(level, level.damageSources().mobAttack(mob), 3);
		}
		return true;
	}

	private static void show(Mob mob, BlockPos caged, boolean pleased) {
		if (!(mob.level() instanceof ServerLevel level)) {
			return;
		}
		double x = caged == null ? mob.getX() : caged.getX() + 0.5, y = caged == null ? mob.getY(0.8) : caged.getY() + 0.8, z = caged == null ? mob.getZ() : caged.getZ() + 0.5;
		double spread = caged == null ? mob.getBbWidth() / 2 : 0.4;
		level.sendParticles(pleased ? ParticleTypes.HEART : ParticleTypes.SMOKE, x, y, z, 6, spread, 0.3, spread, 0.02);
		level.playSound(null, x, y, z, SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.8F, 0.9F);
	}

	/** Such as "Blind Cave Bear", or the name it was given. */
	public static String nameOf(Mob mob) {
		Species species = speciesOf(mob);
		return mob.hasCustomName() || species == null ? mob.getName().getString() : species.title();
	}

	/** Such as "a Bear" or "an Elk Bird". */
	static String withArticle(String name) {
		return ("AEIOU".indexOf(name.charAt(0)) >= 0 ? "an " : "a ") + name;
	}

	/** A young one was born to two animals. */
	public static void born(Animal parent, Animal partner, Mob young) {
		CavernBeast beast = CavernBodies.beastOf(parent);
		if (beast != null) {
			CavernBodies.shape(young, beast);
		}
		Training training = trainingOf(parent);
		if (training == null) {
			training = trainingOf(partner);
		}
		if (training != null && speciesOf(young) != null) {
			// It grew up among people, but still has to learn.
			set(young, new Training(training.owner(), Stage.SEMI_WILD, 0, 0, false, false, Training.Order.ROAM));
		}
	}

	/** A stack with a name of its own is kept for something. */
	static boolean isFeed(Mob mob, ItemStack stack) {
		return eats(mob, stack) && !stack.has(DataComponents.CUSTOM_NAME);
	}
}
