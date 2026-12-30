package io.github.gwmandrona.dfworlds.injury;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.LegendaryBeast;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/**
 * Lasting wounds for players and their companions, for worlds that turn them on. While the setting is off nobody has
 * wounds, and nothing here changes anything.
 */
public final class Injuries {
	public static final GameRule<Boolean> INJURIES = GameRuleBuilder.forBoolean(false).category(GameRuleCategory.PLAYER)
		.buildAndRegister(id("injuries"));

	private static final Codec<Wound> WOUND_CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.xmap(BodyPart::valueOf, BodyPart::name).fieldOf("part").forGetter(Wound::part),
		Codec.STRING.xmap(Wound.Kind::valueOf, Wound.Kind::name).fieldOf("kind").forGetter(Wound::kind),
		Codec.INT.fieldOf("heals_in").forGetter(Wound::healsIn),
		Codec.INT.fieldOf("bleeds_for").forGetter(Wound::bleedsFor),
		Codec.BOOL.fieldOf("treated").forGetter(Wound::treated)
	).apply(instance, Wound::new));
	private static final StreamCodec<RegistryFriendlyByteBuf, Wounds> STREAM_CODEC = StreamCodec.of((buffer, wounds) -> {
		buffer.writeVarInt(wounds.list().size());
		for (Wound wound : wounds.list()) {
			buffer.writeEnum(wound.part());
			buffer.writeEnum(wound.kind());
			buffer.writeVarInt(wound.healsIn());
			buffer.writeVarInt(wound.bleedsFor());
			buffer.writeBoolean(wound.treated());
		}
	}, buffer -> {
		List<Wound> list = new ArrayList<>();
		for (int left = buffer.readVarInt(); left > 0; left--) {
			list.add(new Wound(buffer.readEnum(BodyPart.class), buffer.readEnum(Wound.Kind.class), buffer.readVarInt(),
				buffer.readVarInt(), buffer.readBoolean()));
		}
		return new Wounds(list);
	});

	/** Every player has this while the setting is on, even without a wound. Others only while wounded. Death clears it. */
	private static final AttachmentType<Wounds> WOUNDS = AttachmentRegistry.create(id("wounds"), builder -> builder
		.persistent(WOUND_CODEC.listOf().xmap(Wounds::new, Wounds::list))
		.syncWith(STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private static final Identifier LEGS = id("wounded_legs");
	private static final Identifier ARM = id("wounded_arm");
	private static final Identifier HEAD = id("wounded_head");
	private static final Identifier TORSO = id("wounded_torso");

	private static final int SECOND = 20;
	/** One fight should not break everything at once. */
	private static final int TICKS_BETWEEN_WOUNDS = 10 * SECOND;
	private static final int SECONDS_PER_DROP = 6;
	/** Bleeding weakens, but never kills. */
	private static final float BLEEDS_DOWN_TO = 4;
	/** How much a night in bed heals, on top of the time it takes. */
	private static final int NIGHT = 10 * 60;
	private static final double COMPANY_RANGE = 48;

	/** Not saved: after a reload the next hit may wound again at once. */
	private static final Map<LivingEntity, Long> LAST_WOUNDED = new WeakHashMap<>();

	private Injuries() {
	}

	public static void init() {
		Treatment.init();
		InjuryCommands.init();
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> afterDamage(victim, source, taken, blocked));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % SECOND == 0) {
				everySecond(server);
			}
		});
		EntitySleepEvents.STOP_SLEEPING.register((sleeper, bed) -> {
			if (sleeper instanceof ServerPlayer player && player.isSleepingLongEnough() && isOn(player)) {
				rest(player);
			}
		});
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	/** Whether this player's world uses lasting wounds. Works on the server, and for the player's own client. */
	public static boolean isOn(LivingEntity player) {
		return player.hasAttached(WOUNDS);
	}

	/** On the client, only the player's own wounds are known. */
	public static Wounds of(LivingEntity entity) {
		return entity.getAttachedOrElse(WOUNDS, Wounds.NONE);
	}

	/** Players, and the townspeople who travel with them. */
	private static boolean canBeWounded(LivingEntity entity) {
		return entity instanceof ServerPlayer player ? !player.isCreative() && !player.isSpectator() : Companions.isTravelling(entity);
	}

	private static void afterDamage(LivingEntity victim, DamageSource source, float taken, boolean blocked) {
		if (!(victim.level() instanceof ServerLevel level) || !level.getGameRules().get(INJURIES) || !victim.isAlive() || !canBeWounded(victim)) {
			return;
		}
		int shieldDrop = of(victim).shieldDrop();
		if (blocked && shieldDrop > 0 && victim instanceof ServerPlayer player) {
			dropShield(player, shieldDrop);
		}
		Blow blow = blowOf(source);
		if (blow == null || level.getGameTime() - LAST_WOUNDED.getOrDefault(victim, -(long) TICKS_BETWEEN_WOUNDS) < TICKS_BETWEEN_WOUNDS) {
			return;
		}
		RandomSource random = victim.getRandom();
		BodyPart part = blow.part(random::nextDouble);
		EquipmentSlot worn = blow == Blow.FALL ? EquipmentSlot.FEET : switch (part) {
			case HEAD -> EquipmentSlot.HEAD;
			case TORSO, SWORD_ARM, SHIELD_ARM -> EquipmentSlot.CHEST;
			case LEFT_LEG, RIGHT_LEG -> EquipmentSlot.LEGS;
		};
		if (random.nextDouble() < Blow.chance(taken, !victim.getItemBySlot(worn).isEmpty())) {
			wound(victim, Wound.fresh(part, blow.kind(random::nextDouble)));
		}
	}

	/** Null for harm that leaves no wound, such as fire, hunger, poison or magic. */
	private static Blow blowOf(DamageSource source) {
		if (source.is(DamageTypeTags.IS_FALL)) {
			return Blow.FALL;
		}
		if (source.is(DamageTypeTags.IS_EXPLOSION)) {
			return Blow.EXPLOSION;
		}
		if (source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.IS_FIRE)) {
			return null;
		}
		if (source.is(DamageTypeTags.IS_PROJECTILE)) {
			return Blow.SHARP;
		}
		if (!(source.getDirectEntity() instanceof LivingEntity attacker)) {
			return null;
		}
		ItemStack weapon = attacker.getMainHandItem();
		if (weapon.is(ItemTags.SWORDS) || Blows.isBlade(weapon) || Blows.isHalberd(weapon) || weapon.is(ItemTags.AXES) || weapon.is(ItemTags.SPEARS) || weapon.is(Items.TRIDENT)) {
			return Blow.SHARP;
		}
		boolean heavy = weapon.is(Blows.CRUSHING) || attacker.getType() == EntityTypes.RAVAGER || attacker.getType() == EntityTypes.IRON_GOLEM
			|| attacker.getType() == EntityTypes.WARDEN || attacker.getType() == EntityTypes.HOGLIN || attacker instanceof Behemoth || attacker instanceof LegendaryBeast;
		return heavy ? Blow.HEAVY : Blow.NATURAL;
	}

	/** Wounds someone, and tells the player. Does nothing if they have as many wounds as anyone can bear. */
	public static void wound(LivingEntity victim, Wound wound) {
		Wounds before = of(victim);
		Wounds after = before.with(wound);
		if (after.equals(before)) {
			return;
		}
		LAST_WOUNDED.put(victim, victim.level().getGameTime());
		set(victim, after);
		if (victim instanceof ServerPlayer player) {
			MutableComponent words = Component.literal("You have a " + wound.title() + ".");
			if (before.isEmpty()) {
				words.append(" Your journal (").append(Component.keybind("key.dfworlds.journal")).append(") shows how to treat it.");
			}
			player.sendSystemMessage(words);
		} else {
			ServerPlayer leader = Companions.leaderOf(victim);
			if (leader != null) {
				leader.sendSystemMessage(Component.literal(victim.getName().getString() + " has a " + wound.title() + "."));
			}
		}
	}

	/** Changes someone's wounds, and what they do to them. */
	static void set(LivingEntity entity, Wounds wounds) {
		if (wounds.isEmpty() && !(entity instanceof ServerPlayer)) {
			entity.removeAttached(WOUNDS);
		} else if (!wounds.equals(entity.getAttached(WOUNDS))) {
			entity.setAttached(WOUNDS, wounds);
		}
		applyEffects(entity, wounds);
	}

	private static void applyEffects(LivingEntity entity, Wounds wounds) {
		AttributeModifier.Operation share = AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
		PlayerSkills.setBonus(entity, Attributes.MOVEMENT_SPEED, LEGS, -wounds.walkingLoss(), share);
		PlayerSkills.setBonus(entity, Attributes.ATTACK_DAMAGE, ARM, -wounds.strengthLoss(), share);
		PlayerSkills.setBonus(entity, Attributes.BLOCK_BREAK_SPEED, ARM, -wounds.strengthLoss(), share);
		PlayerSkills.setBonus(entity, Attributes.ATTACK_SPEED, HEAD, -wounds.strikingLoss(), share);
		PlayerSkills.setBonus(entity, Attributes.MAX_HEALTH, TORSO, -wounds.healthLoss(), AttributeModifier.Operation.ADD_VALUE);
	}

	private static void everySecond(MinecraftServer server) {
		boolean on = server.overworld().getGameRules().get(INJURIES);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (on) {
				pass(player, server.getTickCount() / SECOND);
			} else if (isOn(player)) {
				clear(player);
			}
		}
		for (ServerLevel level : server.getAllLevels()) {
			for (Villager villager : level.getEntities(EntityTypes.VILLAGER, v -> v.isAlive() && v.hasAttached(WOUNDS))) {
				if (on) {
					pass(villager, server.getTickCount() / SECOND);
				} else {
					clear(villager);
				}
			}
		}
	}

	private static void clear(LivingEntity entity) {
		entity.removeAttached(WOUNDS);
		applyEffects(entity, Wounds.NONE);
	}

	private static void pass(LivingEntity entity, int now) {
		if (!entity.isAlive()) {
			return;
		}
		Wounds wounds = of(entity);
		boolean spared = entity instanceof ServerPlayer player && (player.isCreative() || player.isSpectator());
		if (wounds.areBleeding() && !spared && entity.level() instanceof ServerLevel level) {
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
				entity.getX(), entity.getY(0.5), entity.getZ(), 3, 0.15, 0.2, 0.15, 0);
			if (now % SECONDS_PER_DROP == 0 && entity.getHealth() > BLEEDS_DOWN_TO) {
				entity.setHealth(Math.max(BLEEDS_DOWN_TO, entity.getHealth() - 1));
			}
		}
		set(entity, wounds.after(1));
	}

	/** A night's sleep helps the player and the companions close by. */
	private static void rest(ServerPlayer player) {
		set(player, of(player).after(NIGHT));
		company(player).forEach(companion -> set(companion, of(companion).after(NIGHT)));
	}

	/** The player's companions near enough to share a camp or a healer. */
	public static List<Villager> company(ServerPlayer player) {
		return player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(COMPANY_RANGE),
			villager -> villager.isAlive() && Companions.isCompanionOf(villager, player));
	}

	private static void dropShield(ServerPlayer player, int ticks) {
		ItemStack held = player.getUseItem();
		if (held.has(DataComponents.BLOCKS_ATTACKS) && !player.getCooldowns().isOnCooldown(held)) {
			player.getCooldowns().addCooldown(held, ticks);
			player.stopUsingItem();
		}
	}
}
