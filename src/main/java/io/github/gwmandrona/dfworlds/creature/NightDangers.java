package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What finds a player outside after dark: bogeymen in evil lands, and kobolds elsewhere. Bogeymen hunt only those who are
 * alone, and give up at dawn or once the player is under a roof.
 */
public final class NightDangers {
	private static final int CHECK_TICKS = 100;
	private static final int NIGHT_TICKS = 24_000;
	/** With a check every five seconds, a lone traveler in evil lands meets bogeymen on most nights. */
	private static final double BOGEYMEN_ODDS = 1 / 30.0;
	private static final double KOBOLD_ODDS = 1 / 150.0;
	private static final double COMPANY_RANGE = 24;
	private static final double TOWN_RANGE = 48;

	private static final Map<ServerPlayer, List<Vex>> PACKS = new WeakHashMap<>();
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
			}
			return;
		}
		if (!dark || !outside || !player.isAlive() || player.isCreative() || player.isSpectator() || isNearTown(player)
				|| !level.getGameRules().get(WorldSettings.NIGHT_HUNTERS)) {
			return;
		}
		Strength strength = level.getGameRules().get(WorldSettings.NIGHT_HUNTER_STRENGTH);
		boolean evil = ExportedWorld.of(level).lookup().tileAt(player.getBlockX(), player.getBlockZ()).isEvil();
		if (evil && isAlone(player) && !huntedLately(player) && level.getRandom().nextDouble() < strength.odds(BOGEYMEN_ODDS)) {
			sendBogeymen(player);
		} else if (!evil && level.getRandom().nextDouble() < strength.odds(KOBOLD_ODDS)) {
			BlockPos pos = groundNear(player, 20);
			if (pos != null) {
				Kobolds.spawn(level, pos);
			}
		}
	}

	/** Sets a pack on the player, whatever the time and place. */
	public static List<Vex> sendBogeymen(ServerPlayer player) {
		ServerLevel level = player.level();
		List<Vex> pack = new ArrayList<>();
		int size = 3 + level.getRandom().nextInt(3);
		for (int i = 0; i < size; i++) {
			double angle = Math.PI * 2 * i / size;
			BlockPos pos = player.blockPosition().offset((int) (Math.cos(angle) * 10), 2, (int) (Math.sin(angle) * 10));
			Vex bogeyman = EntityTypes.VEX.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
			if (bogeyman != null) {
				bogeyman.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				bogeyman.setCustomName(Component.literal("Bogeyman"));
				// If the player leaves the game, the pack does not outlive the night by much.
				bogeyman.setLimitedLife(NIGHT_TICKS / 2);
				if (level.addFreshEntity(bogeyman)) {
					bogeyman.setTarget(player);
					pack.add(bogeyman);
				}
			}
		}
		PACKS.put(player, pack);
		LAST_HUNTED.put(player, level.getGameTime());
		player.sendSystemMessage(Component.literal("You hear cackling all around you. Find shelter!"));
		return pack;
	}

	private static void sendAway(ServerPlayer player) {
		List<Vex> pack = PACKS.remove(player);
		boolean anyLeft = pack.stream().anyMatch(Mob::isAlive);
		pack.forEach(Vex::discard);
		if (anyLeft && player.isAlive()) {
			player.sendSystemMessage(Component.literal("The cackling fades away."));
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
