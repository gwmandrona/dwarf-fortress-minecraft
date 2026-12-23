package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The server's side of the mod's own screens. Called once when the mod starts. */
public final class InterfaceModule {
	/** Drawing a world takes about a second, so it happens once for each and away from the game's own thread. */
	private static final Map<DfWorld, CompletableFuture<byte[]>> SKETCHES = new ConcurrentHashMap<>();

	private InterfaceModule() {
	}

	public static void init() {
		Payloads.register();
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Open.TYPE,
			(open, context) -> openJournal(context.player(), open.needsMap()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Reply.TYPE, (reply, context) -> hear(context.player(), reply));
		PromiseMarks.init();
	}

	private static void hear(ServerPlayer player, Payloads.Reply reply) {
		StoryModule.reply(player, player.level().getEntity(reply.entityId()), reply.id());
	}

	private static void openJournal(ServerPlayer player, boolean needsMap) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			player.sendOverlayMessage(Component.translatable("journal.dfworlds.no_world"));
			return;
		}
		ServerPlayNetworking.send(player, new Payloads.Contents(AdventurerViews.of(player, story)));
		if (needsMap) {
			sendMap(player);
		}
	}

	/** Draws the world map if nobody has asked for it yet, and sends it once it is done. */
	public static void sendMap(ServerPlayer player) {
		ExportTerrain.of(player.level()).ifPresent(export -> SKETCHES
			.computeIfAbsent(export.world(), world -> CompletableFuture.supplyAsync(() -> WorldSketch.of(world, export.terrain()).pack()))
			.whenCompleteAsync((packed, failure) -> {
				if (failure != null) {
					DfWorldsMod.LOGGER.error("Could not draw the world map", failure);
				} else if (!player.hasDisconnected()) {
					ServerPlayNetworking.send(player, new Payloads.Sketch(packed));
				}
			}, player.level().getServer()));
	}
}
