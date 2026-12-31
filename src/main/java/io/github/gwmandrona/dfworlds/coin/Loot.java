package io.github.gwmandrona.dfworlds.coin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.loot.Find;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.loot.Odds;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.smithing.Arsenal;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Troves;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/** What enemies leave behind besides Minecraft's own drops. {@link Odds} decides how often. */
public final class Loot {
	/** Kills count as one place this far around, in blocks, and for this long, in ticks. */
	private static final int NEAR = 24, RECENT = 12_000;
	private static final int BEAST_HEALTH = 100;

	/**
	 * @param dry  ticks of active play since the last exciting find
	 * @param last game time of the last kill
	 */
	private record Luck(long dry, long last) {
		static final Luck NONE = new Luck(0, 0);
		static final Codec<Luck> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("dry").forGetter(Luck::dry),
			Codec.LONG.fieldOf("last").forGetter(Luck::last)).apply(i, Luck::new));
	}

	private record Kill(ServerLevel level, BlockPos pos, long time) {
	}

	private static final AttachmentType<Luck> LUCK = AttachmentRegistry.create(Mint.id("luck"), builder -> builder.persistent(Luck.CODEC).copyOnDeath());
	private static final AttachmentType<Boolean> WORTHLESS = AttachmentRegistry.createPersistent(Mint.id("worthless"), Codec.BOOL);
	private static final Map<UUID, Deque<Kill>> KILLS = new HashMap<>();

	private Loot() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && mob.level() instanceof ServerLevel level && mob.getKillCredit() instanceof ServerPlayer player) {
				fell(level, mob, player, new Random(level.getRandom().nextLong()));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> KILLS.clear());
	}

	/** Mobs from spawners and eggs have nothing, or they would be the best way to get rich. */
	public static void markWorthless(Mob mob) {
		mob.setAttached(WORTHLESS, true);
	}

	/** True for one that {@link #markWorthless} was called for. */
	public static boolean isWorthless(Mob mob) { return mob.getAttachedOrElse(WORTHLESS, false); }

	/** For the next character. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(LUCK);
		KILLS.remove(player.getUUID());
	}

	private static void fell(ServerLevel level, Mob mob, ServerPlayer player, Random random) {
		if (!CreatureModule.isDfLevel(level) || !level.getGameRules().get(GameRules.MOB_DROPS) || !hasAnything(mob, player)) {
			return;
		}
		Role role = MobRoles.of(mob);
		boolean dangerous = role != Role.GRAZER && (role != null || mob instanceof Enemy);
		boolean named = Troves.isKnown(mob) || NamedCreatures.figureId(mob) >= 0;
		boolean great = role == Role.BEAST && mob.getMaxHealth() >= BEAST_HEALTH;
		double strength = Odds.strength(mob.getMaxHealth(), dangerous, named, great), share = Odds.share(kills(level, mob.blockPosition(), player));
		long now = level.getGameTime();
		Luck luck = player.getAttachedOrElse(LUCK, Luck.NONE);
		long dry = luck.dry() + Odds.active(now - luck.last());
		Tier tier = Odds.roll(strength, dry, share, random);
		player.setAttached(LUCK, new Luck(tier != null && tier.isExciting() ? 0 : dry, now));
		if (tier != null) {
			drop(level, mob.position().add(0, 0.5, 0), player, find(level, player, mob.blockPosition(), tier, foe(mob), random), tier);
		}
		int coins = hasPockets(role) ? Odds.pocket(strength, share, random) : 0;
		for (ItemStack stack : Money.stacks(coins, Troves.people(level, MobRoles.civilizationOf(mob)))) {
			mob.spawnAtLocation(level, stack);
		}
	}

	private static boolean hasAnything(Mob mob, ServerPlayer player) {
		return !isWorthless(mob) && !mob.isBaby() && !(mob instanceof AbstractVillager)
			&& MobRoles.of(mob) != Role.CITIZEN && MobRoles.of(mob) != Role.GUARD && !(mob instanceof TamableAnimal pet && pet.isTame())
			&& !Companions.isCompanionOf(mob, player) && !Necromancers.isServantOf(mob, player);
	}

	private static boolean hasPockets(Role role) {
		return role == Role.GOBLIN || role == Role.BANDIT || role == Role.SOLDIER || role == Role.UNDEAD || role == Role.KOBOLD || role == Role.TRIBESMAN;
	}

	private static String foe(Mob mob) {
		return mob.hasCustomName() ? mob.getCustomName().getString() : Names.withArticle(mob.getType().getDescription().getString().toLowerCase(Locale.ROOT));
	}

	/** How many this player killed around here lately, with this one. */
	private static int kills(ServerLevel level, BlockPos pos, ServerPlayer player) {
		Deque<Kill> all = KILLS.computeIfAbsent(player.getUUID(), k -> new ArrayDeque<>());
		long now = level.getGameTime();
		all.removeIf(k -> now - k.time() > RECENT || k.time() > now);
		all.add(new Kill(level, pos, now));
		return (int) all.stream().filter(k -> k.level() == level && k.pos().closerThan(pos, NEAR)).count();
	}

	/** Something of this tier. Also written into history if there is only one. */
	public static ItemStack find(ServerLevel level, ServerPlayer player, BlockPos pos, Tier tier, String foe, Random random) {
		if (tier == Tier.UNIQUE) {
			ItemStack relic = Troves.unique(level, player, foe, random).orElse(null);
			if (relic != null) {
				return relic;
			}
			tier = Tier.STORIED;
		}
		return stack(level, pos, Finder.of(tier, random), random);
	}

	/** Makes what was found. @param pos whatever has a past has it from near here */
	public static ItemStack stack(ServerLevel level, BlockPos pos, Find find, Random random) {
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(find.item())), find.count());
		if (find.quality() != Quality.ORDINARY) {
			Workmanship.mark(stack, find.quality(), "");
		}
		if (!find.enchantments().isEmpty()) {
			var known = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			ItemEnchantments.Mutable all = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
			find.enchantments().forEach((id, strength) -> all.set(known.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(id))), strength));
			stack.set(DataComponents.ENCHANTMENTS, all.toImmutable());
		}
		Arsenal.enrich(level, stack, find.tier(), find.name(), random);
		Arsenal.perhapsRuned(level, stack, find.tier(), random);
		if (find.name().isEmpty()) {
			// Plain things have to stack with others of their kind.
			if (stack.getMaxStackSize() == 1) {
				stack.set(DataComponents.RARITY, find.tier() == Tier.FINE ? Rarity.UNCOMMON : Rarity.RARE);
			}
			return stack;
		}
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(find.name()).withStyle(style -> style.withItalic(false)));
		stack.set(DataComponents.RARITY, Rarity.EPIC);
		List<Component> lore = new ArrayList<>();
		Troves.lines(Troves.past(level, pos, random).orElse("Nobody remembers who carried it.")).forEach(line -> lore.add(Component.literal(line)));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	/** Whatever is worth a shout can be seen from afar, and does not vanish. */
	private static void drop(ServerLevel level, Vec3 at, ServerPlayer player, ItemStack stack, Tier tier) {
		ItemEntity lying = new ItemEntity(level, at.x, at.y, at.z, stack);
		lying.setDefaultPickUpDelay();
		if (tier.isExciting()) {
			lying.setUnlimitedLifetime();
			lying.setGlowingTag(true);
			lying.setCustomName(stack.getHoverName());
			lying.setCustomNameVisible(true);
			level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.5, at.z, 25, 0.3, 0.6, 0.3, 0.03);
			level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, tier == Tier.RARE ? 1.4F : 1);
			player.sendSystemMessage(Component.literal(tier.title() + ": ").withStyle(ChatFormatting.GOLD).append(stack.getDisplayName())
				.append(Component.literal(stack.getCount() > 1 ? " x" + stack.getCount() : "")));
		}
		level.addFreshEntity(lying);
	}

	/** For the command, and for tests. Drops something of this tier in front of the player. */
	public static ItemStack tryOut(ServerPlayer player, Tier tier) {
		ServerLevel level = player.level();
		ItemStack stack = find(level, player, player.blockPosition(), tier, "an enemy", new Random(level.getRandom().nextLong()));
		drop(level, player.position().add(player.getLookAngle().multiply(2, 0, 2)).add(0, 0.5, 0), player, stack, tier);
		return stack;
	}
}
