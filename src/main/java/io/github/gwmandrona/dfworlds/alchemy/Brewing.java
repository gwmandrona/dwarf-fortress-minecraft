package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Treatment;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

/** Gives brews to people, and does to others what they do. Other parts of the mod can call this for traps, blades and beasts of their own. */
public final class Brewing {
	/** More than this many powers nobody can hold. The one that would end first gives way. */
	public static final int MOST = 3;
	private static final double COMPANY = 6;
	private static final int GREAT = 100;
	private static final float TOLL = 4;

	/** A patient draught that waits for its time. */
	private static final AttachmentType<Vial> WAITING = AttachmentRegistry.createPersistent(Alchemy.id("patient_brew"), Vial.CODEC);

	private Brewing() {}

	static void init() {}

	/** Somebody drinks this, or has it rubbed on. */
	public static void help(LivingEntity who, Vial vial) {
		Brew brew = vial.brew();
		if (brew.is(Temper.PATIENT) && who.getHealth() > who.getMaxHealth() / 2) {
			who.setAttached(WAITING, vial);
			if (who instanceof ServerPlayer player) player.sendOverlayMessage(Component.literal("It settles in your stomach, and waits."));
			return;
		}
		work(who, vial);
		if (brew.is(Temper.SPREADING) && who instanceof ServerPlayer player) {
			player.level().getEntitiesOfClass(LivingEntity.class, who.getBoundingBox().inflate(COMPANY), other -> other != who && isFriend(player, other)).forEach(other -> work(other, vial));
		}
	}

	private static void work(LivingEntity who, Vial vial) {
		Brew brew = vial.brew();
		give(who, brew.virtue(), vial.seconds(), brew.amplifier());
		brew.twin().ifPresent(twin -> give(who, twin, vial.seconds(), brew.twinAmplifier()));
		if (brew.is(Temper.MERCIFUL)) who.heal(TOLL);
		if (brew.is(Temper.VENOMOUS)) who.setHealth(Math.max(1, who.getHealth() - TOLL));
		List<Virtue> all = Powers.boonsOf(who);
		for (int i = 0; all.size() - i > MOST; i++) {
			Virtue first = all.stream().filter(v -> v != brew.virtue() && brew.twin().filter(v::equals).isEmpty()).skip(i).findFirst().orElse(null);
			if (first == null) break;
			who.removeEffect(Powers.effect(first, true));
			if (who instanceof ServerPlayer player) player.sendOverlayMessage(Component.literal(capital(first.name(true)) + " leaves you. Nobody can hold more than three."));
		}
	}

	private static String capital(String words) { return Character.toUpperCase(words.charAt(0)) + words.substring(1); }

	private static void give(LivingEntity who, Virtue virtue, int seconds, int amplifier) {
		if (who instanceof ServerPlayer player && Secrets.has(player, Secret.LONG_VIRTUE)) seconds = seconds * 3 / 2;
		who.addEffect(new MobEffectInstance(Powers.effect(virtue, true), seconds * 20, amplifier, false, true, true));
		who.removeEffect(Powers.effect(virtue, false));
		if (virtue != Virtue.MENDING) return;
		Powers.cleanse(who);
		if (who instanceof ServerPlayer player && Injuries.isOn(player) && !Injuries.of(player).isEmpty()) Treatment.healerTreats(player);
	}

	/** Called whenever somebody was hurt. */
	static void hurt(LivingEntity who) {
		Vial waiting = who.getAttached(WAITING);
		if (waiting == null || !who.isAlive() || who.getHealth() > who.getMaxHealth() / 2) return;
		who.removeAttached(WAITING);
		work(who, waiting);
		who.level().playSound(null, who.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1, 1.4F);
	}

	/** What a player has waiting in them, or null. */
	public static Vial waiting(LivingEntity who) { return who.getAttached(WAITING); }

	static void forget(ServerPlayer player) { player.removeAttached(WAITING); }

	/**
	 * Does the worst of a brew to somebody.
	 *
	 * @param culprit whoever is to blame, or null
	 */
	public static void harm(ServerLevel level, LivingEntity culprit, LivingEntity victim, Vial vial) {
		Brew brew = vial.brew();
		if (victim instanceof ServerPlayer player && Powers.isIllusion(player) || !victim.isAlive()) return;
		if (brew.is(Temper.MERCIFUL) && culprit != null && (victim == culprit || !isFairGame(culprit, victim))) return;
		Powers.blame(victim, culprit);
		afflict(victim, culprit, brew.virtue(), vial.seconds(), brew.amplifier());
		brew.twin().ifPresent(twin -> afflict(victim, culprit, twin, vial.seconds(), brew.twinAmplifier()));
		if (brew.is(Temper.VENOMOUS)) victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60 + 40 * brew.strength(), 0), culprit);
	}

	private static void afflict(LivingEntity victim, LivingEntity culprit, Virtue virtue, int seconds, int amplifier) {
		// Whoever has the good side of it in them cannot be harmed by the bad one.
		if (Powers.level(victim, virtue, true) > 0) return;
		// What a beast is weak to works twice as long, and not even the great ones shrug it off.
		boolean weak = Wounds.dosed(victim, culprit, virtue);
		boolean great = !weak && MobRoles.of(victim) == Role.BEAST && victim.getMaxHealth() >= GREAT;
		if (weak) seconds *= 2;
		if (great && (virtue == Virtue.LIFTING || virtue == Virtue.STONE || virtue == Virtue.FURY || virtue == Virtue.SHADE)) {
			((ServerLevel) victim.level()).sendParticles(ParticleTypes.SMOKE, victim.getX(), victim.getY(0.8), victim.getZ(), 6, 0.5, 0.4, 0.5, 0);
			return;
		}
		if (Powers.level(victim, virtue, false) == 0) Powers.begins(victim, virtue);
		victim.addEffect(new MobEffectInstance(Powers.effect(virtue, false), Math.max(1, great ? seconds / 2 : seconds) * 20, amplifier, false, true, true), culprit);
	}

	/** Somebody on a player's side. */
	static boolean isFriend(ServerPlayer player, LivingEntity other) {
		return other instanceof Player || Companions.isCompanionOf(other, player) || other instanceof TamableAnimal pet && pet.isOwnedBy(player) || Necromancers.isServantOf(other, player);
	}

	/** True for whom a salve may be rubbed on. */
	static boolean isHarmless(ServerPlayer player, LivingEntity other) { return isFriend(player, other) || !(other instanceof Enemy) && !(other instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == player); }

	/** Whether what somebody does may leap on to another: never to friends or to townspeople. */
	static boolean isFairGame(LivingEntity culprit, LivingEntity other) {
		if (other instanceof AbstractVillager || other instanceof ServerPlayer player && Powers.isIllusion(player)) return false;
		return culprit instanceof ServerPlayer player ? !isFriend(player, other) && MobRoles.of(other) != Role.GUARD : culprit == null || other instanceof Player || !MobRoles.areAtPeace(culprit, other);
	}
}
