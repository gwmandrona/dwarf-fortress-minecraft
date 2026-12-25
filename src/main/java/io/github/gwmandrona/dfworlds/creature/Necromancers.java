package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Players who have learned the secrets of life and death. They call the dead with bones, do not starve, and the dead
 * leave them alone, as in Dwarf Fortress. Everyone who sees it is horrified.
 */
public final class Necromancers {
	private static final AttachmentType<Boolean> LEARNED =
		AttachmentRegistry.create(CreatureData.id("necromancer"), builder -> builder.persistent(Codec.BOOL).copyOnDeath());
	/** On the risen: the player who called them. */
	private static final AttachmentType<UUID> MASTER =
		AttachmentRegistry.createPersistent(CreatureData.id("risen_master"), UUIDUtil.CODEC);
	private static final AttachmentType<Boolean> WAITING =
		AttachmentRegistry.createPersistent(CreatureData.id("servant_waits"), Codec.BOOL);

	static final int MOST_SERVANTS = 6;
	/** What it takes to raise a skeleton where nobody has died. */
	static final int BONES = 8;
	/** How far from the bone someone may have fallen. */
	private static final double GRAVE_RANGE = 10;
	private static final int REMEMBERED_TICKS = 6000;
	private static final int MOST_FALLEN = 64;
	private static final int COOLDOWN_TICKS = 100;
	/** Enough to go on, but not enough to heal. */
	private static final int FOOD = 17;
	private static final double GUARD_RANGE = 16;
	private static final int RECENT_TICKS = 200;
	/** Within this distance everyone can tell whom the dead follow. */
	private static final double BESIDE = 12;
	/** The same people do not count the same deed twice. */
	private static final int SAME_DEED_TICKS = 600;
	private static final int SEEN_WITH_THEM_TICKS = 6000;
	private static final AttachmentType<Long> LAST_SEEN =
		AttachmentRegistry.create(CreatureData.id("seen_with_the_dead"), builder -> builder.persistent(Codec.LONG).copyOnDeath());

	private record Fallen(ServerLevel level, BlockPos pos, EntityType<? extends Mob> body, String name, double height, long diedAt) {
	}

	/** Bodies that could still get up, the latest last. Not saved. */
	private static final List<Fallen> FALLEN = new ArrayList<>();

	/** People saw a player with the dead. Called after it has changed what their civilizations think. */
	@FunctionalInterface
	public interface Seen {
		void seen(ServerPlayer player, List<Mob> witnesses);
	}

	public static final Event<Seen> SEEN = EventFactory.createArrayBacked(Seen.class, listeners -> (player, witnesses) -> {
		for (Seen listener : listeners) {
			listener.seen(player, witnesses);
		}
	});

