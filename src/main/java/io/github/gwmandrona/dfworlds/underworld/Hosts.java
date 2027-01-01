package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.Spire;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/** The demons: who roams the underworld, who waits in the keep, and who climbs out while a shaft is open. */
final class Hosts {
	private static final int CHECK_TICKS = 100;
	/** Below, with a check every five seconds, a new pack comes about twice a minute, up to this many demons around a player. */
	private static final int BELOW_ODDS = 6;
	private static final int MOST_BELOW = 6;
	private static final int CROWD = 56;
	/** Above, a night has about 100 checks, so a pack comes on most nights. */
	private static final int ABOVE_ODDS = 60;
	/** How far from an open shaft its demons roam. */
	private static final int ROAM = 640;
	private static final int REST_TICKS = 12_000;
	/** Someone this near the hall is noticed by its master. */
	private static final int KEEP_SIGHT = 36;
	private static final String LORD_TAG = "dfworlds.demon_lord";
	private static final int LORD_EXPERIENCE = 300;

	/** Game time until which nobody new comes for a player. */
	private static final Map<ServerPlayer, Long> QUIET = new WeakHashMap<>();
	/** The same for packs that roam the land. */
	private static final Map<ServerPlayer, Long> RESTED = new WeakHashMap<>();

	private Hosts() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(entity.level() instanceof ServerLevel level) || !entity.entityTags().contains(LORD_TAG)) {
				return;
			}
			ServerLevel land = Underworld.landOf(level);
			UnderworldData data = UnderworldData.of(land);
			String place = entity.entityTags().stream().filter(tag -> tag.startsWith(LORD_TAG + ".")).findFirst().orElse("");
			data.gates().stream().filter(gate -> place.equals(tagOf(gate))).forEach(gate -> gate.beaten = true);
			data.setDirty();
			if (source.getEntity() instanceof ServerPlayer player) {
				player.sendSystemMessage(Component.literal("The hall falls silent. Without its master, fewer demons will find the way out.").withStyle(ChatFormatting.GOLD));
				if (NamedCreatures.figureId((Mob) entity) < 0) {
					player.giveExperiencePoints(LORD_EXPERIENCE);
				}
			}
		});
	}

	private static String tagOf(UnderworldData.Gate gate) {
		return LORD_TAG + "." + gate.shaft.x() + "." + gate.shaft.z();
	}

	static void quietFor(ServerPlayer player, int ticks) {
		QUIET.put(player, player.level().getGameTime() + ticks);
	}

	private static Strength strength(ServerLevel level) {
		return level.getGameRules().get(WorldSettings.DEMON_STRENGTH);
	}

	/** Lets something happen once in this many times, or more or less often, as the world is set. */
	private static boolean happens(ServerLevel level, int once) {
		return level.getRandom().nextDouble() < strength(level).odds(1.0 / once);
	}

	private static boolean isPrey(ServerPlayer player) {
		return player.isAlive() && !player.isCreative() && !player.isSpectator() && player.level().getDifficulty() != Difficulty.PEACEFUL
			&& player.level().getGameTime() >= QUIET.getOrDefault(player, 0L);
	}

	private static DfWorld world(ServerLevel land) {
		return StoryModule.storyOf(land).map(StoryLevel::world).orElse(null);
	}

	// --- In the underworld -------------------------------------------------------------------------------------------

	static void below(ServerLevel underworld, ServerLevel land, UnderworldData data) {
		long now = underworld.getGameTime();
		if (now % 20 == 0) {
			for (UnderworldData.Gate gate : data.gates()) {
				if (!gate.met && underworld.players().stream().anyMatch(p -> isPrey(p) && p.blockPosition().closerThan(gate.keep, KEEP_SIGHT))) {
					rise(underworld, land, data, gate);
				}
			}
		}
		if (now % CHECK_TICKS != 0) {
			return;
		}
		for (ServerPlayer player : List.copyOf(underworld.players())) {
			if (isPrey(player) && happens(underworld, BELOW_ODDS) && fiendsNear(player, CROWD) < strength(underworld).crowd(MOST_BELOW)) {
				Fiend[] kinds = Fiend.values();
				send(player, land, kinds[underworld.getRandom().nextInt(kinds.length)], 1 + underworld.getRandom().nextInt(3));
			}
		}
	}

	private static int fiendsNear(ServerPlayer player, double reach) {
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(reach),
			mob -> mob.isAlive() && mob.entityTags().contains(NamedCreatures.FIEND_TAG)).size();
	}

	/** Sends demons of one kind from out of sight. Gives how many came. */
	static int send(ServerPlayer player, ServerLevel land, Fiend kind, int count) {
		ServerLevel level = player.level();
		DfWorld world = world(land);
		if (world == null) {
			return 0;
		}
		int came = 0;
		BlockPos first = Footing.near(level, player.blockPosition(), 20, 32, 12);
		for (int i = 0; first != null && i < count; i++) {
			BlockPos pos = i == 0 ? first : Footing.near(level, first, 1, 5, 4);
			Mob fiend = pos == null ? null : NamedCreatures.spawnFiend(level, pos, kind, kind.nameIn(world));
			if (fiend != null) {
				fiend.setTarget(player);
				came++;
			}
		}
		return came;
	}

	/** The master of the hall shows itself, once. If it is still alive when the player comes back, it is still there. */
	static Mob rise(ServerLevel underworld, ServerLevel land, UnderworldData data, UnderworldData.Gate gate) {
		StoryLevel story = StoryModule.storyOf(land).orElse(null);
		HistoricalFigure figure = story == null ? null : story.world().figure(gate.lord);
		if (story == null || figure != null && (!figure.isAlive() || StoryModule.isThreat(land, figure.id()))) {
			return null;
		}
		BlockPos pos = Keep.stand(gate.keep, gate.shaft);
		Mob lord = figure != null ? NamedCreatures.spawn(underworld, pos, figure) : NamedCreatures.spawnFiend(underworld, pos, Fiend.BRUTE, "Lord of the Deep");
		if (lord == null) {
			return null;
		}
		lord.setPersistenceRequired();
		lord.addTag(LORD_TAG);
		lord.addTag(tagOf(gate));
		gate.met = true;
		data.setDirty();
		underworld.playSound(null, pos, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 6, 0.6F);
		for (ServerPlayer player : underworld.players()) {
			if (player.blockPosition().closerThan(gate.keep, 80)) {
				player.sendSystemMessage(Component.literal(lord.getName().getString() + " rises from a black throne.").withStyle(ChatFormatting.DARK_RED));
			}
		}
		for (int side = -1; side <= 1; side += 2) {
			BlockPos beside = pos.offset(side * 3, 0, side * 3);
			NamedCreatures.spawnFiend(underworld, beside, Fiend.REAVER, Fiend.REAVER.nameIn(story.world()));
		}
		return lord;
	}

	// --- In the land above -------------------------------------------------------------------------------------------

	static void above(ServerLevel land, UnderworldData data) {
		if (land.getGameTime() % CHECK_TICKS != 0 || data.gates().stream().allMatch(gate -> gate.sealed) || !land.getGameRules().get(UnderworldModule.DEMONS)) {
			return;
		}
		for (ServerPlayer player : List.copyOf(land.players())) {
			UnderworldData.Gate gate = isPrey(player) ? openNear(player, data).orElse(null) : null;
			if (gate == null) {
				continue;
			}
			if (player.getY() < Spire.TOP) {
				rise(land, player, gate);
			} else if (land.isDarkOutside() && land.canSeeSky(player.blockPosition().above()) && !isInTown(land, player)
					&& land.getGameTime() >= RESTED.getOrDefault(player, 0L) && happens(land, gate.beaten ? 2 * ABOVE_ODDS : ABOVE_ODDS)) {
				hunt(land, player);
			}
		}
	}

	private static Optional<UnderworldData.Gate> openNear(ServerPlayer player, UnderworldData data) {
		return data.gates().stream().filter(gate -> !gate.sealed && Math.hypot(gate.shaft.x() - player.getX(), gate.shaft.z() - player.getZ()) <= ROAM).findFirst();
	}

	/** Towns have dangers of their own, and history says what befalls them. */
	private static boolean isInTown(ServerLevel land, ServerPlayer player) {
		return StoryModule.storyOf(land).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ())).isPresent();
	}

	/** Those who fly come up the shaft after anyone who lingers beside it. */
	private static void rise(ServerLevel land, ServerPlayer player, UnderworldData.Gate gate) {
		BlockPos deep = new BlockPos(gate.shaft.x(), -240, gate.shaft.z());
		DfWorld world = world(land);
		if (world == null || Math.hypot(deep.getX() - player.getX(), deep.getZ() - player.getZ()) > 12 || !happens(land, 4)
				|| fiendsNear(player, CROWD) >= 2) {
			return;
		}
		Mob flame = NamedCreatures.spawnFiend(land, deep, Fiend.FLAME, Fiend.FLAME.nameIn(world));
		if (flame != null) {
			flame.setTarget(player);
		}
	}

	/** Sets a pack on a player in the land above, whatever the time. Gives how many came. */
	static int hunt(ServerLevel land, ServerPlayer player) {
		List<Fiend> kinds = List.of(Fiend.values()).stream().filter(Fiend::climbsOut).toList();
		RandomSource random = land.getRandom();
		int came = send(player, land, kinds.get(random.nextInt(kinds.size())), 2 + random.nextInt(2));
		if (came > 0) {
			RESTED.put(player, land.getGameTime() + REST_TICKS);
			player.sendSystemMessage(Component.literal("Something has climbed out of the underworld, and it has found you.").withStyle(ChatFormatting.DARK_RED));
			land.playSound(null, player.blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSEST, SoundSource.HOSTILE, 2, 0.8F);
		}
		return came;
	}

	/** Finds places where a demon can stand. */
	private static final class Footing {
		/** A free spot this far from another, sideways, or null. Looks only at land that runs. */
		static BlockPos near(ServerLevel level, BlockPos from, int nearest, int farthest, int height) {
			RandomSource random = level.getRandom();
			for (int attempt = 0; attempt < 30; attempt++) {
				double angle = random.nextDouble() * Math.PI * 2;
				double distance = nearest + random.nextDouble() * (farthest - nearest);
				int x = from.getX() + (int) (Math.cos(angle) * distance);
				int z = from.getZ() + (int) (Math.sin(angle) * distance);
				// Land can be loaded and not run yet. A demon would stand there frozen, and nothing would find it.
				if (!level.isPositionEntityTicking(new BlockPos(x, from.getY(), z))) {
					continue;
				}
				int top = Underworld.is(level) ? from.getY() + height
					: Math.min(from.getY() + height, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
				for (int down = 0; down < 2 * height; down++, pos.move(0, -1, 0)) {
					if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && level.getFluidState(pos).isEmpty()
							&& level.noCollision(new AABB(pos).inflate(0.4, 0, 0.4).expandTowards(0, 1.5, 0))) {
						return pos.immutable();
					}
				}
			}
			return null;
		}
	}
}
