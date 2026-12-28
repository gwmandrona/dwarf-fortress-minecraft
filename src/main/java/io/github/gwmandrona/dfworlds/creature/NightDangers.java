package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.night.NightForms;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * What finds a player outside after dark: bogeymen in evil lands, and kobolds elsewhere. Bogeymen hunt only those who are
 * alone. They can be heard a while before they come, they are never far behind, and they give up at dawn or once the player
 * is under a roof.
 */
public final class NightDangers {
	private static final int CHECK_TICKS = 100;
	private static final int NIGHT_TICKS = 24_000;
	/** With a check every five seconds, a lone traveler in evil lands meets bogeymen on most nights. */
	private static final double BOGEYMEN_ODDS = 1 / 30.0;
	private static final double KOBOLD_ODDS = 1 / 150.0;
	private static final double COMPANY_RANGE = 24;
	private static final double TOWN_RANGE = 48;

	/** Ticks from the first cackling until they are there. */
	private static final int WARNING = 300;
	/** Whoever outruns them farther than this finds them right behind again. */
	private static final double LEFT_BEHIND = 14;

	/** When they come for whoever has heard them. */
	private static final Map<ServerPlayer, Long> COMING = new WeakHashMap<>();
	private static final Map<ServerPlayer, List<Mob>> PACKS = new WeakHashMap<>();
	private static final Map<ServerPlayer, Long> LAST_HUNTED = new WeakHashMap<>();

