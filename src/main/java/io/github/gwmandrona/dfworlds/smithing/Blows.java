package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.loot.Odds;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.Troves;
import java.util.Comparator;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What kinds of weapons and the traits of weapons and armor do in a fight. */
public final class Blows {
	private static final TagKey<Item> DAGGERS = tag("daggers"), GREATSWORDS = tag("greatswords"), HAMMERS = tag("war_hammers"), HALBERDS = tag("halberds"), FLAILS = tag("flails");
	/** The three ways to strike. */
	public static final TagKey<Item> CUTTING = tag("cutting"), PIERCING = tag("piercing"), CRUSHING = tag("crushing");
	/** A dagger in the back of somebody who does not expect it. */
	private static final float STAB = 2.5F;
	/** The share of armor that a hammer does not care about. */
	private static final double CRUSH = 0.4;
	private static final double MOST_PIERCED = 0.85;
	private static final float WILDEST = 1.6F, WEAKEST = 0.6F;
	private static final double SPARK_REACH = 4;
	private static final float SPARK = 4;
	private static final int STAGGER = 30;

	private Blows() {
	}

	private static TagKey<Item> tag(String name) {
		return TagKey.create(Registries.ITEM, Metals.id(name));
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, base, taken, blocked) -> {
			if (taken > 0 && !blocked && victim.level() instanceof ServerLevel level && isBlow(source) && source.getEntity() instanceof LivingEntity attacker) {
				landed(level, attacker, victim, source.getWeaponItem(), taken);
				answered(level, attacker, victim, base);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (victim.level() instanceof ServerLevel level && source.getEntity() instanceof LivingEntity killer && killer != victim) {
				killed(level, killer, victim, source);
			}
		});
		UseItemCallback.EVENT.register((player, level, hand) -> hand == InteractionHand.OFF_HAND && isTwoHanded(player.getMainHandItem()) && player.getOffhandItem().has(DataComponents.BLOCKS_ATTACKS)
			? InteractionResult.FAIL : InteractionResult.PASS);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(player -> mend(player, server.getTickCount() / 20));
			}
		});
	}

	// --- Kinds -----------------------------------------------------------------------------------------------------------

	static boolean isDagger(ItemStack weapon) {
		return weapon.is(DAGGERS);
	}

	/** Heavy and blunt, so practice with one helps with the others. */
	public static boolean isBlunt(ItemStack weapon) {
		return weapon.is(HAMMERS) || weapon.is(FLAILS);
	}

	/** A long shaft with an axe at its end. */
	public static boolean isHalberd(ItemStack weapon) {
		return weapon.is(HALBERDS);
	}

	/** Small and sharp. */
	public static boolean isBlade(ItemStack weapon) {
		return weapon.is(DAGGERS) || weapon.is(GREATSWORDS);
	}

	static boolean isTwoHanded(ItemStack weapon) {
		return weapon.is(GREATSWORDS) || weapon.is(HALBERDS);
	}

	public static boolean goesAroundShields(ItemStack weapon) {
		return weapon != null && weapon.is(FLAILS);
	}

	/** Whom traits and pasts take somebody for. */
	public static Foe foe(LivingEntity entity) {
		Role role = MobRoles.of(entity);
		if (entity.is(EntityTypeTags.UNDEAD) || role == Role.UNDEAD || entity.entityTags().contains(Curses.WERE_TAG) || entity.entityTags().contains(NamedCreatures.FIEND_TAG)) {
			return Foe.DEAD;
		}
		if (role == null) {
			return entity instanceof Player || entity instanceof AbstractVillager || entity.is(EntityTypeTags.ILLAGER) ? Foe.ARMED : entity instanceof AbstractGolem || !(entity instanceof Mob) ? Foe.OTHER : Foe.BEAST;
		}
		return switch (role) {
			case TROLL, WAR_ANIMAL, BEAST, PREDATOR, GRAZER -> Foe.BEAST;
			default -> Foe.ARMED;
		};
	}

	// --- Damage ----------------------------------------------------------------------------------------------------------

	/** Only what a hand strikes with what is in it. Thorns, sparks and arrows are none. */
	public static boolean isBlow(DamageSource source) {
		return source.getWeaponItem() != null && source.getDirectEntity() == source.getEntity()
			&& (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO) || source.is(DamageTypes.SPEAR) || source.is(DamageTypes.MACE_SMASH));
	}

	/** Called before armor and shields. */
	public static float damageTo(LivingEntity victim, DamageSource source, float damage) {
		if (damage <= 0 || Float.isInfinite(damage) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return damage;
		}
		LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
		if (attacker != null && isBlow(source)) {
			damage = strike(attacker, victim, source.getWeaponItem(), damage);
		}
		double spared = source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION) ? Traits.worn(victim, Trait.SEARING) : 0;
		Trait against = attacker == null || attacker == victim ? null : foe(attacker).bane();
		if (against != null) {
			spared += Traits.worn(victim, against);
		}
		return damage * (float) (1 - spared / 100);
	}

	private static float strike(LivingEntity attacker, LivingEntity victim, ItemStack weapon, float damage) {
		// A hasty blow, or one that only grazes somebody, has only its share of what a trait adds.
		double full = attacker.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) : damage;
		double share = full <= 0 ? 1 : Math.min(1, damage / full);
		if (weapon.is(FLAILS)) {
			damage *= WEAKEST + attacker.getRandom().nextFloat() * (WILDEST - WEAKEST);
		}
		boolean unnoticed = isUnnoticed(attacker, victim);
		if (unnoticed && weapon.is(DAGGERS)) {
			damage *= STAB;
			if (attacker instanceof ServerPlayer player) {
				player.crit(victim);
			}
		}
		Trait bane = foe(victim).bane();
		double more = bane == null ? 0 : bane.onWeapon(Traits.level(weapon, bane));
		if (unnoticed) {
			more += Trait.QUIET.onWeapon(Traits.level(weapon, Trait.QUIET));
		}
		damage += (float) (more * share);
		double pierced = Trait.KEEN.onWeapon(Traits.level(weapon, Trait.KEEN)) / 100 + (weapon.is(HAMMERS) ? CRUSH : 0);
		return pierced <= 0 ? damage : (float) (damage * pierce(victim, damage, Math.min(MOST_PIERCED, pierced)));
	}

	/** By how much more a blow has to be so that this share of the armor does not count. */
	public static double pierce(LivingEntity victim, double damage, double share) {
		double armor = victim.getArmorValue(), toughness = 2 + victim.getAttributeValue(Attributes.ARMOR_TOUGHNESS) / 4;
		double absorbed = Math.clamp(armor - damage / toughness, armor * 0.2, 20) / 25;
		return (1 - absorbed * (1 - share)) / (1 - absorbed);
	}

	/** From behind, or before they know what is coming. */
	static boolean isUnnoticed(LivingEntity attacker, LivingEntity victim) {
		if (victim instanceof Mob mob && mob.getTarget() != attacker && mob.getLastHurtByMob() != attacker) {
			return true;
		}
		Vec3 there = attacker.position().subtract(victim.position()).multiply(1, 0, 1).normalize();
		Vec3 look = Vec3.directionFromRotation(0, victim.getYHeadRot());
		return there.dot(look) < -0.35;
	}

	// --- What follows a blow -----------------------------------------------------------------------------------------------

	private static void landed(ServerLevel level, LivingEntity attacker, LivingEntity victim, ItemStack weapon, float taken) {
		int thirsty = Traits.level(weapon, Trait.THIRSTY), searing = Traits.level(weapon, Trait.SEARING), wintry = Traits.level(weapon, Trait.WINTRY), stormy = Traits.level(weapon, Trait.STORMY);
		if (thirsty > 0) {
			attacker.heal((float) (taken * Trait.THIRSTY.onWeapon(thirsty) / 100));
		}
		if (searing > 0) {
			victim.igniteForSeconds((float) Trait.SEARING.onWeapon(searing));
		}
		if (wintry > 0) {
			slow(attacker, victim, (int) (20 * Trait.WINTRY.onWeapon(wintry)), 1);
		}
		if (weapon.is(HAMMERS)) {
			slow(attacker, victim, STAGGER, 3);
		}
		if (stormy > 0 && attacker instanceof ServerPlayer player && level.getRandom().nextFloat() * 100 < Trait.STORMY.onWeapon(stormy)) {
			level.getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(SPARK_REACH), other -> other != victim && other.isAlive() && isAgainst(other, player)).stream()
				.min(Comparator.comparingDouble(victim::distanceToSqr)).ifPresent(other -> spark(level, victim, player, other));
		}
		if (attacker instanceof Player player && attacker.getAttributeValue(Attributes.ATTACK_SPEED) > 2) {
			// Without this, quick blows would fall into the half second in which nobody can be hurt again.
			victim.damageCooldownTime = Math.min(victim.damageCooldownTime, 9 + (int) (20 / player.getAttributeValue(Attributes.ATTACK_SPEED)));
		}
	}

	private static void slow(LivingEntity attacker, LivingEntity victim, int ticks, int amplifier) {
		victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, amplifier), attacker);
	}

	private static boolean isAgainst(Mob mob, ServerPlayer player) {
		return (mob.getTarget() == player || mob instanceof Enemy && !MobRoles.isAssigned(mob)) && !Companions.isCompanionOf(mob, player);
	}

	private static void spark(ServerLevel level, LivingEntity from, LivingEntity owner, LivingEntity to) {
		Vec3 start = from.getBoundingBox().getCenter(), way = to.getBoundingBox().getCenter().subtract(start);
		for (int i = 0; i <= 12; i++) {
			Vec3 at = start.add(way.scale(i / 12.0));
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.01);
		}
		level.playSound(null, to.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), owner.getSoundSource(), 0.25F, 2);
		to.hurtServer(level, level.damageSources().indirectMagic(owner, owner), SPARK);
	}

	/** What armor does to whoever strikes it. */
	private static void answered(ServerLevel level, LivingEntity attacker, LivingEntity victim, float base) {
		double keen = Traits.worn(victim, Trait.KEEN), wintry = Traits.worn(victim, Trait.WINTRY), stormy = Traits.worn(victim, Trait.STORMY);
		if (keen > 0) {
			attacker.hurtServer(level, level.damageSources().thorns(victim), (float) keen);
		}
		if (wintry > 0) {
			slow(victim, attacker, (int) (20 * wintry), 0);
		}
		if (stormy > 0 && level.getRandom().nextFloat() * 100 < stormy) {
			spark(level, victim, victim, attacker);
		}
		if (victim instanceof ServerPlayer player && isWorthTelling(attacker)) {
			for (EquipmentSlot slot : Traits.ARMOR) {
				ItemStack worn = player.getItemBySlot(slot);
				if (worn.is(Forge.METALWORK)) {
					Chronicle.write(level, player, worn, past -> past.withstood(foe(attacker), base, Legends.nameOf(player), year(level)));
				}
			}
		}
	}

	// --- Kills -----------------------------------------------------------------------------------------------------------

	private static void killed(ServerLevel level, LivingEntity killer, LivingEntity victim, DamageSource source) {
		ItemStack weapon = isBlow(source) ? source.getWeaponItem() : ItemStack.EMPTY;
		killer.heal((float) (Traits.worn(killer, Trait.THIRSTY) + Trait.THIRSTY.onWeapon(Traits.level(weapon, Trait.THIRSTY)) / 10));
		if (killer instanceof ServerPlayer player) {
			double wise = Traits.worn(player, Trait.WISE) + Trait.WISE.onWeapon(Traits.level(weapon, Trait.WISE));
			int more = victim instanceof Player ? 0 : (int) Math.ceil(victim.getExperienceReward(level, player) * wise / 100);
			if (more > 0) {
				ExperienceOrb.award(level, victim.position(), more);
			}
		}
		if (weapon.is(Forge.METALWORK) && isWorthTelling(victim) && hasName(killer)) {
			Chronicle.write(level, killer, weapon, past -> past.slew(foe(victim), strength(victim), fame(victim), nameOf(killer), year(level)));
		}
	}

	private static boolean isWorthTelling(LivingEntity entity) {
		return entity instanceof Player || isDangerous(entity) && !(entity instanceof Mob mob && Loot.isWorthless(mob));
	}

	private static boolean isDangerous(LivingEntity entity) {
		Role role = MobRoles.of(entity);
		return role != Role.GRAZER && (role != null || entity instanceof Enemy);
	}

	/** Nobody tells of what a nameless soldier did. */
	private static boolean hasName(LivingEntity entity) {
		return entity instanceof ServerPlayer || entity instanceof Mob mob && entity.hasCustomName() && isFamous(mob);
	}

	private static boolean isFamous(LivingEntity entity) {
		return Troves.isKnown(entity) || entity instanceof Mob mob && NamedCreatures.figureId(mob) >= 0;
	}

	private static double strength(LivingEntity victim) {
		return Odds.strength(victim.getMaxHealth(), true, false, false);
	}

	private static String fame(LivingEntity victim) {
		return victim instanceof ServerPlayer || isFamous(victim) ? nameOf(victim) : "";
	}

	private static String nameOf(LivingEntity entity) {
		return entity instanceof ServerPlayer player ? Legends.nameOf(player) : entity.getName().getString();
	}

	private static int year(ServerLevel level) {
		return StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).map(StoryLevel::year).orElse(1);
	}

	/** Things that mend themselves do so while somebody has them on. */
	private static void mend(ServerPlayer player, int second) {
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack stack = player.getItemBySlot(slot);
			int level = stack.isDamaged() ? Traits.level(stack, Trait.LIVING) : 0;
			if (level > 0 && second % (int) Trait.LIVING.onWeapon(level) == 0) {
				stack.setDamageValue(stack.getDamageValue() - 1);
			}
		}
	}
}
