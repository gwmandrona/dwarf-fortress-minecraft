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

/** Marks on Minecraft's own locator bar, above the hotbar, that point to each open promise. */
public final class PromiseMarks {
	private static final int GOLD = 0xe0b040;

	/** What each player's client shows now. A player who respawns is a new object, and gets the marks again. */
	private static final Map<ServerPlayer, Map<UUID, BlockPos>> SHOWN = new WeakHashMap<>();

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
		Map<UUID, BlockPos> wanted = StoryModule.storyOf(player.level()).map(story -> wanted(player, story)).orElse(Map.of());
		Map<UUID, BlockPos> shown = SHOWN.getOrDefault(player, Map.of());
		if (wanted.equals(shown)) {
			return;
		}
		shown.forEach((id, pos) -> {
			if (!pos.equals(wanted.get(id))) {
				player.connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id));
			}
		});
		wanted.forEach((id, pos) -> {
			if (!pos.equals(shown.get(id))) {
				Waypoint.Icon icon = new Waypoint.Icon();
				icon.color = Optional.of(GOLD);
				player.connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, pos));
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
