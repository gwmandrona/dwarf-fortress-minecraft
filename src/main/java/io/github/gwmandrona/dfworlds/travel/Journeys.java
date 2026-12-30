package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.embark.Arrival;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Players who are on their way. The land at the other end is made ready first, while they watch the map. Until then they
 * stand where they left, and an attack there still stops them.
 */
public final class Journeys {
	/** How long the journey shows on the map, if the land is ready sooner. */
	private static final int SHOWN_TICKS = 50;
	/** In milliseconds, because how long the land takes to load has nothing to do with the game's own time. */
	private static final long LONGEST_WAIT = 60_000;
	private static final int CHUNKS = 3;
	private static final int REACH = 12;
	/** One point of hunger for so many blocks of easy ground, down to where a player can still run. */
	private static final int BLOCKS_PER_FOOD = 400;
	private static final int LOWEST_FOOD = 7;

	private static final class Journey {
		private final Plan plan;
		private final Ambush ambush;
		private final ServerLevel level;
		private final ChunkPos target;
		private final float health;
		private final int shownFor;
		private final long began = Util.getMillis();
		private int ticks;

		private Journey(Plan plan, Ambush ambush, ServerPlayer player) {
			this.plan = plan;
			this.ambush = ambush;
			level = player.level();
			target = ChunkPos.containing(ambush == null ? plan.aim() : ambush.at());
			health = player.getHealth();
			shownFor = (int) (SHOWN_TICKS * plan.route().shareAt(lastStop()));
		}

		private int lastStop() {
			return ambush == null ? plan.route().stops().size() - 1 : ambush.stop();
		}
	}

	private static final Map<UUID, Journey> UNDERWAY = new HashMap<>();

	private Journeys() {
	}

	static boolean isUnderway(ServerPlayer player) {
		return UNDERWAY.containsKey(player.getUUID());
	}

	static void forget(UUID player) {
		UNDERWAY.remove(player);
	}

	/** Sets out, and lets chance decide about ambushes. Returns the plan, which may name a problem instead. */
	public static Optional<TravelView> setOut(ServerPlayer player, TravelView.Goal goal) {
		Optional<Plan> plan = Plan.of(player, goal);
		plan.filter(Plan::isPossible).ifPresent(p -> begin(player, p,
			Ambush.roll(player, p, StoryModule.storyOf(player.level()).orElseThrow(), terrain(player)).orElse(null)));
		return plan.map(Plan::view);
	}

	/** For tests: the same journey, stopped by this peril on the first stretch where that is possible. Returns false if there is none. */
	public static boolean setOutInto(ServerPlayer player, TravelView.Goal goal, Peril peril) {
		Plan plan = Plan.of(player, goal).filter(Plan::isPossible).orElse(null);
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		for (int stop = 1; plan != null && stop < plan.route().stops().size(); stop++) {
			Ambush ambush = Ambush.on(plan.route(), stop, peril, story, terrain(player)).orElse(null);
			if (ambush != null) {
				begin(player, plan, ambush);
				return true;
			}
		}
		return false;
	}

	public static Optional<TravelView> plan(ServerPlayer player, TravelView.Goal goal) {
		return Plan.of(player, goal).map(Plan::view);
	}

	private static DfTerrain terrain(ServerPlayer player) {
		return ExportTerrain.of(player.level()).orElseThrow().terrain();
	}

	private static void begin(ServerPlayer player, Plan plan, Ambush ambush) {
		UNDERWAY.put(player.getUUID(), new Journey(plan, ambush, player));
		send(player, new TravelPayloads.Underway(plan.view().name(), SHOWN_TICKS, plan.view().path()));
	}

	static void tick(MinecraftServer server) {
		for (UUID id : List.copyOf(UNDERWAY.keySet())) {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			Journey journey = UNDERWAY.get(id);
			if (player == null || !player.isAlive() || player.level() != journey.level) {
				UNDERWAY.remove(id);
				if (player != null) send(player, new TravelPayloads.Arrived(false));
			} else if (player.getHealth() < journey.health) {
				stay(player, "You are hurt before you can leave.");
			} else {
				move(player, journey);
			}
		}
	}

