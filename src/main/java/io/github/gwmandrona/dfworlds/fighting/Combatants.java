package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Soldiers;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.Vec3;

/** How everybody who fights is doing at the moment: their focus, what they are open to, and what their stance does. Nothing of it is saved. */
public final class Combatants {
	/** Focus for a full blow, a hit from afar, and a blocked blow. */
	private static final float BLOW = 0.34F, SHOT = 0.34F, BLOCK = 0.34F;
	/** Everybody has collected themselves this far when a fight begins. */
	private static final float CALM = 1;
	/** Focus that comes back in a tick below {@link #CALM}, and that is lost above it once a fight is over. */
	private static final float RETURNS = 1 / 200F, FADES = 1 / 100F;
	private static final int FIGHT = 200;
	/** How much more it hurts while somebody is wide open. */
	private static final float OPEN = 1.35F;
	private static final int ANSWER = 60;
	private static final double NEAR = 6;
	/** Great beasts shake things off. */
	private static final int GREAT = 80;
	private static final float THORNS = 3;

	/** Times are game times in ticks. */
	static final class State {
		float focus = CALM;
		long lastFight = -FIGHT;
		long openUntil, staggeredUntil, weakUntil, sunderedUntil, hiddenUntil, evadingUntil, answerUntil;
		float weakness = 1;
		LivingEntity last;
		Vec3 stood = Vec3.ZERO;
		int still;
		boolean moving;
		/** What the player's game was told last. */
		float told = -1;
		boolean untold = true;
	}

	private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

