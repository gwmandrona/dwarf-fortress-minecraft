package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.creature.Quarrel.Cause;
import io.github.gwmandrona.dfworlds.creature.Quarrel.Say;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * Guards and soldiers speak before they strike. Every fighter of one people shares what they have against a player, so that a
 * whole caravan is either calm, or warns, or fights. {@link Quarrel} holds the rules.
 */
public final class Challenge {
	private static final int CHECK = 10;
	private static final double SIGHT = 32, EARSHOT = 24;
	/** Whoever struck an enemy this recently, this close by, did not mean to hit anyone else. */
	private static final int HEAT = 60;
	private static final double MELEE = 7;
	/** Checks in a row that somebody has to crouch without a weapon. */
	private static final int YIELDING = 3;
	/** On those who came to fight, such as raiders. They do not talk. */
	private static final String RAIDER_TAG = "dfworlds.raider";

	/** By player, and then by civilization. Not saved: after a break everyone is calm again. */
	private static final Map<UUID, Map<Integer, Quarrel>> QUARRELS = new HashMap<>();
	private static final Map<UUID, Integer> CROUCHED = new HashMap<>();
	/** When each player last struck someone who is an enemy. */
	private static final Map<UUID, Long> FOUGHT = new HashMap<>();

	private static BiPredicate<ServerPlayer, Integer> wanted = (player, civ) -> true;

	private Challenge() {
	}

