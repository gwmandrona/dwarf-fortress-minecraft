package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Prediction;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.cubemob.AbstractCubeMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Bodies of beasts that a hunter can cut up. They stay for a while, but only if whoever killed them carries a skinning knife,
 * so nothing changes for anybody else.
 */
public final class Carcasses {
	/** What is left of a body. @param until game time at which it is gone */
	private record Body(Condition condition, int cuts, long until) {
		static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.xmap(Condition::valueOf, Condition::name).fieldOf("condition").forGetter(Body::condition),
			Codec.INT.fieldOf("cuts").forGetter(Body::cuts), Codec.LONG.fieldOf("until").forGetter(Body::until)).apply(i, Body::new));
	}

	private static final AttachmentType<Body> BODY = AttachmentRegistry.createPersistent(Hunt.id("carcass"), Body.CODEC);
	private static final int LASTS = 6_000, PAUSE = 8, PRACTICE = 25;
	/** More than this many bodies within some steps are too many. The oldest goes. */
	private static final int MOST = 12;
	private static final double CROWD = 24, KNOWING = 0.1;
	private static final double GREAT = 100;

	private static final java.util.Map<ServerPlayer, Long> CUT = new java.util.WeakHashMap<>();
	private static final int READS = 50;

	private Carcasses() {}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob beast && beast.level() instanceof ServerLevel level && beast.getKillCredit() instanceof ServerPlayer player) {
				if (Quarries.of(beast) instanceof Species kind && CreatureModule.isDfLevel(level) && Secrets.has(player, Secret.BEAST_LORE)) HuntersBook.study(player, kind, Bestiary.KILL);
				lay(level, beast, player, source);
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !(entity instanceof Mob beast) || beast.isAlive() || !player.getMainHandItem().is(Hunt.KNIFE)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer hunter) cut(hunter, beast);
			return InteractionResult.SUCCESS;
		});
	}

	private static boolean carriesKnife(Player player) { return player.getInventory().contains(stack -> stack.is(Hunt.KNIFE)); }

	private static void lay(ServerLevel level, Mob beast, ServerPlayer player, DamageSource source) {
		if (!CreatureModule.isDfLevel(level) || beast.isBaby() || !carriesKnife(player) || Loot.isWorthless(beast) || Companions.isCompanionOf(beast, player) || Necromancers.isServantOf(beast, player)
				// The large ones fall apart into smaller ones.
				|| beast instanceof AbstractCubeMob slime && slime.getSize() > 1) return;
		Species species = Quarries.of(beast);
		if (species == null) return;
		Condition condition = Condition.of(beast.getMaxHealth(), Wounds.blows(beast), beast.isOnFire() || source.is(DamageTypeTags.IS_FIRE), source.is(DamageTypeTags.IS_EXPLOSION), beast.hasEffect(MobEffects.POISON), Wounds.wasOpen(beast));
		beast.setAttached(BODY, new Body(condition, condition.cuts(beast.getMaxHealth()), level.getGameTime() + LASTS));
		beast.clearFire();
		List<Mob> others = new ArrayList<>(level.getEntitiesOfClass(Mob.class, beast.getBoundingBox().inflate(CROWD), other -> other != beast && other.hasAttached(BODY)));
		if (others.size() >= MOST) others.stream().min(java.util.Comparator.comparingLong(other -> other.getAttached(BODY).until())).ifPresent(oldest -> oldest.removeAttached(BODY));
	}

	/** True as long as a dead beast has to stay where it is. */
	public static boolean stays(LivingEntity beast) {
		Body body = beast.getAttached(BODY);
		return body != null && body.cuts() > 0 && beast.level().getGameTime() < body.until();
	}

	private static String title(Species species, Body body) { return body.condition().title() + " body of a " + species.title() + ", " + body.cuts() + (body.cuts() == 1 ? " cut" : " cuts") + " left"; }

	/** Tells somebody what they look at. */
	static void look(ServerPlayer player, Mob beast) {
		// What was just cut out is more interesting.
		if (player.level().getGameTime() - CUT.getOrDefault(player, 0L) > READS && beast.getAttached(BODY) instanceof Body body && Quarries.of(beast) instanceof Species species) player.sendOverlayMessage(Component.literal(title(species, body)));
	}

	/** Takes something out of a body. Whoever crouches goes for its finest part, and may spoil it. @return what it was, or an empty stack */
	static ItemStack cut(ServerPlayer player, Mob beast) {
		Body body = beast.getAttached(BODY);
		Species species = Quarries.of(beast);
		ItemStack knife = player.getMainHandItem();
		if (body == null || species == null || body.cuts() <= 0 || player.getCooldowns().isOnCooldown(knife)) return ItemStack.EMPTY;
		ServerLevel level = player.level();
		Bestiary book = HuntersBook.of(player);
		double luck = body.condition().luck() + PlayerSkills.of(player).bonus(Skill.HUNTER) + (book.knows(species, Fact.PARTS) ? KNOWING : 0);
		boolean fine = player.isCrouching() && species.finest() != null || species.common().isEmpty();
		Part part = !fine ? species.pick(level.getRandom()::nextInt) : level.getRandom().nextDouble() < luck ? species.finest() : null;
		Body left = new Body(body.condition(), body.cuts() - 1, body.until());
		beast.setAttached(BODY, left);
		player.getCooldowns().addCooldown(knife, PAUSE);
		CUT.put(player, level.getGameTime());
		knife.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
		level.playSound(null, beast.blockPosition(), part == null ? SoundEvents.SLIME_SQUISH : SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1, 0.7F);
		ItemStack taken = part == null ? ItemStack.EMPTY : new ItemStack(Hunt.item(part), fine || beast.getMaxHealth() < GREAT ? 1 : 2);
		if (!taken.isEmpty() && left.cuts() == 0 && Secrets.works(player, Secret.CLEAN_CUT, 3)) taken.grow(1);
		level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, taken.isEmpty() ? Items.REDSTONE : taken.getItem()), beast.getX(), beast.getY() + 0.3, beast.getZ(), 8, 0.2, 0.1, 0.2, 0.05);
		if (part == null) {
			player.sendOverlayMessage(Component.literal("You slip, and it is spoiled. " + title(species, left)));
		} else {
			player.sendOverlayMessage(Component.literal(part.title() + (taken.getCount() > 1 ? " x" + taken.getCount() : "") + ". " + title(species, left)));
			HuntersBook.change(player, b -> {
				List<Fact> learned = new ArrayList<>(b.study(species, Bestiary.BUTCHERED));
				boolean knew = b.knows(species, Fact.PARTS);
				b.took(species, part);
				if (!knew && b.knows(species, Fact.PARTS)) learned.add(Fact.PARTS);
				return HuntersBook.news(player, species, learned);
			});
			Progress.did(player, Milestone.BUTCHERED);
			player.getInventory().placeItemBackInInventory(taken.copy(), Prediction.SERVER_ONLY);
		}
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.HUNTER, PRACTICE);
		return taken;
	}
}
