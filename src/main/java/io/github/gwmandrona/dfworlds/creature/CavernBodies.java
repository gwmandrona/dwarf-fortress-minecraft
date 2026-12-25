package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.cavern.CavernBeast;
import io.github.gwmandrona.dfworlds.cavern.CavernPeople;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import java.util.EnumSet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** Which vanilla mobs play the creatures and the peoples of the caverns, and what they do that those do not. */
public final class CavernBodies {
	/** On every nameless creature of the caverns. */
	public static final String BEAST_TAG = "dfworlds.cavern_beast";

	/** Followed by {@link io.github.gwmandrona.dfworlds.cavern.Tribe#key}. */
	public static final String TRIBE_TAG = "dfworlds.tribe.";

	private static final AttachmentType<String> KIND = AttachmentRegistry.createPersistent(CreatureData.id("cavern_beast"), Codec.STRING);

	/** The name of a {@link CavernPeople}. Players' games know it too, because it decides on the skin. */
	public static final AttachmentType<String> PEOPLE = AttachmentRegistry.create(CreatureData.id("cavern_people"),
		builder -> builder.persistent(Codec.STRING).syncWith(ByteBufCodecs.STRING_UTF8, AttachmentSyncPredicate.all()));

	private static final int HOME_RADIUS = 14;
	private static final int POISON_TICKS = 80;

	private record Body(EntityType<? extends Mob> type, double scale, double health, double damage) {
	}

	private CavernBodies() {
	}

