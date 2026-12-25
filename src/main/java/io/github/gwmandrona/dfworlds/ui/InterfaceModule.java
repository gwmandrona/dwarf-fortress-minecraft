package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** The server's side of the mod's own screens. Called once when the mod starts. */
public final class InterfaceModule {
	/** Drawing a world takes about a second, so it happens once for each and away from the game's own thread. */
	private static final Map<DfWorld, CompletableFuture<byte[]>> SKETCHES = new ConcurrentHashMap<>();

	/** The edge of any Minecraft world. */
	private static final int FARTHEST = 30_000_000;

	private InterfaceModule() {
	}

	public static void init() {
		Payloads.register();
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Open.TYPE,
			(open, context) -> openJournal(context.server(), context.player(), open.needsMap()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Reply.TYPE, (reply, context) -> hear(context.player(), reply));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Order.TYPE, (order, context) -> {
			command(context.player(), order.figureId(), order.order());
			openJournal(context.server(), context.player(), false);
		});
		ServerPlayNetworking.registerGlobalReceiver(Payloads.SaveMarker.TYPE, (save, context) -> {
			saveMarker(context.player(), save.marker());
			openJournal(context.server(), context.player(), false);
		});
		ServerPlayNetworking.registerGlobalReceiver(Payloads.RemoveMarker.TYPE, (remove, context) -> {
			MapMarkers.of(context.player().level()).remove(context.player().getUUID(), remove.id());
			openJournal(context.server(), context.player(), false);
		});
		ReadingRoom.init();
		PromiseMarks.init();
		Lookout.init();
		HudWatch.init();
	}

	/** Does nothing for someone else's companion, or one who is too far away to hear. */
	public static void command(ServerPlayer player, int figureId, AdventurerView.Order order) {
		Companions.partyOf(player).stream().filter(member -> member.figureId() == figureId).map(Companions.Member::body)
			.filter(body -> body != null && AdventurerViews.hears(body, player)).findFirst().ifPresent(body -> {
				switch (order) {
					case FOLLOW -> Companions.setWaiting(body, false);
					case WAIT -> Companions.setWaiting(body, true);
					case PART -> Companions.part(body);
				}
			});
	}

	/** Keeps a marker where the player put it, at a height that makes sense there. */
	public static void saveMarker(ServerPlayer player, MapMarker marker) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			return;
		}
		MapMarkers markers = MapMarkers.of(player.level());
		int x = Math.clamp(marker.x(), -FARTHEST, FARTHEST);
		int z = Math.clamp(marker.z(), -FARTHEST, FARTHEST);
		MapMarker before = markers.of(player.getUUID()).stream().filter(m -> m.id() == marker.id()).findFirst().orElse(null);
		int y;
		if (before != null && before.x() == x && before.z() == z) {
			y = before.y();
		} else if (Math.abs(player.getBlockX() - x) <= 2 && Math.abs(player.getBlockZ() - z) <= 2) {
			// Marking the spot they stand on, which may be deep in a cave.
			y = player.getBlockY();
		} else {
			y = story.dry().at(x, z) + 1;
		}
		if (!markers.save(player.getUUID(), marker.at(x, y, z)) && marker.id() == MapMarker.NEW) {
			player.sendOverlayMessage(Component.translatable("journal.dfworlds.too_many_markers"));
		}
	}

	private static void hear(ServerPlayer player, Payloads.Reply reply) {
		StoryModule.reply(player, player.level().getEntity(reply.entityId()), reply.id());
	}

	private static void openJournal(MinecraftServer server, ServerPlayer player, boolean needsMap) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			player.sendOverlayMessage(Component.translatable("journal.dfworlds.no_world"));
			return;
		}
		ServerPlayNetworking.send(player, new Payloads.Contents(AdventurerViews.of(player, story)));
		if (needsMap) {
			sendMap(server, player);
		}
	}

	/** Draws the world map if nobody has asked for it yet, and sends it once it is done. */
	public static void sendMap(MinecraftServer server, ServerPlayer player) {
		ExportTerrain.of(player.level()).ifPresent(export -> SKETCHES
			.computeIfAbsent(export.world(), world -> CompletableFuture.supplyAsync(() -> WorldSketch.of(world, export.terrain()).pack()))
			.whenCompleteAsync((packed, failure) -> {
				if (failure != null) {
					DfWorldsMod.LOGGER.error("Could not draw the world map", failure);
				} else if (!player.hasDisconnected()) {
					ServerPlayNetworking.send(player, new Payloads.Sketch(packed));
				}
			}, server));
	}
}