	private Combatants() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(Combatants::allows);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(Combatants::afterDamage);
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(Combatants::tick));
	}

	static State of(LivingEntity entity) {
		return STATES.computeIfAbsent(entity, e -> new State());
	}

	private static long now(LivingEntity entity) {
		return entity.level().getGameTime();
	}

	// --- Focus -------------------------------------------------------------------------------------------------------------

	public static float focus(ServerPlayer player) {
		return of(player).focus;
	}

	/** True if there was enough of it. Creative players need none. */
	static boolean spend(ServerPlayer player, int cost) {
		State state = of(player);
		if (player.isCreative()) {
			return true;
		}
		if (state.focus < cost - 0.01F) {
			return false;
		}
		state.focus -= cost;
		state.lastFight = now(player);
		return true;
	}

	/** @param weapon what it was earned with */
	static void gain(ServerPlayer player, float amount, Weapon weapon) {
		State state = of(player);
		if (weapon != null) {
			amount *= 1 + 0.02F * Math.min(15, PlayerSkills.of(player).level(weapon.skill()));
			Training training = Fighting.peek(player);
			if (Fighting.schools(player.level()).all().stream().anyMatch(school -> school.weapon() == weapon && training.isTrueTo(school))) {
				amount *= 1.25F;
			}
		}
		state.focus = Math.min(Move.FOCUS, state.focus + amount);
		state.lastFight = now(player);
	}

	private static void tick(ServerPlayer player) {
		State state = of(player);
		Vec3 at = player.position();
		state.moving = at.subtract(state.stood).horizontalDistance() > 0.04;
		state.still = state.moving ? 0 : state.still + 1;
		state.stood = at;
		if (state.focus < CALM) {
			state.focus = Math.min(CALM, state.focus + RETURNS);
		} else if (now(player) - state.lastFight > FIGHT) {
			state.focus = Math.max(CALM, state.focus - FADES);
		}
		FightingPayloads.tell(player, state);
	}

	// --- States ------------------------------------------------------------------------------------------------------------

	/** They cannot strike for a while, and hardly move. */
	static void stagger(LivingEntity victim, int ticks, LivingEntity by) {
		if (victim.getMaxHealth() >= GREAT) {
			ticks /= 4;
		}
		if (victim instanceof Player) {
			ticks = Math.min(ticks, 15);
		}
		State state = of(victim);
		state.staggeredUntil = Math.max(state.staggeredUntil, now(victim) + ticks);
		victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, victim instanceof Player ? 1 : 5, false, false), by);
	}

	public static boolean isStaggered(LivingEntity entity) {
		State state = STATES.get(entity);
		return state != null && state.staggeredUntil > now(entity);
	}

	/** Whoever sees through a move finds a gap. */
	static void open(LivingEntity victim, int ticks, LivingEntity by) {
		stagger(victim, ticks, by);
		of(victim).openUntil = now(victim) + ticks;
		if (victim.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY(0.7), victim.getZ(), 14, 0.3, 0.4, 0.3, 0.2);
		}
	}

	public static boolean isOpen(LivingEntity entity) {
		State state = STATES.get(entity);
		return state != null && state.openUntil > now(entity);
	}

	static void weaken(LivingEntity victim, int ticks, float share) {
		State state = of(victim);
		state.weakUntil = now(victim) + ticks;
		state.weakness = share;
	}

	static boolean isWeak(LivingEntity entity) {
		State state = STATES.get(entity);
		return state != null && state.weakUntil > now(entity);
	}

	static void sunder(LivingEntity victim, int ticks) {
		of(victim).sunderedUntil = now(victim) + ticks;
	}

	/** For mobs: they stagger, or are about to do something else. */
	public static boolean cannotStrike(Mob mob) {
		return isStaggered(mob) || Foes.isWindingUp(mob) || Techniques.isBusy(mob);
	}

	/** A shield met a blow at the right moment. */
	static void parried(LivingEntity victim, LivingEntity attacker) {
		open(attacker, 40, victim);
		if (victim instanceof ServerPlayer player) {
			of(player).answerUntil = now(player) + ANSWER;
			gain(player, 1, Weapon.SHIELD);
		}
	}

	/** True while no enemy can find them. */
	public static boolean isHidden(LivingEntity entity) {
		State state = STATES.get(entity);
		return state != null && state.hiddenUntil > now(entity);
	}

	// --- Friend or foe -------------------------------------------------------------------------------------------------------

	/** Whether a move that strikes everyone around strikes this one, too. */
	static boolean isFoe(LivingEntity fighter, LivingEntity other) {
		if (other == fighter || !other.isAlive() || other.isSpectator() || Surrender.hasSurrendered(other)) {
			return false;
		}
		if (Duels.areDueling(fighter, other)) {
			return true;
		}
		if (fighter instanceof ServerPlayer player) {
			if (!(other instanceof Mob mob) || Companions.isCompanionOf(mob, player) || Necromancers.isServantOf(mob, player) || mob instanceof TamableAnimal pet && pet.isTame()) {
				return false;
			}
			Role role = MobRoles.of(mob);
			return mob.getTarget() == player || player.getLastHurtMob() == mob || mob instanceof Enemy && role != Role.CITIZEN && !((role == Role.SOLDIER || role == Role.WAR_ANIMAL) && Soldiers.spares(mob, player));
		}
		return fighter instanceof Mob mob && (mob.getTarget() == other || MobRoles.areEnemies(mob, other) || other instanceof ServerPlayer player && !player.isCreative() && mob.getTarget() instanceof ServerPlayer);
	}

	// --- Damage --------------------------------------------------------------------------------------------------------------

	/** Called before armor and shields. */
	public static float damageTo(LivingEntity victim, DamageSource source, float damage) {
		if (damage <= 0 || Float.isInfinite(damage) || !(victim.level() instanceof ServerLevel) || !(source.getEntity() instanceof LivingEntity attacker) || attacker == victim) {
			return damage;
		}
		boolean shot = source.getDirectEntity() instanceof AbstractArrow;
		if (!shot && !Blows.isBlow(source)) {
			return damage;
		}
		long now = now(victim);
		State theirs = STATES.get(victim), ours = STATES.get(attacker);
		if (attacker instanceof ServerPlayer player) {
			damage *= (float) stanceOf(player, shot, victim);
		}
		if (ours != null && ours.weakUntil > now) {
			damage *= ours.weakness;
		}
		if (theirs != null) {
			if (theirs.openUntil > now) {
				damage *= OPEN;
			}
			if (theirs.sunderedUntil > now) {
				damage *= (float) Blows.pierce(victim, damage, 0.5);
			}
		}
		if (victim instanceof ServerPlayer player) {
			Stance stance = Fighting.peek(player).choice(weaponInHand(player)).stance();
			damage *= stance == null ? 1 : (float) stance.harm(of(player).still / 20.0);
		}
		return damage;
	}

	/** For things that no style is for, the same as nothing learned. */
	private static Weapon weaponInHand(ServerPlayer player) {
		return Fighting.weaponOf(player.getMainHandItem());
	}

	private static double stanceOf(ServerPlayer player, boolean shot, LivingEntity victim) {
		Weapon weapon = weaponInHand(player);
		Training training = Fighting.peek(player);
		double factor = holdsShield(player) && training.choice(Weapon.SHIELD).stance() == Stance.BULWARK ? Stance.BULWARK.damage(null) : 1;
		Stance stance = weapon == null || weapon.isRanged() != shot ? null : training.choice(weapon).stance();
		if (stance == null) {
			return factor;
		}
		State state = of(player);
		int near = stance != Stance.DUELIST ? 1 : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(NEAR), other -> other != victim && isFoe(player, other)).size() + 1;
		return factor * stance.damage(new Stance.Moment(state.still / 20.0, state.moving, player.getHealth() / player.getMaxHealth(), near, state.last != null && state.last != victim, state.answerUntil > now(player),
			victim.getHealth() / victim.getMaxHealth(), victim.getArmorValue(), player.distanceTo(victim)));
	}

	private static boolean holdsShield(ServerPlayer player) {
		return Fighting.weaponOf(player.getOffhandItem()) == Weapon.SHIELD || Fighting.weaponOf(player.getMainHandItem()) == Weapon.SHIELD;
	}

	private static boolean allows(LivingEntity victim, DamageSource source, float amount) {
		State state = STATES.get(victim);
		if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == victim) {
			return true;
		}
		boolean blow = Blows.isBlow(source), shot = source.getDirectEntity() instanceof AbstractArrow;
		if (state != null && state.evadingUntil > now(victim) && (blow || shot)) {
			Techniques.evaded(victim);
			return false;
		}
		return !Techniques.turnsAside(victim, attacker, blow, shot);
	}

	private static void afterDamage(LivingEntity victim, DamageSource source, float dealt, float taken, boolean blocked) {
		if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == victim || !(victim.level() instanceof ServerLevel level)) {
			return;
		}
		boolean blow = Blows.isBlow(source), shot = source.getDirectEntity() instanceof AbstractArrow;
		if (!blow && !shot) {
			return;
		}
		if (blocked) {
			Techniques.held(attacker, source);
			if (victim instanceof ServerPlayer player) {
				blocked(level, player, attacker, blow);
			}
		} else if (taken > 0) {
			Techniques.hurt(attacker, victim, source);
			if (victim instanceof ServerPlayer player) {
				of(player).lastFight = now(player);
			}
			if (attacker instanceof ServerPlayer player) {
				struck(player, victim, dealt, shot);
			}
		}
	}

	private static void blocked(ServerLevel level, ServerPlayer player, LivingEntity attacker, boolean blow) {
		Stance stance = Fighting.peek(player).choice(Weapon.SHIELD).stance();
		of(player).answerUntil = now(player) + ANSWER;
		if (stance != Stance.THORNS) {
			gain(player, stance == Stance.BULWARK ? 2 * BLOCK : BLOCK, Weapon.SHIELD);
		} else if (blow) {
			attacker.hurtServer(level, level.damageSources().thorns(player), THORNS);
			Vec3 away = attacker.position().subtract(player.position()).multiply(1, 0, 1).normalize();
			attacker.push(away.x * 0.6, 0.2, away.z * 0.6);
		}
	}

	/** Moves cost focus and give none. */
	private static void struck(ServerPlayer player, LivingEntity victim, float dealt, boolean shot) {
		if (!Techniques.isBusy(player) && isFoe(player, victim)) {
			touched(player, victim, (float) Math.min(1, dealt / Math.max(1, player.getAttributeValue(Attributes.ATTACK_DAMAGE))), shot);
		}
		of(player).last = victim;
	}

	/** @param share of a full blow, because hasty ones count for less */
	static void touched(ServerPlayer player, LivingEntity victim, float share, boolean shot) {
		of(player).last = victim;
		Weapon weapon = weaponInHand(player);
		if (weapon != null && weapon.isRanged() == shot) {
			gain(player, shot ? SHOT : BLOW * share, weapon);
		}
	}

	// --- Reading an enemy ------------------------------------------------------------------------------------------------------

	/** A player got out of the way of a move, or held against it. */
	static void read(ServerPlayer player, LivingEntity foe, Move move) {
		ServerLevel level = player.level();
		State state = of(player);
		state.answerUntil = now(player) + ANSWER;
		open(foe, (int) (30 * (1 + PlayerSkills.of(player).bonus(Skill.DODGER))), player);
		gain(player, 1, null);
		level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9F, 1.5F);
		FightingPayloads.call(player, "Read! Strike now", Sign.GUARD.color());
		Progress.did(player, Milestone.READ_MOVE);
		if (!EverydaySkills.learns(player)) {
			return;
		}
		PlayerSkills.practice(player, Skill.DODGER, 60);
		boolean[] seen = {false};
		Fighting.change(player, training -> {
			seen[0] = training.read(move);
			if (seen[0]) {
				List<Weapon> fits = move.weapons();
				Weapon held = weaponInHand(player);
				training.learn(move, fits.contains(held) ? held : fits.getFirst());
			}
		});
		if (seen[0]) {
			Masters.learned(player, move.title(), "You have seen it so often that you can do it yourself.");
		}
	}
}
