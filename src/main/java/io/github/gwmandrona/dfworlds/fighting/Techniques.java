package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.mixin.AbstractArrowAccessor;
import io.github.gwmandrona.dfworlds.fighting.mixin.ArrowInvoker;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What each {@link Move} does. Players and enemies use the same ones. */
final class Techniques {
	/** Added to the bare hands of whoever has learned to use them. */
	private static final float FIST = 3;
	/** Ticks between two moves of a player. */
	private static final int PAUSE = 8;
	private static final double FRIENDS = 3, LOST = 24;
	private static final double BOW_SPEED = 3;
	/** How wide a rain of arrows falls. */
	private static final double RAIN = 3.2;

	/** One move being done. */
	static final class Act {
		final LivingEntity who;
		final Move move;
		/** Level, and one block long. */
		final Vec3 way;
		final double power;
		final Consumer<Act> after;
		final Set<LivingEntity> struck = new HashSet<>(), met = new HashSet<>();
		private Step step;
		private int age, length;
		/** Somebody's shield held it. */
		boolean held;
		/** For what guards: somebody ran into it. */
		boolean answered;
		private boolean counted;

		private Act(LivingEntity who, Move move, Vec3 way, double power, Consumer<Act> after) {
			this.who = who;
			this.move = move;
			this.way = way;
			this.power = power;
			this.after = after;
		}
	}

	private interface Step {
		/** @return false once it is over */
		boolean run(ServerLevel level, Act act);
	}

	private static final Map<LivingEntity, Act> ACTS = new LinkedHashMap<>();
	private static final Map<AbstractArrow, Act> ARROWS = new WeakHashMap<>();
	private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();
	/** The move whose blow is landing right now. */
	private static Act striking;