	/** The code for justice knows who is charged with a crime, and says so here. */
	public static void setWanted(BiPredicate<ServerPlayer, Integer> isWanted) {
		wanted = isWanted;
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer player && CreatureModule.isDfLevel(player.level())) {
				struck(victim, player, false);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer player && CreatureModule.isDfLevel(player.level())) {
				struck(victim, player, true);
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK == 0 && CreatureModule.isDfLevel(level)) {
				level.players().forEach(player -> watch(level, player));
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			QUARRELS.clear();
			CROUCHED.clear();
			FOUGHT.clear();
		});
	}

	/** True for those who give a warning first: the fighters of every people but the goblins. */
	private static boolean isSpeaker(LivingEntity entity) {
		Role role = MobRoles.of(entity);
		return (role == Role.SOLDIER || role == Role.GUARD) && MobRoles.civilizationOf(entity) != Allegiance.NO_CIV && !entity.entityTags().contains(RAIDER_TAG);
	}

	/** True if one of them, or an animal they trained, must not attack this player now, whatever else says so. */
	public static boolean holdsBack(LivingEntity fighter, ServerPlayer player) {
		Role role = MobRoles.of(fighter);
		if (role != Role.SOLDIER && role != Role.GUARD && role != Role.WAR_ANIMAL) return false;
		int civ = MobRoles.civilizationOf(fighter);
		if (civ == Allegiance.NO_CIV || Soldiers.isFoe(player, civ)) return false;
		if (fighter.entityTags().contains(RAIDER_TAG) && Standing.isEnemy(player, civ)) return false;
		return !isFighting(player, civ);
	}

	/** True while the fighters of this people are after the player. */
	public static boolean isFighting(ServerPlayer player, int civ) {
		Map<Integer, Quarrel> quarrels = QUARRELS.get(player.getUUID());
		if (quarrels == null) return false;
		Quarrel quarrel = quarrels.get(Standing.peopleOf(player.level(), civ));
		return quarrel != null && quarrel.isFighting();
	}

	/** Sets the fighters of this people on the player without a warning. */
	public static void call(ServerPlayer player, int civ) {
		if (civ != Allegiance.NO_CIV) of(player, Standing.peopleOf(player.level(), civ)).call(player.level().getGameTime());
	}

	/** They have nothing against the player any more. */
	public static void forgive(ServerPlayer player) {
		QUARRELS.remove(player.getUUID());
	}

	private static Quarrel of(ServerPlayer player, int people) {
		return QUARRELS.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).computeIfAbsent(people, id -> new Quarrel());
	}

	/** True if the player was fighting an enemy right here, and this one got in the way. */
	public static boolean isStray(ServerPlayer player, LivingEntity victim) {
		long now = player.level().getGameTime();
		if (now - FOUGHT.getOrDefault(player.getUUID(), Long.MIN_VALUE / 2) <= HEAT) return true;
		return !player.level().getEntitiesOfClass(Mob.class, victim.getBoundingBox().inflate(MELEE), mob -> mob != victim && mob.isAlive() && mob.getTarget() == player && !isSpeaker(mob)).isEmpty();
	}

	private static void struck(LivingEntity victim, ServerPlayer player, boolean deadly) {
		Role role = MobRoles.of(victim);
		long now = player.level().getGameTime();
		if (victim instanceof Mob mob && !isSpeaker(victim) && role != Role.CITIZEN && role != Role.WAR_ANIMAL && Threats.threatens(mob, player)) {
			FOUGHT.put(player.getUUID(), now);
		}
		boolean citizen = role == Role.CITIZEN && Crime.isVictim(victim, player);
		if (!citizen && !isSpeaker(victim) && role != Role.WAR_ANIMAL || MobRoles.civilizationOf(victim) == Allegiance.NO_CIV || Soldiers.isComrade(victim, player)) return;
		int people = Standing.peopleOf(player.level(), MobRoles.civilizationOf(victim));
		Mob speaker = citizen || deadly || !isSpeaker(victim) ? nearest(player.level(), player, people) : (Mob) victim;
		// Where no guard is near, nobody comes to help.
		if (speaker == null) return;
		say(player, speaker, of(player, people).blow(now, isStray(player, victim), deadly), people);
	}

	/** They see the player, or the player shows that they are done. */
	private static void watch(ServerLevel level, ServerPlayer player) {
		Map<Integer, Quarrel> quarrels = QUARRELS.getOrDefault(player.getUUID(), Map.of());
		boolean hated = Standing.all(player).asMap().values().stream().anyMatch(score -> Reputation.Rank.of(score) == Reputation.Rank.ENEMY);
		if (quarrels.isEmpty() && !hated || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
		boolean meek = player.isShiftKeyDown() && isUnarmed(player.getMainHandItem());
		int crouched = meek ? CROUCHED.merge(player.getUUID(), 1, Integer::sum) : 0;
		if (!meek) CROUCHED.remove(player.getUUID());
		long now = level.getGameTime();
		Map<Integer, Mob> seen = new HashMap<>();
		for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SIGHT, 16, SIGHT), m -> m.isAlive() && !m.isNoAi() && isSpeaker(m))) {
			int people = Standing.peopleOf(level, MobRoles.civilizationOf(mob));
			Mob nearest = seen.get(people);
			if ((nearest == null || mob.distanceToSqr(player) < nearest.distanceToSqr(player)) && mob.hasLineOfSight(player)) seen.put(people, mob);
		}
		for (int people : seen.keySet()) {
			if (Standing.isEnemy(player, people)) of(player, people);
		}
		for (Map.Entry<Integer, Quarrel> entry : List.copyOf(QUARRELS.getOrDefault(player.getUUID(), Map.of()).entrySet())) {
			int people = entry.getKey();
			Mob speaker = seen.get(people);
			Cause grudge = !Standing.isEnemy(player, people) ? null : wanted.test(player, people) ? Cause.WANTED : Cause.WAR;
			Say say = entry.getValue().tick(now, grudge, speaker == null ? Double.POSITIVE_INFINITY : speaker.distanceTo(player), crouched >= YIELDING);
			say(player, speaker, say, people);
			if (say == Say.STAND_DOWN || say == Say.LOST_SIGHT) standDown(level, player, people);
			if (speaker != null && entry.getValue().stage() == Quarrel.Stage.WARNED) speaker.getLookControl().setLookAt(player, 30, 30);
			if (entry.getValue().isOver(now)) QUARRELS.get(player.getUUID()).remove(people);
		}
	}

	private static boolean isUnarmed(ItemStack held) { return held.isEmpty() || PlayerSkills.weaponSkill(held) == null && !ShootGoal.isBow(held); }

	private static void standDown(ServerLevel level, ServerPlayer player, int people) {
		for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SIGHT * 2), m -> Standing.peopleOf(level, MobRoles.civilizationOf(m)) == people)) {
			if (mob.getTargetUnchecked() == player) mob.setTarget(null);
			if (mob.getLastHurtByMob() == player) mob.setLastHurtByMob(null);
			mob.setAggressive(false);
		}
	}

	private static Mob nearest(ServerLevel level, ServerPlayer player, int people) {
		return level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SIGHT), m -> m.isAlive() && isSpeaker(m) && Standing.peopleOf(level, MobRoles.civilizationOf(m)) == people)
			.stream().min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player))).orElse(null);
	}

	// --- Words --------------------------------------------------------------------------------------------------------

	private static void say(ServerPlayer player, Mob speaker, Say say, int people) {
		String name = Standing.nameOf(player, people);
		Cause cause = of(player, people).cause();
		String words = switch (say) {
			case NOTHING -> null;
			case MIND_YOUR_BLADE -> pick(player, "Careful! I am on your side!", "Watch where you swing that!", "Not me! Them!");
			case STOP_THAT -> pick(player, "Hey! Do that again, and you will regret it.", "What was that for? Once more, and we fight.");
			case HALT -> cause == Cause.WAR ? "Halt! Your people are at war with " + name + ". Keep your distance, and nobody gets hurt."
				: "I know your face. " + name + " wants you for what you did. Leave, or we make you.";
			case ATTACK -> switch (cause) {
				case BLOW -> "To arms! We are attacked!";
				case WAR -> "You were warned!";
				case WANTED -> "Seize them!";
				case CALLED -> null;
			};
			case STAND_DOWN -> "Enough. Lower your weapons. You, go, while you still can.";
			case LOST_SIGHT -> null;
		};
		if (words != null && speaker != null && speaker.distanceTo(player) <= EARSHOT + 8) {
			MutableComponent line = Component.literal(speaker.getName().getString() + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE));
			player.sendSystemMessage(line);
			player.level().playSound(null, speaker.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1, 0.75F);
		}
		String hint = switch (say) {
			case HALT -> cause == Cause.WAR ? "Stay 7 blocks away from them, or they fight you." : "Get 14 blocks away from them, or they fight you. You can also answer for your crimes: talk to a ruler of theirs.";
			case ATTACK -> "To end the fight, run, or crouch without a weapon in your hand.";
			case LOST_SIGHT -> "They let you go.";
			default -> null;
		};
		if (hint != null) player.sendSystemMessage(Component.literal(hint).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}

	private static String pick(ServerPlayer player, String... lines) { return lines[player.getRandom().nextInt(lines.length)]; }
}