	private Necromancers() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (victim.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level) && Necromancy.isPerson(victim)) {
				String name = victim instanceof Player || victim.hasCustomName() ? victim.getName().getString() : "";
				FALLEN.add(new Fallen(level, victim.blockPosition(), Necromancy.bodyOf(victim), name, victim.getScale(), level.getGameTime()));
				if (FALLEN.size() > MOST_FALLEN) {
					FALLEN.removeFirst();
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> FALLEN.clear());
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer caller) || !caller.getItemInHand(hand).is(Items.BONE) || !isNecromancer(caller) || caller.isSpectator()
					|| !CreatureModule.isDfLevel(caller.level())) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hit.getBlockPos();
			// Grass and snow are part of the ground.
			boolean overgrown = level.getBlockState(pos).canBeReplaced();
			if (!overgrown && (hit.getDirection() != Direction.UP || level.getBlockState(pos).getMenuProvider(level, pos) != null)) {
				return InteractionResult.PASS;
			}
			return call(caller, caller.getItemInHand(hand), overgrown ? pos : pos.above()) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer master) || hand != InteractionHand.MAIN_HAND || !(entity instanceof Mob servant) || !isServantOf(servant, master)) {
				return InteractionResult.PASS;
			}
			ItemStack held = master.getMainHandItem();
			if (held.is(Items.BONE) && !master.isShiftKeyDown() && isNecromancer(master)) {
				// The last one to rise often stands in the way of the next.
				return call(master, held, servant.blockPosition()) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
			}
			command(master, servant);
			return InteractionResult.SUCCESS;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().stream().filter(p -> isNecromancer(p) && CreatureModule.isDfLevel(p.level())).forEach(Necromancers::live);
			}
		});
	}

	public static boolean isNecromancer(LivingEntity entity) {
		return entity.getAttachedOrElse(LEARNED, false);
	}

	/** Makes the player a necromancer for good. Returns false if they are one already. */
	public static boolean learn(ServerPlayer player) {
		if (isNecromancer(player)) {
			return false;
		}
		player.setAttached(LEARNED, true);
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1, player.getZ(), 40, 0.5, 0.8, 0.5, 0.03);
		level.playSound(null, player.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.PLAYERS, 1, 0.7F);
		player.sendSystemMessage(Component.literal("You have learned the secrets of life and death.").withStyle(ChatFormatting.DARK_RED));
		player.sendSystemMessage(Component.literal("Use a bone on the ground near someone who fell not long ago, and they will rise and follow you. Without a body, "
			+ "it takes " + BONES + " bones. Hunger will not kill you, and the dead let you pass. If people see it, they will not forgive you."));
		return true;
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(LEARNED);
		player.removeAttached(LAST_SEEN);
		// Nobody is left to tell them what to do.
		player.level().getEntities(EntityTypeTest.forClass(Mob.class), mob -> isServantOf(mob, player)).forEach(servant -> servant.kill(player.level()));
	}

	static ServerPlayer masterOf(LivingEntity servant) {
		UUID master = servant.getAttached(MASTER);
		return master != null && servant.level().getPlayerByUUID(master) instanceof ServerPlayer player && player.isAlive() ? player : null;
	}

	static void setMaster(Entity risen, UUID player) {
		risen.setAttached(MASTER, player);
	}

	/** True for someone a player raised, even while that player is away. */
	static boolean isServant(LivingEntity entity) {
		return entity.hasAttached(MASTER);
	}

	public static boolean isServantOf(LivingEntity entity, ServerPlayer player) {
		return player.getUUID().equals(entity.getAttached(MASTER));
	}

	/** Those who come along when the player travels. */
	public static boolean follows(Mob mob, ServerPlayer player) {
		return isServantOf(mob, player) && !isWaiting(mob);
	}

	private static boolean isWaiting(LivingEntity servant) {
		return servant.getAttachedOrElse(WAITING, false);
	}

	// --- Calling the dead ---

	private static boolean call(ServerPlayer player, ItemStack bones, BlockPos pos) {
		if (player.getCooldowns().isOnCooldown(bones)) {
			return false;
		}
		ServerLevel level = player.level();
		if (servantsOf(player, 64).size() >= MOST_SERVANTS) {
			player.sendOverlayMessage(Component.literal("You cannot hold more of them. Sneak and use one to let it rest."));
			return false;
		}
		long now = level.getGameTime();
		FALLEN.removeIf(f -> f.level() == level && now - f.diedAt() > REMEMBERED_TICKS);
		Fallen fallen = FALLEN.stream().filter(f -> f.level() == level && f.pos().closerThan(pos, GRAVE_RANGE))
			.min(Comparator.comparingDouble(f -> f.pos().distSqr(pos))).orElse(null);
		int cost = fallen == null ? BONES : 1;
		if (bones.getCount() < cost && !player.hasInfiniteMaterials()) {
			player.sendOverlayMessage(Component.literal("Nobody has died here lately. It takes " + BONES + " bones to make someone."));
			return false;
		}
		if (raise(player, fallen, fallen == null ? pos : fallen.pos()) == null) {
			return false;
		}
		FALLEN.remove(fallen);
		player.getCooldowns().addCooldown(bones, COOLDOWN_TICKS);
		bones.consume(cost, player);
		beSeen(player, SAME_DEED_TICKS);
		return true;
	}

	private static Mob raise(ServerPlayer player, Fallen fallen, BlockPos pos) {
		ServerLevel level = player.level();
		Mob risen = Necromancy.rise(level, pos, fallen == null ? EntityTypes.SKELETON : fallen.body(), fallen == null ? "" : fallen.name(),
			fallen == null ? 1 : fallen.height(), mob -> {
				setMaster(mob, player.getUUID());
				mob.setPersistenceRequired();
			});
		if (risen != null) {
			level.sendParticles(ParticleTypes.SOUL, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 20, 0.4, 0.4, 0.4, 0.02);
			level.playSound(null, pos, SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1, 0.8F);
		}
		return risen;
	}

	private static List<Mob> servantsOf(ServerPlayer player, double range) {
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range), mob -> mob.isAlive() && isServantOf(mob, player));
	}

	/** Using a servant makes it wait or come along. Sneaking lets it rest for good. */
	private static void command(ServerPlayer master, Mob servant) {
		if (master.isShiftKeyDown()) {
			ServerLevel level = master.level();
			level.sendParticles(ParticleTypes.SOUL, servant.getX(), servant.getY() + 1, servant.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
			level.playSound(null, servant.blockPosition(), SoundEvents.SKELETON_DEATH, SoundSource.PLAYERS, 1, 0.8F);
			servant.spawnAtLocation(level, new ItemStack(Items.BONE));
			servant.discard();
			master.sendOverlayMessage(Component.literal("It lies down, and is dead again."));
			return;
		}
		boolean waits = !isWaiting(servant);
		servant.setAttached(WAITING, waits);
		servant.getNavigation().stop();
		master.sendOverlayMessage(Component.literal(waits ? "It stands still, and waits." : "It follows you."));
	}

	// --- Being one ---

	private static void live(ServerPlayer player) {
		if (player.getFoodData().getFoodLevel() < FOOD) {
			player.getFoodData().setFoodLevel(FOOD);
		}
		// They do not sleep, so nothing comes for them after days without it.
		player.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
		if (!servantsOf(player, BESIDE).isEmpty()) {
			beSeen(player, SEEN_WITH_THEM_TICKS);
		}
	}

	private static void beSeen(ServerPlayer player, int again) {
		long now = player.level().getGameTime();
		Long last = player.getAttached(LAST_SEEN);
		if (player.isCreative() || player.isSpectator() || last != null && now >= last && now - last < again) {
			return;
		}
		List<Mob> witnesses = Crime.sawNecromancy(player);
		if (!witnesses.isEmpty()) {
			player.setAttached(LAST_SEEN, now);
			SEEN.invoker().seen(player, witnesses);
		}
	}

	// --- Whom the dead fight ---

	/** True if one of the dead leaves this target alone: necromancers always, and everyone their own master has no quarrel with. */
	public static boolean spares(LivingEntity dead, LivingEntity target) {
		if (!isServant(dead)) {
			return MobRoles.of(dead) == Role.UNDEAD && (isNecromancer(target) || isServant(target) && !isServantsFoe(target, dead));
		}
		return isNecromancer(target) || !shouldFight(dead, target);
	}

	private static boolean isServantsFoe(LivingEntity servant, LivingEntity other) {
		return servant instanceof Mob mob && mob.getTarget() == other;
	}

	private static boolean shouldFight(LivingEntity servant, LivingEntity target) {
		ServerPlayer master = masterOf(servant);
		if (target instanceof Creeper || target instanceof Player && target == master || isServant(target)
				|| master != null && (Companions.isCompanionOf(target, master) || target instanceof TamableAnimal pet && pet.isOwnedBy(master))) {
			return false;
		}
		if (target instanceof Mob mob && (mob.getTarget() == servant || master != null && mob.getTarget() == master)) {
			return true;
		}
		if (master != null && (master.getLastHurtByMob() == target
				|| master.getLastHurtMob() == target && master.tickCount - master.getLastHurtMobTimestamp() < RECENT_TICKS)) {
			return true;
		}
		Role role = MobRoles.of(target);
		return switch (role) {
			case GOBLIN, BANDIT, TROLL, BEAST, KOBOLD -> true;
			// The dead have nothing against each other, and wolves have to start it.
			case null -> target instanceof Enemy;
			default -> false;
		};
	}

	/** On top of what their bodies do by themselves. */
	static void addGoals(PathfinderMob servant, GoalSelector goals, GoalSelector targets) {
		goals.addGoal(3, new FollowLeaderGoal(servant, () -> isWaiting(servant) || servant.getTarget() != null ? null : masterOf(servant), 1, 1.3));
		targets.addGoal(1, new NearestAttackableTargetGoal<>(servant, LivingEntity.class, 5, true, false,
				(target, level) -> target != servant && isInReach(servant, target) && !spares(servant, target)) {
			@Override
			public boolean canContinueToUse() {
				return servant.getTarget() != null && isInReach(servant, servant.getTarget()) && !spares(servant, servant.getTarget()) && super.canContinueToUse();
			}
		});
	}

	private static boolean isInReach(LivingEntity servant, Entity target) {
		ServerPlayer master = masterOf(servant);
		return (master == null || isWaiting(servant) ? servant : master).distanceTo(target) < GUARD_RANGE;
	}
}