	private Techniques() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> tick());
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ACTS.clear());
	}

	private static void tick() {
		for (Act act : List.copyOf(ACTS.values())) {
			if (ACTS.get(act.who) != act) {
				continue;
			}
			if (!act.who.isAlive() || act.who.isRemoved() || !(act.who.level() instanceof ServerLevel level)) {
				ACTS.remove(act.who);
				continue;
			}
			act.age++;
			if (act.age > act.length || !act.step.run(level, act)) {
				end(act);
			}
		}
	}

	private static void end(Act act) {
		if (ACTS.remove(act.who, act) && act.after != null) {
			act.after.accept(act);
		}
	}

	/** True while somebody does a move, or one of its blows lands. */
	static boolean isBusy(LivingEntity fighter) {
		return ACTS.containsKey(fighter) || striking != null && striking.who == fighter;
	}

	/** What somebody does right now, or null. */
	static Act of(LivingEntity fighter) {
		return ACTS.get(fighter);
	}

	static void stop(LivingEntity fighter) {
		ACTS.remove(fighter);
	}

	// --- Players ---------------------------------------------------------------------------------------------------------

	/** A player has pressed the key. */
	static void request(ServerPlayer player, boolean other) {
		if (!player.isAlive() || player.isSpectator() || player.isSleeping() || isBusy(player) || Combatants.isStaggered(player) || player.level().getGameTime() - LAST.getOrDefault(player, -100L) < PAUSE) {
			return;
		}
		Weapon weapon = Fighting.weaponOf(player);
		if (weapon == null) {
			FightingPayloads.call(player, "No moves with this in your hand", 0xC8C0B0);
			return;
		}
		Move move = Fighting.peek(player).choice(weapon).move(other);
		if (move == null) {
			boolean none = Fighting.peek(player).moves().stream().noneMatch(m -> m.fits(weapon));
			FightingPayloads.call(player, none ? "You know no moves with " + weapon.plural() : other ? "No second move chosen" : "No move chosen", 0xC8C0B0);
			return;
		}
		use(player, move, weapon);
	}

	/** False if it is not possible now. */
	static boolean use(ServerPlayer player, Move move, Weapon weapon) {
		String no = refusal(player, move, weapon);
		if (no != null) {
			FightingPayloads.call(player, no, 0xC8C0B0);
			return false;
		}
		if (!Combatants.spend(player, move.cost())) {
			FightingPayloads.call(player, "Not enough focus", 0xE07050);
			return false;
		}
		LAST.put(player, player.level().getGameTime());
		player.resetAttackStrengthTicker();
		begin(player, move, weapon, player.getLookAngle().multiply(1, 0, 1).normalize(), move.power() * Fighting.peek(player).power(move), null);
		Progress.did(player, Milestone.USED_MOVE);
		return true;
	}

	/** Why a move would do nothing, or null. Nobody should lose focus for that. */
	private static String refusal(ServerPlayer player, Move move, Weapon weapon) {
		return switch (move) {
			case SPREAD, PIN, LONG_SHOT, PARTING, RAIN -> ammo(player).isEmpty() ? "No arrows" : null;
			case HAMSTRING, DISARM, FLURRY, HOOK, SUNDER, TOSS, TANGLE, PALM, THROW, BASH -> {
				LivingEntity aimed = aim(player, move, weapon, facing(player));
				yield aimed == null ? "Nobody in reach" : move == Move.THROW && !canBeThrown(player, aimed) ? "Too big to throw" : null;
			}
			default -> null;
		};
	}

	/** The move worked. */
	private static void count(Act act, boolean seriously) {
		if (act.counted || !seriously || !(act.who instanceof ServerPlayer player)) {
			return;
		}
		act.counted = true;
		int[] rank = new int[2];
		Fighting.change(player, training -> {
			rank[0] = training.rank(act.move);
			training.used(act.move);
			rank[1] = training.rank(act.move);
		});
		Masters.practiced(player, act.move, rank[1] > rank[0]);
	}

	private static boolean fightsBack(LivingEntity victim, LivingEntity who) {
		return victim instanceof Enemy || victim instanceof ServerPlayer || victim instanceof Mob mob && mob.getTarget() == who || Duels.areDueling(victim, who);
	}

	// --- Doing it ----------------------------------------------------------------------------------------------------------

	/**
	 * Starts a move.
	 *
	 * @param way   where to, level
	 * @param power of each hit, compared with a full blow
	 * @param after what comes once it is over, or null
	 */
	static void begin(LivingEntity who, Move move, Weapon weapon, Vec3 way, double power, Consumer<Act> after) {
		ServerLevel level = (ServerLevel) who.level();
		Act act = new Act(who, move, way.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, who.getYRot()) : way, power, after);
		boolean player = who instanceof ServerPlayer;
		double reach = reach(weapon);
		act.length = 1;
		act.step = (l, a) -> false;
		if (weapon == Weapon.SHIELD) {
			who.swing(who.getUsedItemHand(), SwingAnimation.DEFAULT, true);
		} else if (move != Move.CLEAVE && move != Move.BRACE && move != Move.RIPOSTE) {
			who.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		}
		switch (move) {
			case LUNGE -> {
				push(who, act.way.scale(player ? 1.25 : 1.05).add(0, 0.08, 0));
				sound(who, SoundEvents.TRIDENT_RIPTIDE_1.value(), 0.6F, 1.5F);
				act.length = 7;
				act.step = (l, a) -> {
					trail(l, who, ParticleTypes.CLOUD);
					LivingEntity met = first(who, who.getBoundingBox().inflate(0.7).move(act.way.scale(0.7)));
					if (met != null) {
						strike(l, act, met, act.power);
						push(who, act.way.scale(0.1));
					}
					return met == null;
				};
			}
			case RIPOSTE, PARRY -> {
				sound(who, move == Move.PARRY ? SoundEvents.SHIELD_BLOCK.value() : SoundEvents.SPEAR_USE.value(), 0.5F, 1.6F);
				act.length = move == Move.PARRY ? 10 : player ? 16 : 26;
				act.step = (l, a) -> !act.answered;
			}
			case HAMSTRING -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> slow(victim, who, 100, 4));
				}
			}
			case WHIRL -> {
				ring(level, who, reach);
				sound(who, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.8F);
				around(who, reach + 0.3).forEach(victim -> strike(level, act, victim, act.power));
			}
			case CLEAVE -> {
				act.length = 12;
				// Enemies have shown it already.
				int wait = player ? 10 : 1;
				act.step = (l, a) -> {
					if (act.age < wait) {
						return true;
					}
					who.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
					sound(who, SoundEvents.MACE_SMASH_GROUND, 0.9F, 0.8F);
					Vec3 now = player ? facing(who) : act.way;
					ahead(who, now, reach + 0.4, 0.75).forEach(victim -> {
						lowerShield(l, victim);
						strike(l, act, victim, act.power);
					});
					dust(l, who.position().add(now.scale(2)), 20);
					return false;
				};
			}
			case DISARM -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						Combatants.weaken(victim, 120, 0.5F);
						stop(victim);
						level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY(0.6), victim.getZ(), 10, 0.3, 0.2, 0.3, 0.3);
					});
				}
			}
			case STEP -> {
				Combatants.of(who).evadingUntil = level.getGameTime() + 9;
				push(who, side(who).scale(0.95).add(0, 0.12, 0));
				sound(who, SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.7F, 1.7F);
				act.length = 9;
				act.step = (l, a) -> {
					trail(l, who, ParticleTypes.CLOUD);
					return true;
				};
			}
			case VANISH -> vanish(level, act);
			case FLURRY -> {
				LivingEntity aimed = aim(who, move, weapon, act.way);
				act.length = 12;
				act.step = (l, a) -> {
					if (aimed == null || !aimed.isAlive() || who.distanceTo(aimed) > reach + 1.5) {
						return false;
					}
					if (act.age % 3 == 1) {
						who.swing(act.age % 6 == 1 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
						strike(l, act, aimed, act.power);
					}
					return true;
				};
			}
			case BRACE -> {
				sound(who, SoundEvents.SPEAR_USE.value(), 0.8F, 0.8F);
				Map<LivingEntity, Double> far = new WeakHashMap<>();
				act.length = 40;
				act.step = (l, a) -> {
					for (LivingEntity victim : ahead(who, facing(who), reach + 0.6, 0.35)) {
						double now = who.distanceTo(victim);
						Double before = far.put(victim, now);
						if (before == null ? act.age > 1 : now < before - 0.03) {
							who.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
							if (strike(l, act, victim, act.power)) {
								throwBack(victim, facing(who), 0.7, 0.2);
								Combatants.stagger(victim, 25, who);
							}
							sound(who, SoundEvents.SPEAR_HIT.value(), 1, 0.8F);
							return false;
						}
					}
					return true;
				};
			}
			case VAULT -> {
				push(who, act.way.scale(0.75).add(0, 0.72, 0));
				sound(who, SoundEvents.BREEZE_JUMP, 0.7F, 1.2F);
				act.length = 45;
				act.step = (l, a) -> {
					who.resetFallDistance();
					if (act.age < 5 || !who.onGround()) {
						return true;
					}
					sound(who, SoundEvents.MACE_SMASH_GROUND, 0.8F, 1.1F);
					dust(l, who.position(), 25);
					around(who, 2.8).forEach(victim -> strike(l, act, victim, act.power));
					return false;
				};
			}
			case SWEEP -> {
				sound(who, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
				sweep(level, who, act.way, reach * 0.6);
				ahead(who, act.way, Math.max(4, reach), 0.2).forEach(victim -> {
					if (strike(level, act, victim, act.power)) {
						throwBack(victim, victim.position().subtract(who.position()), 1.25, 0.35);
					}
				});
			}
			case HOOK -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						line(level, who, victim);
						lowerShield(level, victim);
						if (!isGreat(victim)) {
							Vec3 here = who.position().subtract(victim.position());
							push(victim, here.multiply(1, 0, 1).normalize().scale(Math.max(0, here.horizontalDistance() - 1.4) * 0.32).add(0, 0.25, 0));
						}
					});
				}
				sound(who, SoundEvents.TRIDENT_RETURN, 1, 0.7F);
			}
			case ROAR -> {
				sound(who, SoundEvents.RAVAGER_ROAR, 0.8F, 1.3F);
				ring(level, who, 3);
				List<LivingEntity> heard = around(who, 8);
				heard.forEach(victim -> {
					Combatants.weaken(victim, 120, 0.65F);
					level.sendParticles(ParticleTypes.ANGRY_VILLAGER, victim.getX(), victim.getEyeY() + 0.5, victim.getZ(), 3, 0.2, 0.1, 0.2, 0);
				});
				count(act, heard.stream().anyMatch(victim -> fightsBack(victim, who)));
			}
			case QUAKE -> {
				sound(who, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.8F);
				for (int i = 0; i < 16; i++) {
					dust(level, who.position().add(Vec3.directionFromRotation(0, i * 22.5F).scale(i % 2 == 0 ? 2 : 3.6)), 8);
				}
				around(who, 4).stream().filter(victim -> victim.onGround() || Math.abs(victim.getY() - who.getY()) < 1).forEach(victim -> {
					if (strike(level, act, victim, act.power)) {
						Combatants.stagger(victim, 30, who);
						if (!isGreat(victim)) {
							push(victim, new Vec3(0, 0.4, 0));
						}
					}
				});
			}
			case SUNDER -> {
				LivingEntity aimed = aim(who, move, weapon, act.way);
				if (aimed != null) {
					if (!player) {
						lowerShield(level, aimed);
					}
					if (strike(level, act, aimed, act.power)) {
						Combatants.sunder(aimed, 160);
						sound(aimed, SoundEvents.SHIELD_BREAK.value(), 0.9F, 0.7F);
						level.sendParticles(ParticleTypes.SCRAPE, aimed.getX(), aimed.getY(0.6), aimed.getZ(), 20, 0.4, 0.4, 0.4, 0.5);
					}
				}
			}
			case TOSS -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						Combatants.stagger(victim, 30, who);
						if (!isGreat(victim)) {
							push(victim, new Vec3(0, 0.95, 0));
						}
					});
					sound(who, SoundEvents.MACE_SMASH_AIR, 1, 0.7F);
				}
			}
			case CHAINS -> {
				act.length = 40;
				act.step = (l, a) -> {
					if (act.age % 8 == 1) {
						ring(l, who, 2.6);
						who.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
						sound(who, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8F, 1.3F);
						around(who, 3.3).forEach(victim -> strike(l, act, victim, act.power));
					}
					return true;
				};
			}
			case TANGLE -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						line(level, who, victim);
						root(victim, who);
					});
				}
			}
			case THROW -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						Combatants.stagger(victim, 25, who);
						throwBack(victim, act.way, 1.25, 0.5);
					});
				}
				sound(who, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 0.7F);
			}
			case PALM -> {
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						Combatants.stagger(victim, 40, who);
						throwBack(victim, act.way, 0.5, 0.1);
					});
				}
				sound(who, SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.6F);
			}
			case SPREAD -> {
				shoot(level, act, -9, 0, 1);
				shoot(level, act, 9, 0, 1);
				shoot(level, act, 0, 0, 1);
				act.length = player ? 1 : 25;
				act.step = (l, a) -> !player;
			}
			case PIN, LONG_SHOT -> {
				AbstractArrow arrow = shoot(level, act, 0, 0, move == Move.PIN ? 1 : 1.6);
				if (move == Move.LONG_SHOT && arrow != null) {
					((ArrowInvoker) arrow).dfworlds$pierce((byte) 2);
				}
				act.length = player ? 1 : 25;
				act.step = (l, a) -> !player;
			}
			case PARTING -> {
				shoot(level, act, 0, 0, 1);
				push(who, act.way.scale(-0.95).add(0, 0.4, 0));
			}
			case RAIN -> rain(level, act);
			case BASH -> {
				push(who, act.way.scale(0.6).add(0, 0.05, 0));
				sound(who, SoundEvents.SHIELD_BLOCK.value(), 1, 0.7F);
				if (one(level, act, weapon)) {
					act.struck.forEach(victim -> {
						Combatants.stagger(victim, 40, who);
						throwBack(victim, act.way, 0.6, 0.15);
					});
				}
			}
			case CHARGE -> {
				act.length = 11;
				sound(who, SoundEvents.RAVAGER_STEP, 1, 0.8F);
				act.step = (l, a) -> {
					push(who, act.way.scale(0.72).add(0, who.onGround() ? 0 : -0.2, 0));
					trail(l, who, ParticleTypes.CLOUD);
					for (LivingEntity victim : l.getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(0.6).move(act.way.scale(0.8)), other -> Combatants.isFoe(who, other) && !act.met.contains(other))) {
						act.met.add(victim);
						if (strike(l, act, victim, act.power)) {
							Vec3 out = victim.position().subtract(who.position()).multiply(1, 0, 1).normalize();
							throwBack(victim, out.add(act.way), 0.9, 0.3);
						}
						sound(who, SoundEvents.SHIELD_BLOCK.value(), 1, 0.8F);
					}
					return true;
				};
			}
			case WALL -> {
				act.length = 80;
				sound(who, SoundEvents.SHIELD_BLOCK.value(), 1, 0.5F);
				act.step = (l, a) -> {
					if (act.age % 10 == 1) {
						ring(l, who, 1.2);
					}
					return Fighting.weaponOf(who) == Weapon.SHIELD || act.age < 5;
				};
			}
		}
		ACTS.put(who, act);
	}

	/** In blocks, from the middle of one fighter to the edge of the other. */
	private static double reach(Weapon weapon) {
		return switch (weapon) {
			case SPEAR, HALBERD -> 4.4;
			case GREATSWORD, FLAIL -> 3.8;
			case DAGGER, FISTS, SHIELD -> 3;
			default -> 3.4;
		};
	}

	/** From how far away an enemy begins a move. */
	static double range(Move move, Weapon weapon) {
		return switch (move) {
			case LUNGE -> 5;
			case HOOK -> 6;
			case TANGLE -> 5;
			case QUAKE -> 3.5;
			case CHAINS -> 3;
			case SPREAD, PIN, LONG_SHOT, PARTING, RAIN -> 18;
			default -> reach(weapon);
		};
	}

	// --- Who is hit ----------------------------------------------------------------------------------------------------------

	private static Vec3 facing(LivingEntity who) {
		return Vec3.directionFromRotation(0, who.getYRot());
	}

	private static LivingEntity aim(LivingEntity who, Move move, Weapon weapon, Vec3 way) {
		double reach = move == Move.HOOK ? 6 : move == Move.TANGLE ? 5 : reach(weapon) + (move == Move.BASH ? 0.6 : 0);
		if (who instanceof ServerPlayer player) {
			Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
			Predicate<net.minecraft.world.entity.Entity> can = other -> other instanceof LivingEntity living && living.isAlive() && living.isPickable() && !isFriend(player, living);
			EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, eye.add(look.scale(reach + 0.8)), player.getBoundingBox().inflate(reach + 1), can, (reach + 0.8) * (reach + 0.8));
			if (hit != null && player.hasLineOfSight(hit.getEntity())) {
				return (LivingEntity) hit.getEntity();
			}
		}
		return ahead(who, way, reach, 0.8).stream().min(Comparator.comparingDouble(who::distanceToSqr)).orElse(null);
	}

	static boolean isFriend(ServerPlayer player, LivingEntity other) {
		return other instanceof ServerPlayer && !Duels.areDueling(player, other) || Companions.isCompanionOf(other, player) || Necromancers.isServantOf(other, player);
	}

	private static List<LivingEntity> around(LivingEntity who, double reach) {
		return who.level().getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(reach, 1.5, reach), other -> Combatants.isFoe(who, other) && gap(who, other) <= reach && who.hasLineOfSight(other));
	}

	private static double gap(LivingEntity who, LivingEntity other) {
		return other.position().subtract(who.position()).horizontalDistance() - other.getBbWidth() / 2;
	}

	/** @param narrow 1 for a thin line, 0 for everything before them */
	private static List<LivingEntity> ahead(LivingEntity who, Vec3 way, double reach, double narrow) {
		return around(who, reach).stream().filter(other -> {
			Vec3 there = other.position().subtract(who.position()).multiply(1, 0, 1);
			return there.length() < 0.6 || there.normalize().dot(way) >= narrow;
		}).toList();
	}

	private static LivingEntity first(LivingEntity who, AABB box) {
		return who.level().getEntitiesOfClass(LivingEntity.class, box, other -> Combatants.isFoe(who, other)).stream().min(Comparator.comparingDouble(who::distanceToSqr)).orElse(null);
	}

	private static boolean isGreat(LivingEntity victim) {
		return victim.getMaxHealth() >= 80 || victim.getBbWidth() > 2;
	}

	private static boolean canBeThrown(LivingEntity who, LivingEntity victim) {
		return !isGreat(victim) && victim.getBbWidth() * victim.getBbHeight() <= who.getBbWidth() * who.getBbHeight() * 1.6;
	}

	// --- Blows -------------------------------------------------------------------------------------------------------------

	/** One blow at whoever the fighter looks at. */
	private static boolean one(ServerLevel level, Act act, Weapon weapon) {
		LivingEntity aimed = aim(act.who, act.move, weapon, act.way);
		return aimed != null && strike(level, act, aimed, act.power);
	}

	/** True if it hurt. */
	private static boolean strike(ServerLevel level, Act act, LivingEntity victim, double power) {
		LivingEntity who = act.who;
		boolean shield = act.move.fits(Weapon.SHIELD);
		ItemStack weapon = who.getMainHandItem();
		DamageSource source = who instanceof ServerPlayer player ? level.damageSources().playerAttack(player) : level.damageSources().mobAttack(who);
		float damage = (float) power;
		if (!shield) {
			float full = (float) (who.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? who.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2);
			damage = EnchantmentHelper.modifyDamage(level, weapon, victim, source, full + (weapon.isEmpty() && who instanceof ServerPlayer ? FIST : 0)) * (float) power;
		}
		act.met.add(victim);
		victim.damageCooldownTime = 0;
		Act before = striking;
		striking = act;
		boolean hurt;
		try {
			hurt = victim.hurtServer(level, source, damage);
		} finally {
			striking = before;
		}
		if (hurt) {
			EnchantmentHelper.doPostAttackEffects(level, victim, source);
			who.setLastHurtMob(victim);
			if (!shield && !weapon.isEmpty()) {
				weapon.hurtAndBreak(1, who, EquipmentSlot.MAINHAND);
			}
			level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY(0.6), victim.getZ(), 6, 0.3, 0.3, 0.3, 0.2);
		}
		return act.struck.contains(victim);
	}

	/** A blow of this attacker has hurt somebody, or would have if it were in earnest. */
	static void hurt(LivingEntity attacker, LivingEntity victim, DamageSource source) {
		Act act = actOf(attacker, source);
		if (act == null) {
			Combatants.of(attacker).hiddenUntil = 0;
			return;
		}
		act.struck.add(victim);
		if (act.move == Move.PIN) {
			root(victim, attacker);
		}
		count(act, fightsBack(victim, attacker));
	}

	/** Somebody's shield has held a blow of this attacker. */
	static void held(LivingEntity attacker, DamageSource source) {
		Act act = actOf(attacker, source);
		if (act != null) {
			act.held = true;
		}
	}

	/** A side step was just in time. */
	static void evaded(LivingEntity who) {
		Act act = ACTS.get(who);
		if (act != null && act.move == Move.STEP) {
			count(act, true);
		}
	}

	private static Act actOf(LivingEntity attacker, DamageSource source) {
		return source.getDirectEntity() instanceof AbstractArrow arrow ? ARROWS.get(arrow) : striking != null && striking.who == attacker ? striking : null;
	}

	/** True if a guard makes a blow or an arrow do nothing. */
	static boolean turnsAside(LivingEntity victim, LivingEntity attacker, boolean blow, boolean shot) {
		if (!blow && !shot || !(victim.level() instanceof ServerLevel level)) {
			return false;
		}
		Act act = ACTS.get(victim);
		if (act != null && blow && !act.answered && attacker.distanceTo(victim) < 7) {
			if (act.move == Move.RIPOSTE) {
				act.answered = true;
				victim.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
				sound(victim, SoundEvents.SHIELD_BLOCK.value(), 0.8F, 1.7F);
				if (strike(level, act, attacker, act.power)) {
					Combatants.stagger(attacker, 15, victim);
				}
				return true;
			}
			if (act.move == Move.PARRY) {
				act.answered = true;
				sound(victim, SoundEvents.SHIELD_BLOCK.value(), 1, 1.3F);
				Combatants.parried(victim, attacker);
				count(act, true);
				return true;
			}
		}
		for (Act wall : ACTS.values()) {
			if (wall.move == Move.WALL && wall.who.level() == level && (wall.who == victim || wall.who.distanceTo(victim) < FRIENDS && isBeside(wall.who, victim))) {
				sound(victim, SoundEvents.SHIELD_BLOCK.value(), 0.8F, 0.9F);
				count(wall, true);
				return true;
			}
		}
		return false;
	}

	private static boolean isBeside(LivingEntity who, LivingEntity other) {
		if (!(who instanceof ServerPlayer player)) {
			return false;
		}
		Role role = MobRoles.of(other);
		return !Combatants.isFoe(player, other) && (other instanceof ServerPlayer || isFriend(player, other) || role == Role.CITIZEN || role == Role.SOLDIER || role == Role.GUARD);
	}

	private static void lowerShield(ServerLevel level, LivingEntity victim) {
		ItemStack shield = victim.getItemBlockingWith();
		BlocksAttacks blocks = shield == null ? null : shield.get(DataComponents.BLOCKS_ATTACKS);
		if (blocks != null) {
			blocks.disable(level, victim, 3, shield);
		}
	}

	private static void slow(LivingEntity victim, LivingEntity by, int ticks, int amplifier) {
		victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, amplifier, false, true), by);
	}

	private static void root(LivingEntity victim, LivingEntity by) {
		slow(victim, by, victim instanceof ServerPlayer || isGreat(victim) ? 30 : 60, victim instanceof ServerPlayer ? 2 : 7);
		if (!(victim instanceof ServerPlayer) && !isGreat(victim)) {
			victim.setDeltaMovement(0, Math.min(0, victim.getDeltaMovement().y), 0);
		}
	}

	private static void vanish(ServerLevel level, Act act) {
		LivingEntity who = act.who;
		level.sendParticles(ParticleTypes.LARGE_SMOKE, who.getX(), who.getY(0.5), who.getZ(), 40, 0.5, 0.6, 0.5, 0.02);
		sound(who, SoundEvents.WIND_CHARGE_BURST.value(), 0.6F, 0.8F);
		push(who, act.way.scale(-0.9).add(0, 0.3, 0));
		Combatants.of(who).hiddenUntil = level.getGameTime() + 60;
		List<Mob> hunters = level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(LOST), mob -> mob.getTarget() == who || mob.getLastHurtByMob() == who);
		for (Mob mob : hunters) {
			mob.setTarget(null);
			mob.setLastHurtByMob(null);
			mob.getNavigation().stop();
		}
		count(act, !hunters.isEmpty());
		act.length = 61;
		act.step = (l, a) -> {
			if (act.age % 4 == 0) {
				l.sendParticles(ParticleTypes.SMOKE, who.getX(), who.getY(0.3), who.getZ(), 2, 0.2, 0.3, 0.2, 0);
			}
			if (Combatants.isHidden(who)) {
				return true;
			}
			// Those who still look find them again.
			hunters.stream().filter(mob -> mob.isAlive() && mob.getTarget() == null && mob.distanceTo(who) < LOST && mob.hasLineOfSight(who)).forEach(mob -> mob.setTarget(who));
			return false;
		};
	}

	// --- Arrows --------------------------------------------------------------------------------------------------------------

	private static ItemStack ammo(LivingEntity who) {
		ItemStack found = who.getProjectile(who.getMainHandItem());
		return found.getItem() instanceof ArrowItem ? found : who instanceof ServerPlayer player && !player.isCreative() ? ItemStack.EMPTY : new ItemStack(Items.ARROW);
	}

	/**
	 * @param turn  degrees to the side
	 * @param swift how fast it flies, compared with a bow that was fully drawn
	 */
	private static AbstractArrow shoot(ServerLevel level, Act act, float turn, float up, double swift) {
		LivingEntity who = act.who;
		AbstractArrow arrow = arrow(level, act, turn == 0);
		if (arrow == null) {
			return null;
		}
		float pitch = who.getXRot(), yaw = who.getYRot();
		if (who instanceof Mob mob && mob.getTarget() != null) {
			Vec3 to = mob.getTarget().getEyePosition().subtract(who.getEyePosition());
			pitch = (float) -Math.toDegrees(Math.atan2(to.y - 0.3 + to.horizontalDistance() * 0.05 / swift, to.horizontalDistance()));
			yaw = (float) Math.toDegrees(Math.atan2(-act.way.x, act.way.z));
		}
		double speed = BOW_SPEED * swift * (who instanceof ServerPlayer ? 1 : 0.7);
		arrow.setBaseDamage(((AbstractArrowAccessor) arrow).dfworlds$baseDamage() * act.power / swift);
		Vec3 way = Vec3.directionFromRotation(pitch - up, yaw + turn);
		Projectile.spawnProjectileUsingShoot(arrow, level, new ItemStack(Items.ARROW), way.x, way.y, way.z, (float) speed, who instanceof ServerPlayer ? 0.3F : 2);
		if (turn == 0) {
			sound(who, Fighting.weaponOf(who.getMainHandItem()) == Weapon.CROSSBOW ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT, 1, swift > 1 ? 0.7F : 1.1F);
		}
		return arrow;
	}

	/** A plain arrow of somebody who has no bow goal of their own. */
	static void shot(Mob mob, LivingEntity target) {
		Act act = new Act(mob, Move.PARTING, target.position().subtract(mob.position()).multiply(1, 0, 1).normalize(), 0.8, null);
		mob.setXRot(0);
		Vec3 to = target.getEyePosition().subtract(mob.getEyePosition());
		mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		AbstractArrow arrow = arrow((ServerLevel) mob.level(), act, false);
		ARROWS.remove(arrow);
		Projectile.spawnProjectileUsingShoot(arrow, (ServerLevel) mob.level(), new ItemStack(Items.ARROW), to.x, to.y - 0.3 + to.horizontalDistance() * 0.08, to.z, 1.8F, 4);
		sound(mob, SoundEvents.ARROW_SHOOT, 1, 1);
	}

	/** @param paid true for the one arrow that the move costs */
	private static AbstractArrow arrow(ServerLevel level, Act act, boolean paid) {
		LivingEntity who = act.who;
		ItemStack weapon = who.getMainHandItem(), ammo = ammo(who);
		if (ammo.isEmpty()) {
			// The last one is already on its way.
			ammo = new ItemStack(Items.ARROW);
			paid = false;
		}
		ItemStack one = ammo.copyWithCount(1);
		AbstractArrow arrow = who instanceof ServerPlayer ? ((ArrowItem) one.getItem()).createArrow(level, one, who, weapon) : ProjectileUtil.getMobArrow(who, one, 1, weapon);
		arrow.setCritArrow(false);
		arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
		if (paid && who instanceof ServerPlayer player && !player.isCreative()) {
			if (EnchantmentHelper.processAmmoUse(level, weapon, ammo, 1) > 0) {
				ammo.shrink(1);
				arrow.pickup = AbstractArrow.Pickup.ALLOWED;
			}
			weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		}
		ARROWS.put(arrow, act);
		return arrow;
	}

	private static void rain(ServerLevel level, Act act) {
		LivingEntity who = act.who;
		Vec3 eye = who.getEyePosition();
		HitResult hit = level.clip(new ClipContext(eye, eye.add(who.getLookAngle().scale(40)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
		EntityHitResult body = ProjectileUtil.getEntityHitResult(who, eye, hit.getLocation(), who.getBoundingBox().inflate(40), other -> other instanceof LivingEntity && other != who && other.isAlive(), 1600);
		Vec3 at = body == null ? hit.getLocation() : body.getEntity().position();
		HitResult roof = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, 14, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who));
		double top = Math.max(1.5, roof.getLocation().y - at.y - 0.6);
		sound(who, SoundEvents.ARROW_SHOOT, 1, 0.6F);
		act.length = 34;
		ItemStack[] kind = {ammo(who).copyWithCount(1)};
		boolean[] paid = {true};
		act.step = (l, a) -> {
			if (act.age < 14) {
				l.sendParticles(ParticleTypes.CRIT, at.x, at.y + 0.2, at.z, 3, 1.2, 0.05, 1.2, 0);
				return true;
			}
			if (act.age % 3 == 0) {
				for (int i = 0; i < 3; i++) {
					// The first one is aimed well.
					double wide = paid[0] ? 0 : RAIN;
					AbstractArrow arrow = arrow(l, act, paid[0]);
					paid[0] = false;
					arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
					arrow.setPos(at.x + (l.getRandom().nextDouble() - 0.5) * wide, at.y + top, at.z + (l.getRandom().nextDouble() - 0.5) * wide);
					arrow.setBaseDamage(((AbstractArrowAccessor) arrow).dfworlds$baseDamage() * act.power * 1.5);
					Projectile.spawnProjectileUsingShoot(arrow, l, kind[0], 0, -1, 0, 2, 1);
				}
			}
			return true;
		};
	}

	// --- Moving people -------------------------------------------------------------------------------------------------------

	/** The way they walk, or back. */
	private static Vec3 side(LivingEntity who) {
		Vec3 ahead = facing(who), left = new Vec3(ahead.z, 0, -ahead.x), way = Vec3.ZERO;
		if (who instanceof ServerPlayer player) {
			Input input = player.getLastClientInput();
			way = way.add(ahead.scale((input.forward() ? 1 : 0) - (input.backward() ? 1 : 0))).add(left.scale((input.left() ? 1 : 0) - (input.right() ? 1 : 0)));
		}
		return way.lengthSqr() < 0.01 ? ahead.scale(-1) : way.normalize();
	}

	static void push(LivingEntity who, Vec3 speed) {
		if (who.isPassenger()) {
			return;
		}
		who.setDeltaMovement(speed);
		who.syncVelocity = true;
		if (who instanceof ServerPlayer player) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), speed));
			player.syncVelocity = false;
		}
	}

	private static void throwBack(LivingEntity victim, Vec3 way, double speed, double up) {
		double holds = victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		if (!isGreat(victim) && holds < 1) {
			push(victim, way.multiply(1, 0, 1).normalize().scale(speed * (1 - holds)).add(0, up, 0));
		}
	}

	// --- To see and hear -----------------------------------------------------------------------------------------------------

	static void sound(LivingEntity at, SoundEvent sound, float volume, float pitch) {
		at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, at.getSoundSource(), volume, pitch);
	}

	private static void trail(ServerLevel level, LivingEntity who, ParticleOptions kind) {
		level.sendParticles(kind, who.getX(), who.getY() + 0.1, who.getZ(), 2, 0.15, 0.02, 0.15, 0.01);
	}

	private static void ring(ServerLevel level, LivingEntity who, double radius) {
		for (int i = 0; i < 8; i++) {
			Vec3 at = who.position().add(Vec3.directionFromRotation(0, i * 45).scale(radius * 0.7));
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, who.getY(0.5), at.z, 1, 0, 0, 0, 0);
		}
	}

	private static void sweep(ServerLevel level, LivingEntity who, Vec3 way, double far) {
		for (int i = -1; i <= 1; i++) {
			Vec3 at = who.position().add(way.yRot(i * 0.6F).scale(far));
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, who.getY(0.5), at.z, 1, 0, 0, 0, 0);
		}
	}

	private static void line(ServerLevel level, LivingEntity from, LivingEntity to) {
		Vec3 start = from.position().add(0, from.getBbHeight() * 0.6, 0), way = to.getBoundingBox().getCenter().subtract(start);
		for (int i = 1; i <= 10; i++) {
			Vec3 at = start.add(way.scale(i / 10.0));
			level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		}
	}

	private static void dust(ServerLevel level, Vec3 at, int count) {
		BlockState ground = level.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.3, at.z));
		if (!ground.isAir()) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.1, at.z, count, 0.6, 0.1, 0.6, 0.1);
		}
	}
}
