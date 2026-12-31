package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.smithing.Blows;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/** Friendly fights with masters. Nobody dies: the master gives up after enough good blows, and the player before it gets serious. */
public final class Duels {
	/** What a master can take, in full blows. Better gear does not make it easier. */
	static final double STAMINA = 9;
	private static final double MOST_AT_ONCE = 2;
	private static final int COUNTDOWN = 60, LONGEST = 20 * 150;
	/** A player with this much health left has lost. */
	private static final float LOST = 5;
	private static final double RING = 18, REACH = 3, SPEED = 0.62;
	private static final float BLOW = 4;
	private static final int STRIKE = 26, SHOOT = 45, BETWEEN_MOVES = 90;

	/** One fight. */
	private static final class Duel {
		final Villager master;
		final ServerPlayer player;
		final School school;
		final ServerBossEvent bar;
		final Vec3 middle;
		final ItemStack before;
		final Consumer<Boolean> then;
		double stamina = STAMINA;
		int age, struck, nextMove = COUNTDOWN + 50;

		Duel(Villager master, ServerPlayer player, School school, Consumer<Boolean> then) {
			this.master = master;
			this.player = player;
			this.school = school;
			this.then = then;
			middle = master.position();
			before = master.getMainHandItem().copy();
			bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(master.getName().getString() + " of " + school.name()), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
			bar.addPlayer(player);
		}
	}

	private static final Map<Villager, Duel> DUELS = new HashMap<>();

