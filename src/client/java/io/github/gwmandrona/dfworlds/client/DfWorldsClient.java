package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public class DfWorldsClient implements ClientModInitializer {
	/** The map of the world being played, once the server has sent it. */
	private static WorldSketch sketch;

	private static KeyMapping journalKey;
	/** True from pressing the key until the journal arrives. It also arrives after every change made in it. */
	private static boolean opening;
	/** Where the journal opens. */
	private static JournalScreen.Tab openingAt;

	/** Who waits for the player to say something, or -1. */
	private static int listener = -1;

	/** The world map, or null until it has arrived. */
	static WorldSketch sketch() {
		return sketch;
	}

	static KeyMapping journalKey() {
		return journalKey;
	}

	@Override
	public void onInitializeClient() {
		EmbarkClient.init();
		TravelClient.init();
		journalKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.journal", InputConstants.KEY_J, KeyMapping.Category.GAMEPLAY));
		WoundFigure.init();
		GuideScreen.register();
		ShrineScreen.register();
		FoundingScreen.register();
		FortressPage.register();
		OrderScreen.register();
		MarkedAreas.register();
		SettingsPage.register();
		LegendPage.register();
		AnimalScreen.register();
		AdventurerHud.init();
		BehemothRenderer.register();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (journalKey.consumeClick()) {
				if (client.player != null) {
					openJournal(JournalScreen.Tab.CHARACTER);
				}
			}
			if (listener != -1 && !(client.gui.screen() instanceof TalkScreen)) {
				// However the talk ended, whoever it was can go on with their day.
				if (client.player != null) {
					ClientPlayNetworking.send(new Payloads.Reply(listener, TalkView.FAREWELL));
				}
				listener = -1;
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Contents.TYPE, (contents, context) -> {
			boolean asked = opening;
			opening = false;
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.setView(contents.view());
			} else if (asked && context.client().gui.screen() == null) {
				// The player may have opened something else while waiting.
				context.client().gui.setScreen(new JournalScreen(contents.view(), sketch, openingAt));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Sketch.TYPE, (map, context) -> {
			sketch = WorldSketch.unpack(map.packed());
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.setSketch(sketch);
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Talk.TYPE, (talk, context) -> {
			Minecraft client = context.client();
			listener = talk.view().entityId();
			if (client.gui.screen() == null || client.gui.screen() instanceof TalkScreen) {
				client.gui.setScreen(new TalkScreen(talk.view(), reply -> answer(client, talk.view(), reply)));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> sketch = null));
	}

	/** Asks the server for the journal, which opens once it arrives. */
	static void openJournal(JournalScreen.Tab tab) {
		if (ClientPlayNetworking.canSend(Payloads.Open.TYPE)) {
			opening = true;
			openingAt = tab;
			ClientPlayNetworking.send(new Payloads.Open(sketch == null));
		}
	}

	/** The next words, or a trading screen, replace this one when the server answers. */
	private static void answer(Minecraft client, TalkView talk, TalkView.Reply reply) {
		if (reply.id().equals(TalkView.FAREWELL)) {
			client.gui.setScreen(null);
		} else {
			ClientPlayNetworking.send(new Payloads.Reply(talk.entityId(), reply.id()));
		}
	}
}
