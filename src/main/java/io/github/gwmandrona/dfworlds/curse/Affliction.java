package io.github.gwmandrona.dfworlds.curse;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * A curse on a player. A werebeast's bite makes one of its kind, who turns under every full moon. A vampire's blood makes a
 * vampire, who is strong and lives on blood alone. Both last through death, until a golden apple eaten in weakness ends them.
 */
public final class Affliction {
	private static final int SECOND = 20;
	private static final int CHECK_TICKS = 10;
	private static final int LASH_TICKS = 30;
	private static final double LASH_RANGE = 2.5, GUARD_RANGE = 24;
	private static final float CLAWS = 7;
	private static final int BLOOD_FOOD = 6;
	private static final float BLOOD_SATURATION = 4, BLOOD_LOST = 6;
	private static final int STARVING = 6;
	private static final float BURN = 2;
	public static final int BLOOD_RED = 0x8A0303;
	private static final String BLOOD_NAME = "Vampire's Blood";
	private static final String CURE = "They say that a golden apple ends any curse, if you eat it while a potion of weakness has hold of you.";

	/** @param beast what they turn into, or empty for a vampire */
	private record Curse(Optional<WereKind> beast) {
		static final Codec<Curse> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.xmap(WereKind::valueOf, WereKind::name).optionalFieldOf("beast").forGetter(Curse::beast)
		).apply(i, Curse::new));
	}

	private static final AttachmentType<Curse> CURSE =
		AttachmentRegistry.create(id("curse"), builder -> builder.persistent(Curse.CODEC).copyOnDeath());

	/** Who is in the shape of a beast now, by when it last lashed out. */
	private static final Map<UUID, Long> CHANGED = new HashMap<>();
	/** The last full moon that each player was warned of. */
	private static final Map<UUID, Long> WARNED = new HashMap<>();

	private Affliction() {
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK_TICKS != 0) {
				return;
			}
			if (CreatureModule.isDfLevel(level) && !Underworld.is(level)) {
				List.copyOf(level.players()).forEach(player -> check(level, player));
			} else {
				// No moon shines there.
				level.players().forEach(Affliction::turnBack);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			CHANGED.remove(handler.player.getUUID());
			WARNED.remove(handler.player.getUUID());
		});
		EntitySleepEvents.ALLOW_SLEEPING.register((player, bed) ->
			beastOf(player).isPresent() && player.level() instanceof ServerLevel level && StoryModule.hasWerebeasts(level) && Moon.isFullOn(Moon.day(level.getDefaultClockTime()))
				? new Player.BedSleepingProblem(Component.literal("Your blood is boiling. There will be no sleep under this moon.")) : null);
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer vampire && hand == InteractionHand.MAIN_HAND && vampire.isShiftKeyDown() && vampire.getMainHandItem().isEmpty()
					&& isVampire(vampire) && entity instanceof LivingEntity victim && canDrinkFrom(victim)) {
				drink(vampire, victim);
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}

	// --- Who is cursed -----------------------------------------------------------------------------------------------

	private static Optional<WereKind> beastOf(LivingEntity who) {
		Curse curse = who.getAttached(CURSE);
		return curse == null ? Optional.empty() : curse.beast();
	}

	public static boolean isVampire(LivingEntity who) {
		return who.hasAttached(CURSE) && beastOf(who).isEmpty();
	}

	/** True for a player in the shape of a beast. */
	public static boolean isChanged(ServerPlayer player) {
		return CHANGED.containsKey(player.getUUID());
	}

	/** The walking dead pass over those who are no more alive than they are. */
	public static boolean isBloodless(LivingEntity who) {
		return isVampire(who) || who.entityTags().contains(Curses.MASK_TAG);
	}

	/** "vampire", "werewolf" or nothing, for the journal. */
	public static String title(ServerPlayer player) {
		return isVampire(player) ? "vampire" : beastOf(player).map(WereKind::title).orElse("");
	}

	/** What a werebeast with a body of its own is. */
	public static WereKind kindOf(Mob beast) {
		return switch (BuiltInRegistries.ENTITY_TYPE.getKey(beast.getType()).getPath()) {
			case "wolf" -> WereKind.WEREWOLF;
			case "polar_bear" -> WereKind.WEREBEAR;
			default -> WereKind.WEREBOAR;
		};
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerPlayer player) {
		turnBack(player);
		player.removeAttached(CURSE);
		WARNED.remove(player.getUUID());
	}

	// --- How it begins and ends --------------------------------------------------------------------------------------

	public static void bite(ServerPlayer player, WereKind kind) {
		// Whoever is cursed already has nothing left to lose.
		if (player.hasAttached(CURSE)) {
			return;
		}
		player.setAttached(CURSE, new Curse(Optional.of(kind)));
		tell(player, "The bite burns like fire. You are cursed: when the moon is full, you will turn into a " + kind.title() + ".", ChatFormatting.RED);
		tell(player, CURE, ChatFormatting.GRAY);
	}

	/** What a slain vampire leaves behind. */
	public static ItemStack blood() {
		ItemStack bottle = new ItemStack(Items.HONEY_BOTTLE);
		bottle.set(DataComponents.CUSTOM_NAME, Component.literal(BLOOD_NAME));
		bottle.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("potion"));
		bottle.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(BLOOD_RED), List.of(), Optional.empty()));
		bottle.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.POTION_CONTENTS, true));
		return bottle;
	}

	/** Called for everything anyone eats or drinks. */
	public static void consumed(LivingEntity who, ItemStack what) {
		if (!(who instanceof ServerPlayer player) || !CreatureModule.isDfLevel(player.level())) {
			return;
		}
		Component name = what.get(DataComponents.CUSTOM_NAME);
		if (what.is(Items.HONEY_BOTTLE) && name != null && name.getString().equals(BLOOD_NAME) && !isVampire(player)) {
			end(player);
			player.setAttached(CURSE, new Curse(Optional.empty()));
			tell(player, "Your heart stops, and you do not miss it. You are a vampire now: strong, quick, and at home in the dark. The dead will let you pass.", ChatFormatting.RED);
			tell(player, "Food is ashes to you. Crouch with an empty hand and use a sleeping person or an animal to drink. Do not be seen.", ChatFormatting.GRAY);
			tell(player, CURE, ChatFormatting.GRAY);
		} else if ((what.is(Items.GOLDEN_APPLE) || what.is(Items.ENCHANTED_GOLDEN_APPLE)) && player.hasEffect(MobEffects.WEAKNESS) && player.hasAttached(CURSE)) {
			end(player);
			player.level().playSound(null, player.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 1, 1);
			tell(player, "The curse is broken. You are yourself again.", ChatFormatting.GREEN);
		}
	}

	private static void end(ServerPlayer player) {
		turnBack(player);
		weaken(player);
		player.removeAttached(CURSE);
	}

	// --- What it does ------------------------------------------------------------------------------------------------

	private static void check(ServerLevel level, ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		WereKind kind = beastOf(player).orElse(null);
		long clock = level.getDefaultClockTime();
		if (kind != null && StoryModule.hasWerebeasts(level) && Moon.isFullNow(clock)) {
			if (!isChanged(player)) {
				turn(level, player, kind);
			}
			rage(level, player);
			return;
		}
		turnBack(player);
		if (kind != null) {
			long day = Moon.day(clock);
			if (StoryModule.hasWerebeasts(level) && Moon.isFullOn(day) && Math.floorMod(clock, (long) Moon.DAY) < Moon.DUSK
					&& !Long.valueOf(day).equals(WARNED.put(player.getUUID(), day))) {
				tell(player, "The moon will be full tonight. Get away from everyone you do not want to hurt.", ChatFormatting.RED);
			}
		} else if (isVampire(player)) {
			modify(player, Attributes.ATTACK_DAMAGE, "vampire", 3, AttributeModifier.Operation.ADD_VALUE);
			modify(player, Attributes.MOVEMENT_SPEED, "vampire", 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
			give(player, MobEffects.NIGHT_VISION, 0);
			give(player, MobEffects.WATER_BREATHING, 0);
			if (player.getFoodData().getFoodLevel() <= STARVING) {
				give(player, MobEffects.SLOWNESS, 0);
				give(player, MobEffects.MINING_FATIGUE, 0);
			}
		}
	}

	private static void weaken(ServerPlayer player) {
		remove(player, Attributes.ATTACK_DAMAGE, "vampire");
		remove(player, Attributes.MOVEMENT_SPEED, "vampire");
	}

	private static void turn(ServerLevel level, ServerPlayer player, WereKind kind) {
		CHANGED.put(player.getUUID(), level.getGameTime());
		player.setHealth(player.getMaxHealth());
		if (player.isSleeping()) {
			player.stopSleeping();
		}
		level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 30, 0.5, 0.7, 0.5, 0.03);
		level.playSound(null, player.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1, 1.4F);
		tell(player, "The moon calls, and you answer. You are a " + kind.title() + " until dawn. Your claws take whatever comes near.", ChatFormatting.RED);
	}

	private static void rage(ServerLevel level, ServerPlayer player) {
		modify(player, Attributes.SCALE, "werebeast", 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		modify(player, Attributes.STEP_HEIGHT, "werebeast", 0.5, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.ATTACK_DAMAGE, "werebeast", 6, AttributeModifier.Operation.ADD_VALUE);
		modify(player, Attributes.MOVEMENT_SPEED, "werebeast", 0.35, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		give(player, MobEffects.NIGHT_VISION, 0);
		give(player, MobEffects.REGENERATION, 0);
		give(player, MobEffects.JUMP_BOOST, 1);
		long now = level.getGameTime();
		if (now - CHANGED.get(player.getUUID()) >= LASH_TICKS) {
			level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(LASH_RANGE), m -> isPrey(player, m)).stream()
				.min(Comparator.comparingDouble(player::distanceToSqr)).ifPresent(prey -> {
					CHANGED.put(player.getUUID(), now);
					player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
					prey.hurtServer(level, level.damageSources().playerAttack(player), CLAWS);
				});
		}
		// Guards know a monster when they see one.
		for (Mob guard : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(GUARD_RANGE), m -> m.isAlive() && m.getTarget() == null
				&& (MobRoles.of(m) == Role.GUARD || MobRoles.of(m) == Role.SOLDIER) && m.hasLineOfSight(player))) {
			Challenge.call(player, MobRoles.civilizationOf(guard));
			guard.setTarget(player);
		}
	}

	/** Even a beast knows its own. */
	private static boolean isPrey(ServerPlayer player, Mob mob) {
		return mob.isAlive() && !mob.isInvulnerable() && !Companions.isTravelling(mob) && !(mob instanceof TamableAnimal pet && pet.isTame())
			&& !mob.hasPassenger(player) && player.hasLineOfSight(mob);
	}

	private static void turnBack(ServerPlayer player) {
		if (CHANGED.remove(player.getUUID()) == null) {
			return;
		}
		Challenge.forgive(player);
		remove(player, Attributes.SCALE, "werebeast");
		remove(player, Attributes.STEP_HEIGHT, "werebeast");
		remove(player, Attributes.ATTACK_DAMAGE, "werebeast");
		remove(player, Attributes.MOVEMENT_SPEED, "werebeast");
		tell(player, "You are yourself again, and there is blood under your nails.", ChatFormatting.GRAY);
	}

	private static boolean canDrinkFrom(LivingEntity victim) {
		return victim.isAlive() && (victim instanceof Villager person ? person.isSleeping() && !person.isBaby() : MobRoles.of(victim) == Role.GRAZER);
	}

	private static void drink(ServerPlayer vampire, LivingEntity victim) {
		ServerLevel level = vampire.level();
		if (!vampire.getFoodData().needsFood()) {
			vampire.sendOverlayMessage(Component.literal("You are not thirsty."));
			return;
		}
		// Their sleep is too deep to wake from this, but too much of it kills.
		if (!victim.hurtServer(level, level.damageSources().magic(), BLOOD_LOST)) {
			return;
		}
		vampire.getFoodData().eat(BLOOD_FOOD, BLOOD_SATURATION / BLOOD_FOOD);
		level.sendParticles(new DustParticleOptions(BLOOD_RED, 1), victim.getX(), victim.getY() + 0.5, victim.getZ(), 12, 0.3, 0.2, 0.3, 0);
		level.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 0.5F, 0.7F);
		Crime.drankFrom(vampire, victim);
	}

	/** Gives how much a blow really hurts: a werebeast cannot stand its metal. */
	public static float damageTo(LivingEntity victim, DamageSource source, float damage) {
		WereKind kind = victim instanceof Mob mob && mob.entityTags().contains(Curses.WERE_TAG) ? kindOf(mob)
			: victim instanceof ServerPlayer player && isChanged(player) ? beastOf(player).orElse(null) : null;
		ItemStack weapon = kind == null ? null : source.getWeaponItem();
		boolean burns = weapon != null && (kind.weakness().isMadeInto(BuiltInRegistries.ITEM.getKey(weapon.getItem()).getPath()) || Cast.metalsOf(weapon).contains(kind.weakness().word()));
		if (burns && victim.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.LAVA, victim.getX(), victim.getY() + victim.getBbHeight() / 2, victim.getZ(), 6, 0.3, 0.3, 0.3, 0);
		}
		return burns ? damage * BURN : damage;
	}

	private static void give(ServerPlayer player, Holder<MobEffect> effect, int strength) {
		// Long enough that night vision does not flicker.
		player.addEffect(new MobEffectInstance(effect, 15 * SECOND, strength, true, false));
	}

	private static void modify(ServerPlayer player, Holder<Attribute> attribute, String name, double amount, AttributeModifier.Operation how) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance != null && !instance.hasModifier(id(name))) {
			instance.addTransientModifier(new AttributeModifier(id(name), amount, how));
		}
	}

	private static void remove(ServerPlayer player, Holder<Attribute> attribute, String name) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(id(name));
		}
	}

	private static void tell(ServerPlayer player, String line, ChatFormatting color) {
		player.sendSystemMessage(Component.literal(line).withStyle(color));
	}
}