	private Duels() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(Duels::allows);
		ServerTickEvents.END_SERVER_TICK.register(server -> List.copyOf(DUELS.values()).forEach(Duels::tick));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> List.copyOf(DUELS.values()).forEach(Duels::leave));
	}

	public static boolean isDueling(LivingEntity entity) {
		return !DUELS.isEmpty() && DUELS.values().stream().anyMatch(duel -> duel.master == entity || duel.player == entity);
	}

	static boolean areDueling(LivingEntity a, LivingEntity b) {
		return !DUELS.isEmpty() && DUELS.values().stream().anyMatch(duel -> duel.age > COUNTDOWN && (duel.master == a && duel.player == b || duel.master == b && duel.player == a));
	}

	/** @param then told whether the player won */
	static void begin(Villager master, ServerPlayer player, School school, Consumer<Boolean> then) {
		if (isDueling(master) || isDueling(player)) {
			return;
		}
		if (master.isSleeping()) {
			master.stopSleeping();
		}
		master.getBrain().clearMemories();
		master.getNavigation().stop();
		Duel duel = new Duel(master, player, school, then);
		if (school.weapon() != Weapon.FISTS) {
			master.setItemSlot(EquipmentSlot.MAINHAND, Fighting.sample(school.weapon() == Weapon.SHIELD ? Weapon.SWORD : school.weapon()));
			master.setDropChance(EquipmentSlot.MAINHAND, 0);
		}
		if (school.weapon() == Weapon.SHIELD) {
			master.setItemSlot(EquipmentSlot.OFFHAND, Fighting.sample(Weapon.SHIELD));
			master.setDropChance(EquipmentSlot.OFFHAND, 0);
		}
		DUELS.put(master, duel);
	}

	private static void leave(Duel duel) {
		DUELS.remove(duel.master);
		duel.bar.removeAllPlayers();
		Techniques.stop(duel.master);
		duel.master.setItemSlot(EquipmentSlot.MAINHAND, duel.before);
		if (duel.school.weapon() == Weapon.SHIELD) {
			duel.master.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		}
	}

	private static void end(Duel duel, boolean won, String words) {
		leave(duel);
		if (duel.player.isAlive()) {
			duel.player.heal(won ? 6 : 4);
			FightingPayloads.call(duel.player, words, won ? 0x62D070 : 0xE07050);
			duel.then.accept(won);
		}
	}

	private static void tick(Duel duel) {
		Villager master = duel.master;
		ServerPlayer player = duel.player;
		if (!master.isAlive() || master.isRemoved() || !player.isAlive() || player.isRemoved() || player.level() != master.level()) {
			leave(duel);
			return;
		}
		duel.age++;
		ServerLevel level = player.level();
		if (duel.age <= COUNTDOWN) {
			master.lookAt(player, 60, 60);
			master.getNavigation().stop();
			if (duel.age % 20 == 1) {
				FightingPayloads.call(player, String.valueOf(3 - duel.age / 20), 0xF0D080);
				level.playSound(null, master.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), master.getSoundSource(), 1, 1);
			}
			if (duel.age == COUNTDOWN) {
				FightingPayloads.call(player, "Fight!", 0xF0D080);
				level.playSound(null, master.blockPosition(), SoundEvents.BELL_BLOCK, master.getSoundSource(), 1, 1.2F);
			}
			return;
		}
		if (player.position().distanceTo(duel.middle) > RING * 1.6) {
			end(duel, false, "You left the duel");
			return;
		}
		if (duel.age > LONGEST) {
			end(duel, false, "Time is up");
			return;
		}
		duel.bar.setProgress((float) Math.clamp(duel.stamina / STAMINA, 0, 1));
		fight(level, duel);
	}

	private static void fight(ServerLevel level, Duel duel) {
		Villager master = duel.master;
		ServerPlayer player = duel.player;
		if (Foes.go(master) || Techniques.isBusy(master)) {
			return;
		}
		if (Combatants.isStaggered(master)) {
			master.getNavigation().stop();
			return;
		}
		boolean ranged = duel.school.weapon().isRanged();
		double far = master.distanceTo(player);
		master.lookAt(player, 40, 40);
		boolean back = ranged && far < 6 && master.position().distanceTo(duel.middle) < RING / 2;
		if (back) {
			Vec3 away = master.position().add(master.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(5));
			master.getNavigation().moveTo(away.x, away.y, away.z, SPEED);
		} else if (far > (ranged ? 14 : REACH * 0.8)) {
			master.getNavigation().moveTo(player, SPEED);
		} else {
			master.getNavigation().stop();
		}
		if (duel.age >= duel.nextMove && !Combatants.isWeak(master) && master.hasLineOfSight(player)) {
			List<Move> moves = moves(duel.school);
			Move move = moves.isEmpty() ? null : moves.get(level.getRandom().nextInt(moves.size()));
			Weapon weapon = duel.school.weapon() == Weapon.SHIELD ? Weapon.SWORD : duel.school.weapon();
			if (move != null && far <= Techniques.range(move, weapon)) {
				duel.nextMove = duel.age + BETWEEN_MOVES + level.getRandom().nextInt(40);
				Foes.begin(master, player, move, weapon, 1);
				return;
			}
		}
		if (duel.age - duel.struck < (ranged ? SHOOT : STRIKE)) {
			return;
		}
		if (ranged && far > 4 && master.hasLineOfSight(player)) {
			duel.struck = duel.age;
			Techniques.shot(master, player);
		} else if (far <= REACH) {
			duel.struck = duel.age;
			master.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			player.hurtServer(level, level.damageSources().mobAttack(master), BLOW);
		}
	}

	/** Those of the style that can be read, and otherwise others for the same weapon. */
	private static List<Move> moves(School school) {
		Weapon weapon = school.weapon() == Weapon.SHIELD ? Weapon.SWORD : school.weapon();
		List<Move> all = Move.ofFoes(weapon), own = new ArrayList<>(school.moves());
		own.retainAll(all);
		return own.isEmpty() ? all.subList(0, Math.min(2, all.size())) : own;
	}

	private static boolean allows(LivingEntity victim, DamageSource source, float amount) {
		if (DUELS.isEmpty() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		Duel duel = victim instanceof Villager villager ? DUELS.get(villager) : DUELS.values().stream().filter(d -> d.player == victim).findFirst().orElse(null);
		if (duel == null) {
			return true;
		}
		if (victim == duel.master) {
			if (source.getEntity() == duel.player && duel.age > COUNTDOWN) {
				touched(duel, source, amount);
			}
			return false;
		}
		if (duel.age <= COUNTDOWN) {
			return source.getEntity() != duel.master;
		}
		if (duel.player.getHealth() - amount > LOST || duel.player.isBlocking()) {
			return true;
		}
		duel.player.setHealth(Math.max(duel.player.getHealth(), 1));
		end(duel, false, "You lost the duel");
		return false;
	}

	private static void touched(Duel duel, DamageSource source, float amount) {
		boolean shot = source.getDirectEntity() instanceof AbstractArrow;
		if (!shot && !Blows.isBlow(source) || duel.master.damageCooldownTime > 10) {
			return;
		}
		double full = shot ? 7 : Math.max(1, duel.player.getAttributeValue(Attributes.ATTACK_DAMAGE));
		duel.stamina -= Math.clamp(amount / full, 0.1, MOST_AT_ONCE);
		duel.master.damageCooldownTime = 20;
		ServerLevel level = duel.player.level();
		level.broadcastDamageEvent(duel.master, source);
		Techniques.sound(duel.master, SoundEvents.PLAYER_ATTACK_STRONG, 1, 1);
		Techniques.hurt(duel.player, duel.master, source);
		if (!Techniques.isBusy(duel.player)) {
			Combatants.touched(duel.player, duel.master, (float) Math.min(1, amount / full), shot);
		}
		if (duel.stamina <= 0) {
			end(duel, true, "You won the duel");
		}
	}
}
