package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.doom.DoomSky;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.fog.FogData;

/** The haze over the places of the great threat, in its own color. */
final class ThreatSky {
	private static final float REACH = 70;
	private static DoomSky sky = DoomSky.CLEAR;
	/** It changes slowly, so that nothing flickers. */
	private static float thick;
	private static int color;

	private ThreatSky() {}

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(DoomSky.TYPE, (now, context) -> {
			sky = now;
			if (now.thick() > 0) color = now.color();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			sky = DoomSky.CLEAR;
			thick = 0;
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> thick += (sky.thick() / 100F - thick) * 0.04F);
	}

	/** What the threat is called, or an empty string if there is none. */
	static String title() { return sky.title(); }

	static void haze(FogData fog) { if (thick > 0.01F) CursedSky.mix(fog, color, thick, 0.75F, REACH + 200 * (1 - thick), thick); }
}
