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
	/** The place that is chosen on its map, or -1. */
	private static int openingPlace = -1;
	private static KeyMapping legendsKey;

	/** Who waits for the player to say something, or -1. */
	private static int listener = -1;

	/** The world map, or null until it has arrived. */
	static WorldSketch sketch() {
		return sketch;
	}

	static KeyMapping journalKey() {
		return journalKey;
	}

	static KeyMapping legendsKey() {
		return legendsKey;
	}

	@Override
	public void onInitializeClient() {
		EmbarkClient.init();
		TravelClient.init();
		journalKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.journal", InputConstants.KEY_J, KeyMapping.Category.GAMEPLAY));
		legendsKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.legends", InputConstants.KEY_B, KeyMapping.Category.GAMEPLAY));
		LibraryScreen.register();
		WoundFigure.init();
		GuideKeys.register();
		ShrineScreen.register();
		FoundingScreen.register();
		FortressPage.register();
		OrderScreen.register();
		MarkedAreas.register();
		SettingsPage.register();
		LegendPage.register();
		RealmPage.register();
		BeastsPage.register();
		AnimalScreen.register();
		TradeScreen.register();
		AlchemyClient.register();
		MovesClient.register();
		PropertyScreen.register();
		CrucibleScreen.register();
		LockScreen.register();
		RuneScreen.register();
		RunestoneRenderer.register();
		KitchenScreen.register();
		FeastTableRenderer.register();
		ClientSeason.init();
		CursedSky.init();
		ThreatSky.init();
		AdventurerHud.init();
		Sounds.init();
		BehemothRenderer.register();
		MonsterRenderer.register();
		BoulderRenderer.register();
		ShipClient.init();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (journalKey.consumeClick()) {
				if (client.player != null) {
					openJournal(JournalScreen.Tab.CHARACTER);
				}
			}
			while (legendsKey.consumeClick()) {
				if (client.player != null) {
					LibraryScreen.open();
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
				JournalScreen journal = new JournalScreen(contents.view(), sketch, openingAt);
				journal.choose(openingPlace);
				context.client().gui.setScreen(journal);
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
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			sketch = null;
			LibraryScreen.forget();
		}));
	}

	/** Asks the server for the journal, which opens once it arrives. */
	static void openJournal(JournalScreen.Tab tab) {
		if (ClientPlayNetworking.canSend(Payloads.Open.TYPE)) {
			opening = true;
			openingAt = tab;
			openingPlace = -1;
			ClientPlayNetworking.send(new Payloads.Open(sketch == null));
		}
	}

	/** Leaves the open screen for the world map, with this place chosen. */
	static void openMap(int place) {
		Minecraft.getInstance().gui.setScreen(null);
		openJournal(JournalScreen.Tab.MAP);
		openingPlace = place;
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
