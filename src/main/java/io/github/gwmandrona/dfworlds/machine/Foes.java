package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Threats;
import io.github.gwmandrona.dfworlds.creature.Warders;
import io.github.gwmandrona.dfworlds.story.Delving;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Traps, plates and bridges only harm enemies. */
final class Foes {
	private static final ResourceKey<DamageType> TRAP = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "trap"));

	private Foes() {
	}

	private static ServerPlayer find(ServerLevel level, UUID player) {
		return player == null ? null : level.getServer().getPlayerList().getPlayer(player);
	}

	/** @param owner whoever built the machine, or null */
	static boolean isFoe(Entity entity, UUID owner) {
		return entity instanceof Mob mob && mob.level() instanceof ServerLevel level && (StoryModule.isRaider(mob) && mob.isAlive() || Threats.isFairGame(mob, find(level, owner)));
	}

	/** The traps of a dungeon do not ask who comes. */
	static boolean springs(ServerLevel level, BlockPos pos, LivingEntity entity, UUID owner) { return isFoe(entity, owner) && Warders.siteOf(entity) < 0 || owner == null && Delving.isTrapped(level, pos, entity); }

	/** The same as {@link #harm}, but less for somebody in a dungeon, who may be a player. */
	static void trap(ServerLevel level, BlockPos pos, LivingEntity victim, float damage, UUID owner) {
		harm(level, victim, owner == null && Delving.isTrapped(level, pos, victim) ? damage * Delving.harshness(level) : damage, owner);
	}

	/** What a trap kills counts as killed by whoever built it. It does not lead the others to them. */
	static void harm(ServerLevel level, LivingEntity victim, float damage, UUID owner) {
		DamageSource source = level.damageSources().source(TRAP, null, find(level, owner));
		victim.hurtServer(level, source, damage);
	}
}
