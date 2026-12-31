package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.underworld.UnderworldModule;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.waypoints.Waypoint;

/**
 * Points to each open promise and followed marker: on the mod's compass, or on Minecraft's own locator bar for players whose
 * game lacks the mod.
 */
public final class PromiseMarks {
	private static final int GOLD = 0xe0b040;
	/** For tasks of an employer. */
	private static final int WORK = 0x7fb4d8;

	/** What each player's client shows now. A player who respawns is a new object, and gets the marks again. */
	private static final Map<ServerPlayer, Map<UUID, Mark>> SHOWN = new WeakHashMap<>();

	/** What each player's compass shows now. */
	private static final Map<ServerPlayer, Payloads.Marks> ON_COMPASS = new WeakHashMap<>();

	private record Mark(BlockPos pos, int color) {
	}

	private PromiseMarks() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				server.getPlayerList().getPlayers().forEach(PromiseMarks::update);
			}
		});
	}

	private static void update(ServerPlayer player) {
		boolean hasCompass = ServerPlayNetworking.canSend(player, Payloads.Marks.TYPE);
		if (hasCompass) {
			Payloads.Marks now = forCompass(player);
			if (!now.equals(ON_COMPASS.put(player, now))) {
				ServerPlayNetworking.send(player, now);
			}
		}
		Map<UUID, Mark> wanted = new HashMap<>();
		// A client says what it can receive a moment after it joins. Until then it may have been given these marks.
		StoryModule.storyOf(player.level()).filter(story -> !hasCompass).ifPresent(story -> {
			wanted(player, story).forEach((id, pos) -> wanted.put(id, new Mark(pos, GOLD)));
			work(player).forEach((title, pos) -> wanted.put(UUID.nameUUIDFromBytes(("job " + title).getBytes(StandardCharsets.UTF_8)), new Mark(pos, WORK)));
			StoryModule.trailOf(player).ifPresent(place -> wanted.put(UUID.nameUUIDFromBytes("trail".getBytes(StandardCharsets.UTF_8)),
				new Mark(new BlockPos(place.centerX(), place.gateY(), place.centerZ()), GOLD)));
			MapMarkers.of(player.level()).of(player.getUUID()).stream().filter(MapMarker::followed).forEach(marker -> wanted.put(
				UUID.nameUUIDFromBytes(("marker " + marker.id()).getBytes(StandardCharsets.UTF_8)),
				new Mark(new BlockPos(marker.x(), marker.y(), marker.z()), marker.color().rgb())));
		});
		Map<UUID, Mark> shown = SHOWN.getOrDefault(player, Map.of());
		if (wanted.equals(shown)) {
			return;
		}
		shown.forEach((id, mark) -> {
			if (!mark.equals(wanted.get(id))) {
				player.connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
			}
		});
		wanted.forEach((id, mark) -> {
			if (!mark.equals(shown.get(id))) {
				Waypoint.Icon icon = new Waypoint.Icon();
				icon.color = Optional.of(mark.color());
				player.connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, mark.pos()));
			}
		});
		SHOWN.put(player, wanted);
	}

	private static Payloads.Marks forCompass(ServerPlayer player) {
		if (Underworld.is(player.level())) {
			return new Payloads.Marks(Payloads.Marks.UNMAPPED, UnderworldModule.marks(player));
		}
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			return new Payloads.Marks("", List.of());
		}
		List<CompassMark> marks = new ArrayList<>();
		goals(player, story).forEach((quest, pos) -> marks.add(new CompassMark(quest.title(), GOLD, pos.getX(), pos.getY(), pos.getZ())));
		work(player).forEach((title, pos) -> marks.add(new CompassMark(title, WORK, pos.getX(), pos.getY(), pos.getZ())));
		StoryModule.trailOf(player).ifPresent(place -> marks.add(new CompassMark("The trail leads here", GOLD, place.centerX(), place.gateY(), place.centerZ())));
		for (MapMarker marker : MapMarkers.of(player.level()).of(player.getUUID())) {
			if (marker.followed()) {
				marks.add(new CompassMark(marker.name(), marker.color().rgb(), marker.x(), marker.y(), marker.z()));
			}
		}
		// Minecraft itself tells clients the seed only in a scrambled form like this one.
		return new Payloads.Marks(Long.toHexString(BiomeManager.obfuscateSeed(player.level().getSeed())), marks);
	}

	/** Where to go next for each promise: the place it is about, or back to whoever asked once it is done. */
	public static Map<UUID, BlockPos> wanted(ServerPlayer player, StoryLevel story) {
		Map<UUID, BlockPos> marks = new HashMap<>();
		goals(player, story).forEach((quest, pos) -> marks.put(UUID.nameUUIDFromBytes(quest.key().getBytes(StandardCharsets.UTF_8)), pos));
		return marks;
	}

	/** What the player does for employers and guilds. */
	private static Map<String, BlockPos> work(ServerPlayer player) {
		Map<String, BlockPos> work = new java.util.LinkedHashMap<>(Jobs.goals(player));
		GuildModule.goals(player).forEach(work::putIfAbsent);
		return work;
	}

	private static Map<Quest, BlockPos> goals(ServerPlayer player, StoryLevel story) {
		Map<Quest, BlockPos> goals = new LinkedHashMap<>();
		for (String key : StoryData.of(player.level()).journal(player.getUUID()).accepted()) {
			Quest quest = story.quest(key).orElse(null);
			if (quest == null) {
				continue;
			}
			int site = StoryModule.isFulfilled(player, story, quest) ? quest.giverSiteId() : quest.targetSiteId();
			story.place(site).ifPresent(place -> goals.put(quest, new BlockPos(place.centerX(), place.gateY(), place.centerZ())));
		}
		return goals;
	}
}