	private static void move(ServerPlayer player, Journey journey) {
		if (journey.ticks % 100 == 0) {
			// The same as when somebody comes through a portal. It ends by itself.
			journey.level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, journey.target, CHUNKS);
		}
		journey.ticks++;
		if (Util.getMillis() - journey.began > LONGEST_WAIT) {
			stay(player, "The way is blocked. You turn back.");
		} else if (journey.ticks >= journey.shownFor && isReady(journey)) {
			arrive(player, journey);
		}
	}

	private static boolean isReady(Journey journey) {
		for (int dx = 1 - CHUNKS; dx < CHUNKS; dx++) {
			for (int dz = 1 - CHUNKS; dz < CHUNKS; dz++) {
				if (journey.level.getChunkSource().getChunkNow(journey.target.x() + dx, journey.target.z() + dz) == null) return false;
			}
		}
		// Whoever comes along would be put away in land that is still asleep.
		return journey.level.isPositionEntityTicking(journey.target.getMiddleBlockPosition(0));
	}

	private static void stay(ServerPlayer player, String why) {
		UNDERWAY.remove(player.getUUID());
		send(player, new TravelPayloads.Arrived(false));
		player.sendSystemMessage(Component.literal(why));
	}

	private static void arrive(ServerPlayer player, Journey journey) {
		StoryLevel story = StoryModule.storyOf(journey.level).orElse(null);
		if (story == null) {
			stay(player, "You cannot travel now.");
			return;
		}
		Plan plan = journey.plan;
		DfTerrain terrain = terrain(player);
		BlockPos aim = journey.ambush == null ? plan.aim() : journey.ambush.at();
		BlockPos spot = journey.ambush == null && plan.town() != null ? Arrival.spotIn(journey.level, story, plan.town())
			: SafeGround.near(journey.level, terrain, aim.getX(), aim.getZ(), REACH).orElse(null);
		if (spot == null) {
			stay(player, "There is nowhere to stand there, so you turn back.");
			return;
		}
		UNDERWAY.remove(player.getUUID());
		Progress.did(player, Milestone.TRAVELED);
		Company company = Company.of(player);
		Route.Stop before = plan.route().stops().get(journey.lastStop() - 1);
		// Facing the way they were going, or the middle of town.
		double dx = plan.town() != null && journey.ambush == null ? plan.town().centerX() - spot.getX() : spot.getX() - before.x();
		double dz = plan.town() != null && journey.ambush == null ? plan.town().centerZ() - spot.getZ() : spot.getZ() - before.z();
		company.moveTo(player, terrain, spot, (float) Math.toDegrees(Math.atan2(-dx, dz)));
		int ticks = plan.route().ticksTo(journey.lastStop(), plan.speed());
		if (passesTime(player)) {
			passTime(journey.level, ticks);
		}
		tire(player, plan.route().stops().subList(0, journey.lastStop() + 1).stream().mapToDouble(Route.Stop::effort).sum() / plan.speed());
		send(player, new TravelPayloads.Arrived(journey.ambush == null));
		if (journey.ambush == null) {
			player.sendSystemMessage(Component.literal("You reach " + plan.view().name() + " " + Hours.partOfDay(clock(journey.level)) + ", after "
				+ Hours.duration(ticks) + ".").withStyle(ChatFormatting.GRAY));
			return;
		}
		String foes = journey.ambush.spring(player, story, terrain, company.companions().size());
		player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Ambush!").withStyle(ChatFormatting.RED)));
		player.sendSystemMessage(Component.literal(foes).withStyle(ChatFormatting.RED));
		player.sendSystemMessage(Component.literal(plan.view().name() + " is " + Compass.describe(plan.aim().getX() - spot.getX(), plan.aim().getZ() - spot.getZ())
			+ ". Once you are safe, open your map to travel on.").withStyle(ChatFormatting.GRAY));
	}

	/** The clock is everyone's, so it only jumps for a player who is alone in the game. */
	static boolean passesTime(ServerPlayer player) {
		return player.level().getServer().getPlayerCount() == 1;
	}

	static long clock(ServerLevel level) {
		return level.getDefaultClockTime();
	}

	/** Lets the sun and the world's history move on. */
	public static void passTime(ServerLevel level, int ticks) {
		if (level.getGameRules().get(GameRules.ADVANCE_TIME)) {
			level.dimensionType().defaultClock().ifPresent(clock -> level.clockManager().addTicks(clock, ticks));
		}
		StoryModule.skipTime(level, ticks);
	}

	/** Uses up food as a walk would, but never so much that the player arrives helpless. */
	private static void tire(ServerPlayer player, double blocks) {
		if (player.isCreative() || player.level().getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		FoodData food = player.getFoodData();
		float hunger = (float) (blocks / BLOCKS_PER_FOOD);
		float saturation = Math.min(food.getSaturationLevel(), hunger);
		food.setSaturation(food.getSaturationLevel() - saturation);
		int lost = Math.round(hunger - saturation);
		food.setFoodLevel(Math.max(Math.min(LOWEST_FOOD, food.getFoodLevel()), food.getFoodLevel() - lost));
	}

	private static void send(ServerPlayer player, CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}
}