	private NightDangers() {
	}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK_TICKS == 0 && CreatureModule.isDfLevel(level)) {
				for (ServerPlayer player : List.copyOf(level.players())) {
					check(player, level.isDarkOutside());
				}
			}
		});
	}

	/** Runs every five seconds for each player. */
	public static void check(ServerPlayer player, boolean dark) {
		ServerLevel level = player.level();
		boolean outside = level.canSeeSky(player.blockPosition().above());
		if (PACKS.containsKey(player)) {
			if (!dark || !outside || !player.isAlive()) {
				sendAway(player);
			} else {
				follow(player);
			}
			return;
		}
		if (COMING.containsKey(player)) {
			approach(player, dark && outside);
			return;
		}
		if (!dark || !outside || !player.isAlive() || player.isCreative() || player.isSpectator() || isNearTown(player)
				|| !level.getGameRules().get(WorldSettings.NIGHT_HUNTERS)) {
			return;
		}
		Strength strength = level.getGameRules().get(WorldSettings.NIGHT_HUNTER_STRENGTH);
		boolean evil = ExportedWorld.of(level).lookup().tileAt(player.getBlockX(), player.getBlockZ()).isEvil();
		if (evil && isAlone(player) && !huntedLately(player) && level.getRandom().nextDouble() < strength.odds(BOGEYMEN_ODDS)) {
			warn(player);
		} else if (!evil && level.getRandom().nextDouble() < strength.odds(KOBOLD_ODDS)) {
			BlockPos pos = groundNear(player, 20);
			if (pos != null) {
				Kobolds.spawn(level, pos);
			}
		}
	}

	/** Lets a player hear them. There is time to find a roof, or somebody to walk with. */
	public static void warn(ServerPlayer player) {
		COMING.put(player, player.level().getGameTime() + WARNING);
		player.sendSystemMessage(Component.literal("Something giggles in the dark, and something else answers. Do not be alone out here. Find a roof!"));
		cackle(player, 14, 0.6F);
	}

	private static void approach(ServerPlayer player, boolean outside) {
		boolean hunted = outside && player.isAlive() && !player.isCreative() && !player.isSpectator() && isAlone(player) && !isNearTown(player);
		if (!hunted) {
			COMING.remove(player);
			// They do not try twice in a night.
			LAST_HUNTED.put(player, player.level().getGameTime());
			if (player.isAlive()) {
				player.sendSystemMessage(Component.literal("The giggling moves on."));
			}
		} else if (player.level().getGameTime() >= COMING.get(player)) {
			COMING.remove(player);
			sendBogeymen(player);
		} else {
			cackle(player, 8, 0.9F);
		}
	}

	/** From somewhere behind them. */
	private static void cackle(ServerPlayer player, double distance, float volume) {
		Vec3 from = player.position().subtract(player.getLookAngle().multiply(1, 0, 1).normalize().scale(distance));
		player.level().playSound(null, from.x, from.y, from.z, SoundEvents.WITCH_CELEBRATE, SoundSource.HOSTILE, volume, 1.5F + player.getRandom().nextFloat() * 0.3F);
	}

	/** Sets a pack on the player at once, whatever the time and place. */
	public static List<Mob> sendBogeymen(ServerPlayer player) {
		ServerLevel level = player.level();
		COMING.remove(player);
		List<Mob> pack = new ArrayList<>();
		int size = level.getGameRules().get(WorldSettings.NIGHT_HUNTER_STRENGTH).crowd(4 + level.getRandom().nextInt(3));
		for (int i = 0; i < Math.max(3, size); i++) {
			Mob bogeyman = NightSpawner.spawn(level, spotBy(player, Math.PI * 2 * i / size, 9), NightForms.bogeyman(level.getRandom().nextLong()), "Bogeyman", player, NightSpawner.BOGEYMAN_TAG);
			if (bogeyman != null) {
				smoke(bogeyman);
				pack.add(bogeyman);
			}
		}
		PACKS.put(player, pack);
		LAST_HUNTED.put(player, level.getGameTime());
		player.sendSystemMessage(Component.literal("Cackling, all around you. They are here!"));
		cackle(player, 4, 1);
		return pack;
	}

	/** Behind trees and hills, there may only be room right beside them. */
	private static BlockPos spotBy(ServerPlayer player, double angle, double distance) {
		return NightSpawner.ground(player.level(), player.blockPosition(), angle, distance).or(() -> NightSpawner.ground(player.level(), player.blockPosition(), angle, distance / 3)).orElse(player.blockPosition());
	}

	/** There is no running from them. */
	private static void follow(ServerPlayer player) {
		for (Mob bogeyman : PACKS.get(player)) {
			if (!bogeyman.isAlive()) continue;
			bogeyman.setTarget(player);
			if (bogeyman.distanceTo(player) <= LEFT_BEHIND) continue;
			smoke(bogeyman);
			BlockPos spot = spotBy(player, player.getRandom().nextDouble() * Math.PI * 2, 6);
			bogeyman.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
			smoke(bogeyman);
		}
	}

	private static void smoke(Mob bogeyman) {
		if (bogeyman.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, bogeyman.getX(), bogeyman.getY(0.5), bogeyman.getZ(), 14, 0.25, 0.4, 0.25, 0.02);
		}
	}

	private static void sendAway(ServerPlayer player) {
		List<Mob> pack = PACKS.remove(player);
		boolean anyLeft = pack.stream().anyMatch(Mob::isAlive);
		pack.stream().filter(Mob::isAlive).forEach(NightDangers::smoke);
		pack.forEach(Mob::discard);
		if (anyLeft && player.isAlive()) {
			player.sendSystemMessage(Component.literal("They scatter like smoke, and the cackling fades away."));
		}
	}

	private static boolean huntedLately(ServerPlayer player) {
		Long last = LAST_HUNTED.get(player);
		return last != null && player.level().getGameTime() - last < NIGHT_TICKS / 2;
	}

	private static boolean isAlone(ServerPlayer player) {
		return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(COMPANY_RANGE),
			other -> other != player && other.isAlive()
				&& (other instanceof Player || MobRoles.of(other) == Role.CITIZEN || MobRoles.of(other) == Role.GUARD)).isEmpty();
	}

	private static boolean isNearTown(ServerPlayer player) {
		WorldLookup lookup = ExportedWorld.of(player.level()).lookup();
		Site site = lookup.nearestSite(player.getBlockX(), player.getBlockZ());
		return site != null && lookup.civilizationOf(site) != null
			&& lookup.distanceTo(site, player.getBlockX(), player.getBlockZ()) < TOWN_RANGE;
	}

	private static BlockPos groundNear(ServerPlayer player, int distance) {
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		BlockPos pos = player.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
			player.blockPosition().offset((int) (Math.cos(angle) * distance), 0, (int) (Math.sin(angle) * distance)));
		return player.level().getFluidState(pos.below()).isEmpty() ? pos : null;
	}
}
