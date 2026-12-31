package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;

/** What somebody learned in a guild stays with them. Every part of the game that a {@link Secret} changes asks here. */
public final class Secrets {
	private Secrets() {}

	public static boolean has(ServerPlayer player, Secret secret) { return player != null && !player.isSpectator() && GuildData.of(player).secrets().contains(secret); }

	/** The same, with one chance in so many. */
	public static boolean works(ServerPlayer player, Secret secret, int in) { return has(player, secret) && player.getRandom().nextInt(in) == 0; }

	/** The trait that the guild of smiths who taught somebody puts into their work. */
	public static int mark(ServerPlayer player) { return GuildData.of(player).mark(); }

	/** What somebody learned to bear. */
	public static float damageTo(LivingEntity victim, DamageSource source, float damage) {
		if (!(victim instanceof ServerPlayer player)) return damage;
		if (source.is(DamageTypeTags.IS_FIRE) && has(player, Secret.FORGE_SKIN)) damage /= 2;
		if ((source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) && has(player, Secret.TEMPERED_BLOOD)) damage /= 2;
		return damage;
	}

	/** Share of the usual distance from which a beast or monster notices somebody. */
	public static double visibility(ServerPlayer player, Entity watcher) { return player.isCrouching() && watcher instanceof Mob && !(watcher instanceof AbstractVillager) && has(player, Secret.STILL_WALK) ? 0.5 : 1; }

	/** Where the world is one from Dwarf Fortress. */
	static boolean isHere(ServerPlayer player) { return CreatureModule.isDfLevel(player.level()); }
}
