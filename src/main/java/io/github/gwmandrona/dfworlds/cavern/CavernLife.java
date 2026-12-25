package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/** Keeps the caverns around each player alive. Works in land of any age, because it only looks at what is there now. */
public final class CavernLife {
	private static final int CHECK_TICKS = 40;
	private static final int CLEAN_TICKS = 100;
	private static final int NEAREST = 24;
	private static final int FARTHEST = 56;
	/** How far around a player creatures are counted. */
	private static final double AROUND = 72;
	private static final double GONE = 112;
	private static final int CALM_MOST = 6;
	private static final int FIERCE_MOST = 8;
	private static final double DEADLY_ODDS = 0.5;
	private static final int CAMP_PEACE = 34;
	private static final int DIM = 11;

	private static final Set<Mob> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

	private CavernLife() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob && CavernBodies.beastOf(mob) != null) {
				LOADED.add(mob);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Mob mob) {
				LOADED.remove(mob);
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			long now = level.getGameTime();
			if (now % CLEAN_TICKS == 0) {
				clean(level);
			}
			if (now % CHECK_TICKS == 0 && level.getGameRules().get(WorldSettings.CAVERN_CREATURES) && level.getGameRules().get(GameRules.SPAWN_MOBS)) {
				ExportTerrain.of(level).ifPresent(export -> List.copyOf(level.players()).forEach(player -> populate(player, export.terrain())));
			}
		});
	}

	/** Nobody misses a creature that is far away, unless someone cares for it. */
	private static void clean(ServerLevel level) {
		for (Mob mob : List.copyOf(LOADED)) {
			if (mob.level() == level && mob.isAlive() && !isKept(mob) && level.players().stream().noneMatch(p -> !p.isSpectator() && p.distanceTo(mob) < GONE)) {
				mob.discard();
			}
		}
	}

	private static boolean isKept(Mob mob) {
		if (mob instanceof Animal animal && animal.isInLove()) {
			// Fed by someone.
			mob.setPersistenceRequired();
		}
		return mob.isPersistenceRequired() || mob.isLeashed() || mob.isVehicle();
	}

	/** Runs every two seconds for each player. Brings at most one group. */
	static List<Mob> populate(ServerPlayer player, DfTerrain terrain) {
		ServerLevel level = player.level();
		int layer = player.isSpectator() || !player.isAlive() ? -1 : CavernModule.layerAt(terrain, player.blockPosition());
		if (layer < 0) {
			return List.of();
		}
		Strength strength = level.getGameRules().get(WorldSettings.CAVERN_CREATURE_STRENGTH);
		List<Mob> around = LOADED.stream().filter(mob -> mob.level() == level && mob.isAlive() && !mob.isPersistenceRequired() && mob.distanceTo(player) < AROUND).toList();
		int calm = (int) around.stream().filter(mob -> CavernBodies.beastOf(mob).isCalm()).count();
		RandomSource random = level.getRandom();
		boolean wantsCalm = calm < CALM_MOST;
		boolean wantsFierce = around.size() - calm < strength.crowd(FIERCE_MOST) && level.getDifficulty() != Difficulty.PEACEFUL;
		if (!wantsCalm && !wantsFierce) {
			return List.of();
		}
		int[] spot = spot(level, terrain, layer, player);
		if (spot == null) {
			return List.of();
		}
		if (wantsCalm && terrain.cavernLake(layer, spot[0], spot[1]).isPresent()) {
			return layer < 2 && around.stream().noneMatch(mob -> CavernBodies.beastOf(mob).swims()) ? bring(level, terrain, layer, spot, CavernBeast.GIANT_OLM) : List.of();
		}
		CavernBeast beast = CavernBeast.pick(layer, wantsCalm && (!wantsFierce || random.nextBoolean()), random.nextDouble());
		if (beast.temper() == CavernBeast.Temper.DEADLY && (random.nextDouble() >= strength.odds(DEADLY_ODDS)
				|| around.stream().anyMatch(mob -> CavernBodies.beastOf(mob).temper() == CavernBeast.Temper.DEADLY))) {
			return List.of();
		}
		if (!beast.isCalm() && Tribes.isNearCamp(level, terrain, layer, spot[0], spot[1], CAMP_PEACE)) {
			return List.of();
		}
		return bring(level, terrain, layer, spot, beast);
	}

	/** Somewhere in the same cavern, out of sight in the dark. */
	private static int[] spot(ServerLevel level, DfTerrain terrain, int layer, ServerPlayer player) {
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < 8; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double distance = NEAREST + random.nextDouble() * (FARTHEST - NEAREST);
			int x = player.getBlockX() + (int) (Math.cos(angle) * distance);
			int z = player.getBlockZ() + (int) (Math.sin(angle) * distance);
			boolean near = level.players().stream().anyMatch(other -> !other.isSpectator() && Math.hypot(other.getX() - x, other.getZ() - z) < NEAREST - 1);
			if (!near && level.isLoaded(new BlockPos(x, player.getBlockY(), z)) && terrain.cavernHeight(layer, x, z) > 0) {
				return new int[] {x, z};
			}
		}
		return null;
	}

	/** Puts a group down around a spot, as far as there is room for each. */
	static List<Mob> bring(ServerLevel level, DfTerrain terrain, int layer, int[] spot, CavernBeast beast) {
		RandomSource random = level.getRandom();
		int count = beast.fewest() + random.nextInt(beast.most() - beast.fewest() + 1);
		List<Mob> group = new ArrayList<>();
		for (int attempt = 0; attempt < count * 4 && group.size() < count; attempt++) {
			int reach = attempt == 0 ? 0 : 5;
			BlockPos pos = room(level, terrain, layer, spot[0] + random.nextInt(2 * reach + 1) - reach, spot[1] + random.nextInt(2 * reach + 1) - reach, beast);
			Mob mob = pos == null ? null : CavernBodies.spawnBeast(level, pos, beast);
			if (mob != null) {
				group.add(mob);
			}
		}
		return group;
	}

	/** Where a creature fits in one column, or null. */
	static BlockPos room(ServerLevel level, DfTerrain terrain, int layer, int x, int z, CavernBeast beast) {
		OptionalInt ground = beast.swims() ? terrain.cavernLake(layer, x, z) : terrain.cavernFloor(layer, x, z);
		if (ground.isEmpty() || !level.isLoaded(new BlockPos(x, ground.getAsInt(), z))) {
			return null;
		}
		double[] size = CavernBodies.sizeOf(beast);
		int height = terrain.cavernHeight(layer, x, z);
		int up = beast.swims() ? 1 : beast.flies() ? Math.max(0, Math.min(height / 2, height - (int) Math.ceil(size[1]))) : 0;
		// Plants and stones may have raised the ground a little since it was made.
		for (int more = 0; more < 3; more++) {
			BlockPos pos = new BlockPos(x, ground.getAsInt() + 1 + up + more, z);
			AABB body = new AABB(pos).inflate((size[0] - 1) / 2, 0, (size[0] - 1) / 2).setMaxY(pos.getY() + size[1]);
			boolean stands = beast.swims() ? level.isWaterAt(pos) : level.getFluidState(pos).isEmpty()
				&& (beast.flies() || level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP));
			if (stands && level.noCollision(body) && level.getBrightness(LightLayer.BLOCK, pos) <= (beast.isCalm() ? DIM : 0)) {
				return pos;
			}
		}
		return null;
	}
}
