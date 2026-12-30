package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.creature.NightSpawner;
import io.github.gwmandrona.dfworlds.creature.Turned;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

/** Land where the dead get up again: those who fall there, unless somebody burns or buries them, and now and then those who were there before. */
final class Restless {
	/** On those who came out of the ground. They go back when it is over. */
	private static final String STIRRED = "dfworlds.stirred";
	/** Ticks that someone lies there, at least, and how much longer it can take. */
	static final int LIES = 400;
	private static final int LONGER = 200;
	private static final int MOST = 24;
	/** How close a shovel or a fire has to be. */
	private static final double NEAR = 2.5;
	/** How many come out of the ground around a player, how far away, and how often one does. */
	private static final int CROWD = 5, AROUND = 32, NEXT = 80;

	private static final class Corpse {
		final ServerLevel level;
		final BlockPos pos;
		final Turned.Remains remains;
		final long rises;

		Corpse(ServerLevel level, BlockPos pos, Turned.Remains remains, long rises) {
			this.level = level;
			this.pos = pos;
			this.remains = remains;
			this.rises = rises;
		}
	}

	private static final List<Corpse> CORPSES = new ArrayList<>();

	private Restless() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register(Restless::died);
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % 10 != 0) return;
			if (!CORPSES.isEmpty()) lie(level);
			if (level.getGameTime() % 100 == 0) sink(level);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CORPSES.clear());
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer digger) || !player.getItemInHand(hand).is(ItemTags.SHOVELS) || !bury(digger, hit.getBlockPos())) return InteractionResult.PASS;
			player.getItemInHand(hand).hurtAndBreak(1, player, hand);
			return InteractionResult.SUCCESS;
		});
	}

	private static void died(LivingEntity dead, DamageSource cause) {
		if (!(dead.level() instanceof ServerLevel level) || !CursedLands.isOn(level) || level.getDifficulty() == Difficulty.PEACEFUL) return;
		if (dead instanceof ServerPlayer player && Exposed.isTurning(player)) {
			// Whoever a cloud has killed goes on without themselves.
			Turned.Remains remains = Turned.remainsOf(player);
			if (remains != null) CORPSES.add(new Corpse(level, player.blockPosition(), remains, level.getGameTime() + LIES / 4));
			return;
		}
		if (CORPSES.size() >= MOST || dead.isOnFire() || cause.is(DamageTypeTags.IS_FIRE) || dead.isInWater() || Exposed.isAtHome(level, dead)) return;
		if (CursedLands.at(level, dead.getBlockX(), dead.getBlockZ()).filter(Blight::restless).isEmpty()) return;
		Turned.Remains remains = Turned.remainsOf(dead);
		if (remains == null) return;
		CORPSES.add(new Corpse(level, dead.blockPosition(), remains, level.getGameTime() + LIES + level.getRandom().nextInt(LONGER)));
		if (cause.getEntity() instanceof ServerPlayer slayer) {
			slayer.sendOverlayMessage(Component.literal("It will not stay down. Burn it, or bury it with a shovel.").withStyle(ChatFormatting.GOLD));
		}
	}

	private static void lie(ServerLevel level) {
		long now = level.getGameTime();
		for (Corpse corpse : List.copyOf(CORPSES)) {
			if (corpse.level != level) continue;
			if (!level.isPositionEntityTicking(corpse.pos) || !CursedLands.isOn(level) || isBurning(level, corpse.pos)) {
				CORPSES.remove(corpse);
				continue;
			}
			boolean soon = corpse.rises - now < 80;
			level.sendParticles(soon ? ParticleTypes.SCULK_SOUL : ParticleTypes.ASH, corpse.pos.getX() + 0.5, corpse.pos.getY() + 0.2, corpse.pos.getZ() + 0.5, soon ? 3 : 6, 0.35, 0.1, 0.35, 0.01);
			if (now < corpse.rises) continue;
			CORPSES.remove(corpse);
			if (corpse.remains.rise(level, corpse.pos) != null) level.playSound(null, corpse.pos, SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 1, 0.6F);
		}
	}

	private static boolean isBurning(ServerLevel level, BlockPos pos) {
		return BlockPos.betweenClosedStream(pos.offset(-1, -1, -1), pos.offset(1, 1, 1)).anyMatch(at -> level.getBlockState(at).is(BlockTags.FIRE) || level.getBlockState(at).is(BlockTags.CAMPFIRES));
	}

	/** Puts whoever lies here under the ground. */
	private static boolean bury(ServerPlayer digger, BlockPos at) {
		ServerLevel level = digger.level();
		List<Corpse> here = CORPSES.stream().filter(c -> c.level == level && c.pos.closerThan(at, NEAR)).toList();
		if (here.isEmpty()) return false;
		CORPSES.removeAll(here);
		level.playSound(null, at, SoundEvents.SHOVEL_FLATTEN, SoundSource.PLAYERS, 1, 0.8F);
		digger.sendOverlayMessage(Component.literal(here.size() == 1 ? "This one stays down." : "These stay down."));
		return true;
	}

	/** Once a second while the dead are up, for each player in the land. */
	static void stir(ServerPlayer player) {
		ServerLevel level = player.level();
		if (level.getGameTime() % NEXT != 0 || player.isCreative() || !player.isAlive() || level.getDifficulty() == Difficulty.PEACEFUL || CursedLands.hasRoof(level, player.blockPosition().above())) return;
		if (StoryModule.storyOf(level).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ())).isPresent()) return;
		if (stirred(level, player, AROUND).size() >= CursedLands.strength(level).crowd(CROWD)) return;
		NightSpawner.ground(level, player.blockPosition(), level.getRandom().nextDouble() * Math.PI * 2, 12 + level.getRandom().nextInt(8))
			.filter(pos -> Growths.isSoil(level.getBlockState(pos.below())) && !Landscape.isSettled(level, pos, 6)).ifPresent(pos -> {
				Mob dead = Turned.nameless(level, pos, STIRRED);
				if (dead == null) return;
				dead.setTarget(player);
				level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(pos.below())), pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 30, 0.4, 0.3, 0.4, 0.1);
				level.playSound(null, pos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.5F, 0.6F);
			});
	}

	private static List<Mob> stirred(ServerLevel level, LivingEntity around, int reach) {
		return level.getEntitiesOfClass(Mob.class, around.getBoundingBox().inflate(reach), mob -> mob.isAlive() && mob.entityTags().contains(STIRRED));
	}

	/** Those from the ground go back once the spell is over. */
	private static void sink(ServerLevel level) {
		for (ServerPlayer player : List.copyOf(level.players())) {
			for (Mob dead : stirred(level, player, 96)) {
				if (CursedLands.isRising(level, dead.getBlockX(), dead.getBlockZ())) continue;
				level.sendParticles(ParticleTypes.ASH, dead.getX(), dead.getY() + 0.8, dead.getZ(), 40, 0.3, 0.6, 0.3, 0.02);
				dead.discard();
			}
		}
	}

	/** How many lie there and wait. For tests. */
	static int waiting(ServerLevel level, BlockPos at) { return (int) CORPSES.stream().filter(c -> c.level == level && c.pos.closerThan(at, 8)).count(); }

	static AABB around(BlockPos at, int reach) { return new AABB(at).inflate(reach); }
}
