package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.underworld.Fiend;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Those who keep watch in dungeons. They sleep until somebody comes near or makes a noise, and go back to sleep once everyone has left. */
public final class Warders {
	/** Followed by the id of the site. */
	private static final String TAG = "dfworlds.warder.";
	private static final String ASLEEP = "dfworlds.asleep", MASTER = "dfworlds.master", LORD = "dfworlds.tomb_lord", CALLED = "dfworlds.called";
	private static final double COMPANY = 0.4;

	private Warders() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && mob.entityTags().contains(LORD)) Megabeasts.crown(mob);
		});
	}

	// --- Bodies -------------------------------------------------------------------------------------------------------

	/** Weaker or stronger than usual, for a setting. */
	private static double might(Strength strength) {
		return switch (strength) {
			case LOW -> 0.7;
			case HIGH -> 1.35;
			default -> 1;
		};
	}

	/**
	 * One of those who stand in the rooms on the way. Null if Minecraft refuses.
	 *
	 * @param lord whom they serve, or null
	 */
	public static Mob spawnGuard(ServerLevel level, BlockPos pos, int site, Make make, int danger, Strength strength, HistoricalFigure lord, Random random) {
		Mob mob = switch (make) {
			case LOST -> NamedCreatures.spawnBandit(level, pos, null, lord == null ? Allegiance.NO_CIV : NamedCreatures.civilizationOf(lord), lord == null ? "HUMAN" : lord.race());
			case VAULT -> NamedCreatures.spawnFiend(level, pos, Fiend.REAVER, "bound demon");
			default -> undead(level, pos, make, danger, random);
		};
		if (mob == null) return null;
		if (make == Make.LOST) mob.setCustomName(Component.literal("Watcher"));
		mob.setPersistenceRequired();
		scale(mob, (0.8 + 0.1 * danger) * might(strength));
		settle(mob, site, false);
		return mob;
	}

	private static Mob undead(ServerLevel level, BlockPos pos, Make make, int danger, Random random) {
		boolean shoots = random.nextInt(3) == 0;
		EntityType<? extends Mob> type = make == Make.MAZE || shoots ? EntityTypes.SKELETON : EntityTypes.HUSK;
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) return null;
		if (mob instanceof Zombie zombie) zombie.setBaby(false);
		mob.setAttached(CreatureData.ROLE, Role.UNDEAD);
		mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shoots ? Items.BOW : danger >= 4 ? Items.IRON_SWORD : Items.STONE_SWORD));
		if (danger >= 3) wear(mob, EquipmentSlot.CHEST, Items.CHAINMAIL_CHESTPLATE);
		if (danger >= 4) wear(mob, EquipmentSlot.HEAD, Items.IRON_HELMET);
		mob.setDropChance(EquipmentSlot.MAINHAND, 0);
		mob.setCustomName(Component.literal(make == Make.MAZE ? "Lost Soul" : "Tomb Guard"));
		return level.addFreshEntity(mob) ? mob : null;
	}

	private static void wear(Mob mob, EquipmentSlot slot, Item item) {
		mob.setItemSlot(slot, new ItemStack(item));
		mob.setDropChance(slot, 0);
	}

	/** Whoever lies in the last crypt of a tomb. History has them dead, so this is only what is left of them. */
	public static Mob spawnLord(ServerLevel level, BlockPos pos, int site, String name, int danger, Strength strength) {
		Mob mob = EntityTypes.HUSK.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) return null;
		if (mob instanceof Zombie zombie) zombie.setBaby(false);
		mob.setAttached(CreatureData.ROLE, Role.UNDEAD);
		mob.addTag(LORD);
		mob.setCustomName(Component.literal(name));
		wear(mob, EquipmentSlot.HEAD, Items.GOLDEN_HELMET);
		wear(mob, EquipmentSlot.CHEST, Items.GOLDEN_CHESTPLATE);
		wear(mob, EquipmentSlot.MAINHAND, danger >= 4 ? Items.DIAMOND_AXE : Items.GOLDEN_SWORD);
		set(mob, Attributes.SCALE, 1.3);
		set(mob, Attributes.MAX_HEALTH, 60 + 30 * danger);
		set(mob, Attributes.ATTACK_DAMAGE, 5 + danger);
		set(mob, Attributes.KNOCKBACK_RESISTANCE, 0.6);
		set(mob, Attributes.FOLLOW_RANGE, 40);
		mob.setPersistenceRequired();
		scale(mob, might(strength));
		settle(mob, site, true);
		return level.addFreshEntity(mob) ? mob : null;
	}

	/** What a demon left behind to guard its name. It looks like a smaller kin of it. */
	public static Mob spawnServant(ServerLevel level, BlockPos pos, int site, DfWorld world, HistoricalFigure demon, String name, Strength strength) {
		Behemoth mob = Behemoth.TYPE.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) return null;
		Form form = null;
		for (int i = 1; i < 200 && (form == null || form.size() != Form.Size.GREAT || form.flies()); i++) {
			form = demon == null ? Forms.any(site * 977L + i) : Forms.of(world, demon.race().replaceAll("_\\d+$", "") + "_" + (90_000 + i), demon.id(), demon.spheres());
		}
		mob.setAttached(CreatureData.ROLE, Role.BEAST);
		mob.setForm(form);
		mob.setCustomName(Component.literal(name));
		mob.setPersistenceRequired();
		scale(mob, might(strength));
		settle(mob, site, true);
		return level.addFreshEntity(mob) ? mob : null;
	}

	private static void set(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) instance.setBaseValue(value);
	}

	private static void scale(Mob mob, double by) {
		AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH), damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
		if (health != null) health.setBaseValue(health.getBaseValue() * by);
		if (damage != null) damage.setBaseValue(damage.getBaseValue() * by);
		mob.setHealth(mob.getMaxHealth());
	}

	// --- Sleep --------------------------------------------------------------------------------------------------------

	/** Has a creature keep watch here from now on. It sleeps at first. */
	public static void settle(Mob mob, int site, boolean master) {
		mob.addTag(TAG + site);
		if (master) mob.addTag(MASTER);
		sleep(mob);
	}

	/** The site that it keeps watch in, or -1. */
	public static int siteOf(Entity entity) {
		for (String tag : entity.entityTags()) if (tag.startsWith(TAG)) return Integer.parseInt(tag.substring(TAG.length()));
		return -1;
	}

	public static boolean isMaster(Entity entity) { return entity.entityTags().contains(MASTER); }

	public static boolean isAsleep(Entity entity) { return entity.entityTags().contains(ASLEEP); }

	public static void sleep(Mob mob) {
		mob.addTag(ASLEEP);
		mob.setNoAi(true);
		mob.setTarget(null);
		mob.setHealth(mob.getMaxHealth());
	}

	/** @param players how many came. A master has more strength against several. */
	public static void wake(Mob mob, LivingEntity because, int players) {
		if (!mob.entityTags().contains(ASLEEP)) return;
		mob.removeTag(ASLEEP);
		mob.setNoAi(false);
		if (because != null && !(because instanceof ServerPlayer player && (player.isCreative() || player.isSpectator()))) mob.setTarget(because);
		if (!isMaster(mob) || !(mob.level() instanceof ServerLevel level)) return;
		AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
		if (health != null && players > 1) {
			health.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(CreatureData.id("company"), COMPANY * (players - 1),
				net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
			mob.setHealth(mob.getMaxHealth());
		}
		level.playSound(null, mob.blockPosition(), mob.entityTags().contains(LORD) ? SoundEvents.WITHER_SPAWN : SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2F, 0.7F);
	}

	/** Halfway through the fight, the lord of a tomb calls for help. True if that is now. */
	public static boolean calls(Mob lord) {
		if (!lord.entityTags().contains(LORD) || isAsleep(lord) || lord.entityTags().contains(CALLED) || lord.getHealth() > lord.getMaxHealth() / 2) return false;
		lord.addTag(CALLED);
		ServerLevel level = (ServerLevel) lord.level();
		level.playSound(null, lord.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 2, 0.6F);
		level.sendParticles(ParticleTypes.SOUL, lord.getX(), lord.getY(1), lord.getZ(), 40, 1.5, 1, 1.5, 0.05);
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(lord) > 20 || player.isCreative() || player.isSpectator()) continue;
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120));
			player.sendSystemMessage(Component.literal(lord.getName().getString() + " calls the dead of this place.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		return true;
	}

	/** Nothing holds them up any more. */
	public static void crumble(Mob mob) {
		if (mob.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.ASH, mob.getX(), mob.getY(0.5), mob.getZ(), 60, 0.4, 0.8, 0.4, 0.02);
			level.playSound(null, mob.blockPosition(), SoundEvents.SKELETON_DEATH, SoundSource.HOSTILE, 0.7F, 0.6F);
		}
		mob.discard();
	}

	/** Every one of this site that is loaded near here. */
	public static List<Mob> of(ServerLevel level, int site, net.minecraft.world.phys.AABB area) {
		return level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && m.entityTags().contains(TAG + site));
	}
}