	/** Has to come before {@link MobBehavior}, which gives mobs their goals. */
	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && beastOf(mob) instanceof CavernBeast beast) {
				teach(mob, beast);
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (taken > 0 && source.getEntity() instanceof Mob attacker && peopleOf(attacker) instanceof CavernPeople people && people.isPoisonous()) {
				victim.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS), attacker);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && beastOf(mob) == CavernBeast.CAVE_FLOATER && mob.level() instanceof ServerLevel level) {
				burst(level, mob);
			}
		});
	}

	/** Null for anything else. */
	public static CavernBeast beastOf(Mob mob) {
		String name = mob.getAttached(KIND);
		return name == null ? null : CavernBeast.valueOf(name);
	}

	/** Null for anyone else. */
	public static CavernPeople peopleOf(LivingEntity entity) {
		String name = entity.getAttached(PEOPLE);
		return name == null ? null : CavernPeople.valueOf(name);
	}

	/** The key of the tribe this one belongs to, or null. */
	public static String tribeOf(LivingEntity entity) {
		return entity.entityTags().stream().filter(tag -> tag.startsWith(TRIBE_TAG)).map(tag -> tag.substring(TRIBE_TAG.length())).findFirst().orElse(null);
	}

	private static Body bodyOf(CavernBeast beast) {
		return switch (beast) {
			case ELK_BIRD -> new Body(EntityTypes.CHICKEN, 2.6, 24, 0);
			case DRALTHA -> new Body(EntityTypes.CAMEL, 1, 60, 0);
			case GIANT_BAT -> new Body(EntityTypes.BAT, 2.4, 14, 0);
			case GIANT_OLM -> new Body(EntityTypes.AXOLOTL, 2.6, 30, 0);
			case RUTHERER -> new Body(EntityTypes.SNIFFER, 0.8, 50, 0);
			case CAVE_FLOATER -> new Body(EntityTypes.HAPPY_GHAST, 0.3, 10, 0);
			case REACHER -> new Body(EntityTypes.ENDERMAN, 0.95, 0, 0);
			case TROGLODYTE -> new Body(EntityTypes.PIGLIN_BRUTE, 0.85, 16, 3);
			case CREEPER -> new Body(EntityTypes.CREEPER, 1, 0, 0);
			case CAVE_BEAR -> new Body(EntityTypes.POLAR_BEAR, 1, 34, 6);
			case CAVE_CRAWLER -> new Body(EntityTypes.SILVERFISH, 3.4, 26, 4);
			case CAVE_OGRE -> new Body(EntityTypes.PIGLIN_BRUTE, 1.6, 60, 8);
			case GREEN_DEVOURER -> new Body(EntityTypes.SLIME, 1, 0, 0);
			case HUNGRY_HEAD -> new Body(EntityTypes.GHAST, 0.22, 12, 0);
			case GIANT_CAVE_SPIDER -> new Body(EntityTypes.CAVE_SPIDER, 2.6, 60, 5);
			case CAVE_DRAGON -> new Body(EntityTypes.RAVAGER, 1.15, 130, 12);
		};
	}

	/** How wide and high it is, to see if it fits somewhere. */
	public static double[] sizeOf(CavernBeast beast) {
		Body body = bodyOf(beast);
		double larger = beast == CavernBeast.GREEN_DEVOURER ? 4 : 1;
		return new double[] {body.type.getDimensions().width() * body.scale * larger, body.type.getDimensions().height() * body.scale * larger};
	}

	/** Spawns a creature of the caverns, or returns null if Minecraft refuses the spawn. The caller removes it when nobody is near. */
	public static Mob spawnBeast(ServerLevel level, BlockPos pos, CavernBeast beast) {
		Mob mob = createBeast(level, pos, beast);
		return mob != null && level.addFreshEntity(mob) ? mob : null;
	}

	/** Makes one without putting it in the world, or returns null if Minecraft refuses. */
	public static Mob createBeast(ServerLevel level, BlockPos pos, CavernBeast beast) {
		Mob mob = bodyOf(beast).type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob != null) {
			mob.setBaby(false);
			shape(mob, beast);
		}
		return mob;
	}

	/** Makes one of these of a mob that has the body for it. */
	public static void shape(Mob mob, CavernBeast beast) {
		Body body = bodyOf(beast);
		mob.setAttached(KIND, beast.name());
		mob.addTag(BEAST_TAG);
		if (!beast.isCalm() && beast != CavernBeast.CAVE_BEAR && beast != CavernBeast.CREEPER) {
			mob.setAttached(CreatureData.ROLE, Role.BEAST);
		}
		if (body.scale != 1) {
			set(mob, Attributes.SCALE, body.scale);
			// Otherwise it has its old size until its first tick.
			mob.refreshDimensions();
		}
		if (body.health > 0) {
			set(mob, Attributes.MAX_HEALTH, body.health);
			mob.setHealth(mob.getMaxHealth());
		}
		if (body.damage > 0) {
			set(mob, Attributes.ATTACK_DAMAGE, body.damage);
		}
		if (mob instanceof AbstractPiglin brute) {
			brute.setImmuneToZombification(true);
			brute.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		} else if (mob instanceof Slime slime) {
			slime.setSize(3, true);
		}
		if (!beast.title().isEmpty()) {
			mob.setCustomName(Component.literal(beast.title()));
		}
	}

	/**
	 * Spawns one of a tribe, or returns null if Minecraft refuses the spawn. They stay near their fire.
	 *
	 * @param tribe the key of their tribe
	 * @param elder true for the one who leads them
	 */
	public static Mob spawnTribesman(ServerLevel level, BlockPos pos, CavernPeople people, String tribe, boolean elder) {
		boolean shoots = !elder && level.getRandom().nextInt(3) == 0;
		EntityType<? extends Mob> type = shoots ? EntityTypes.PILLAGER : EntityTypes.VINDICATOR;
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		mob.setAttached(CreatureData.ROLE, Role.TRIBESMAN);
		mob.setAttached(PEOPLE, people.name());
		mob.addTag(TRIBE_TAG + tribe);
		set(mob, Attributes.SCALE, people.height() * (elder ? 1.1 : 1));
		set(mob, Attributes.MAX_HEALTH, people.health() * (elder ? 1.5 : 1));
		set(mob, Attributes.ATTACK_DAMAGE, 4);
		mob.setHealth(mob.getMaxHealth());
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			mob.setItemSlot(slot, ItemStack.EMPTY);
		}
		mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shoots ? Items.CROSSBOW : elder ? Items.COPPER_SPEAR : Items.STONE_SPEAR));
		mob.setCustomName(Component.literal(people.singular() + (elder ? " Elder" : "")));
		mob.setPersistenceRequired();
		return level.addFreshEntity(mob) ? mob : null;
	}

	/** Keeps someone around their camp's fire. Not saved, so call it each time they load. */
	public static void settle(Mob tribesman, BlockPos fire) {
		tribesman.setHomeTo(fire, HOME_RADIUS);
	}

	/** Their daily life, besides what their bodies already do. */
	static void addTribeGoals(PathfinderMob mob) {
		((MobAccessor) mob).dfworlds$goals().addGoal(5, new MoveTowardsRestrictionGoal(mob, 0.6));
		((MobAccessor) mob).dfworlds$targets().addGoal(3, new NearestAttackableTargetGoal<>(mob, Mob.class, 10, true, false,
			(target, level) -> target instanceof Mob beast && harms(beast, mob)));
	}

	/** True for a creature that is after the tribe, or after one of its friends. */
	private static boolean harms(Mob beast, Mob tribesman) {
		LivingEntity prey = beast.getTarget();
		String tribe = tribeOf(tribesman);
		return prey != null && tribe != null && tribeOf(beast) == null
			&& (tribe.equals(tribeOf(prey)) || prey instanceof ServerPlayer player && TribeLaw.isFriend(player, tribe));
	}

	private static void teach(Mob mob, CavernBeast beast) {
		MobAccessor access = (MobAccessor) mob;
		if (beast == CavernBeast.CAVE_CRAWLER) {
			// It is far too big to hide in a stone, or to call others out of one.
			access.dfworlds$goals().removeAllGoals(goal -> goal.getClass().getName().contains("Silverfish"));
			access.dfworlds$goals().addGoal(5, new WaterAvoidingRandomStrollGoal((PathfinderMob) mob, 1));
		} else if (beast == CavernBeast.HUNGRY_HEAD) {
			access.dfworlds$goals().removeAllGoals(goal -> goal.getClass().getName().contains("Fireball"));
			access.dfworlds$goals().addGoal(1, new BiteFromAirGoal(mob));
			access.dfworlds$targets().removeAllGoals(goal -> true);
			access.dfworlds$targets().addGoal(1, new NearestAttackableTargetGoal<>(mob, Player.class, true));
			mob.setSilent(true);
		} else if (beast == CavernBeast.GIANT_CAVE_SPIDER) {
			access.dfworlds$goals().addGoal(2, new ThrowWebGoal(mob));
		}
	}

	private static void burst(ServerLevel level, Mob floater) {
		AreaEffectCloud cloud = new AreaEffectCloud(level, floater.getX(), floater.getY(), floater.getZ());
		cloud.setRadius(2.5F);
		cloud.setDuration(100);
		cloud.setWaitTime(5);
		cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 100));
		level.addFreshEntity(cloud);
	}

	private static void set(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	/** Flies straight at its prey, bites, and drops back. */
	private static final class BiteFromAirGoal extends Goal {
		private static final double SPEED = 0.075;
		private static final float BITE = 4;
		private static final int REST = 25;

		private final Mob mob;
		private int rest;

		private BiteFromAirGoal(Mob mob) {
			this.mob = mob;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return mob.getTarget() != null && mob.getTarget().isAlive();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			LivingEntity prey = mob.getTarget();
			if (prey == null) {
				return;
			}
			Vec3 way = prey.getEyePosition().subtract(mob.getBoundingBox().getCenter());
			mob.lookAt(prey, 30, 30);
			mob.getLookControl().setLookAt(prey);
			if (rest > 0) {
				rest--;
				mob.setDeltaMovement(mob.getDeltaMovement().scale(0.9).add(way.normalize().scale(-SPEED / 3)).add(0, 0.006, 0));
				return;
			}
			mob.setDeltaMovement(mob.getDeltaMovement().scale(0.85).add(way.normalize().scale(SPEED)));
			if (mob.getBoundingBox().inflate(0.35).intersects(prey.getBoundingBox()) && mob.level() instanceof ServerLevel level) {
				prey.hurtServer(level, level.damageSources().mobAttack(mob), BITE);
				level.playSound(null, mob.blockPosition(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.HOSTILE, 0.7F, 1.4F);
				rest = REST;
			}
		}
	}

	/** Webs its prey from a distance, and leaves the web behind. */
	private static final class ThrowWebGoal extends Goal {
		private static final double NEAREST = 3;
		private static final double FARTHEST = 14;
		private static final int REST = 140;

		private final Mob mob;
		private long next;

		private ThrowWebGoal(Mob mob) {
			this.mob = mob;
		}

		@Override
		public boolean canUse() {
			LivingEntity prey = mob.getTarget();
			return prey != null && prey.isAlive() && mob.level().getGameTime() >= next && mob.distanceTo(prey) >= NEAREST && mob.distanceTo(prey) <= FARTHEST
				&& mob.hasLineOfSight(prey);
		}

		@Override
		public boolean canContinueToUse() {
			return false;
		}

		@Override
		public void start() {
			next = mob.level().getGameTime() + REST;
			LivingEntity prey = mob.getTarget();
			if (!(mob.level() instanceof ServerLevel level) || prey == null) {
				return;
			}
			level.playSound(null, mob.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.5F, 0.5F);
			prey.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), mob);
			BlockPos at = prey.blockPosition();
			if (level.getGameRules().get(GameRules.MOB_GRIEFING) && level.isEmptyBlock(at)) {
				level.setBlockAndUpdate(at, Blocks.COBWEB.defaultBlockState());
			}
		}
	}
}
