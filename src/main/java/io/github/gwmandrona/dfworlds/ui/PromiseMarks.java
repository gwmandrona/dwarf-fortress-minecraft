package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.waypoints.Waypoint;

/** Marks on Minecraft's own locator bar, above the hotbar, that point to each open promise and followed marker. */
public final class PromiseMarks {
	private static final int GOLD = 0xe0b040;

	/** What each player's client shows now. A player who respawns is a new object, and gets the marks again. */
	private static final Map<ServerPlayer, Map<UUID, Mark>> SHOWN = new WeakHashMap<>();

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
		Map<UUID, Mark> wanted = new HashMap<>();
		StoryModule.storyOf(player.level()).ifPresent(story -> {
			wanted(player, story).forEach((id, pos) -> wanted.put(id, new Mark(pos, GOLD)));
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

	/** Where to go next for each promise: the place it is about, or back to whoever asked once it is done. */
	public static Map<UUID, BlockPos> wanted(ServerPlayer player, StoryLevel story) {
		Map<UUID, BlockPos> marks = new HashMap<>();
		for (String key : StoryData.of(player.level()).journal(player.getUUID()).accepted()) {
			Quest quest = story.quest(key).orElse(null);
			if (quest == null) {
				continue;
			}
			int site = StoryModule.isFulfilled(player, story, quest) ? quest.giverSiteId() : quest.targetSiteId();
			story.place(site).ifPresent(place -> marks.put(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)),
				new BlockPos(place.centerX(), place.gateY(), place.centerZ())));
		}
		return marks;
	}
}
