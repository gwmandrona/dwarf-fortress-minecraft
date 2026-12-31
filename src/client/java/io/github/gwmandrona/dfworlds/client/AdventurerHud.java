package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.HudPayloads;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

/** Everything the mod draws on the screen during play: when it shows, where it goes, and the keys that change it. */
final class AdventurerHud {
	/** How much of the land the mini-map shows. */
	enum Zoom {
		NEAR(1), MIDDLE(2), FAR(4), OFF(0);

		final int blocksPerPixel;

		Zoom(int blocksPerPixel) {
			this.blocksPerPixel = blocksPerPixel;
		}
	}

	private static final String FOLDER = "dfworlds-minimap";

	private static KeyMapping mapKey;
	private static KeyMapping compassKey;
	private static KeyMapping hudKey;

	/** Empty while the player is not in a Dwarf Fortress world. */
	private static String world = "";
	private static List<CompassMark> marks = List.of();
	private static List<Sighting> sightings = List.of();
	private static HudView view = HudView.NOTHING;
	/** True from the first moment in a Dwarf Fortress world until the player leaves the game, also in the Nether. */
	private static boolean adventuring;
	/** Null whenever {@link #world} is empty, or a place without a map. */
	private static ExploredLand explored;
	private static ResourceKey<Level> dimension;

	private AdventurerHud() {
	}

	static KeyMapping mapKey() {
		return mapKey;
	}

	static KeyMapping compassKey() {
		return compassKey;
	}

	static KeyMapping hudKey() {
		return hudKey;
	}

	static HudView view() {
		return view;
	}

	static void init() {
		HudOptions.load();
		Notices.register();
		Vitals.register(AdventurerHud::showsBars);
		mapKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.minimap", InputConstants.KEY_M, KeyMapping.Category.GAMEPLAY));
		compassKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.compass", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.GAMEPLAY));
		hudKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.hud", InputConstants.KEY_H, KeyMapping.Category.GAMEPLAY));
		ClientPlayNetworking.registerGlobalReceiver(HudPayloads.Now.TYPE, (now, context) -> view = now.view());
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Marks.TYPE, (now, context) -> {
			marks = now.marks();
			enter(context.client(), now.world());
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Nearby.TYPE, (now, context) -> sightings = now.sightings());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			enter(client, "");
			marks = List.of();
			sightings = List.of();
			view = HudView.NOTHING;
			adventuring = false;
			Notices.clear();
			PurseChip.clear();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(AdventurerHud::tick);

		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id("compass"), graphics -> {
			if (showsCompass()) {
				CompassBar.draw(graphics, marks, sightings);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS, id("minimap"), graphics -> {
			if (showsMap()) {
				MiniMap.draw(graphics, explored, HudOptions.zoom(), marks, sightings);
			}
			if (isPlaying()) {
				StatePanel.draw(graphics, view);
				PlacePanel.draw(graphics, view, showsMap() ? MiniMap.ROOM + 2 : MiniMap.GAP);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, id("moves"), graphics -> {
			if (HudOptions.shows(HudOptions.Part.MOVES) && isPlaying()) {
				MovesClient.draw(graphics);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, id("purse"), graphics -> {
			if (HudOptions.shows(HudOptions.Part.PURSE) && isPlaying()) {
				PurseChip.draw(graphics);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.OVERLAY_MESSAGE, id("notices"), graphics -> {
			if (isPlaying()) {
				Notices.draw(graphics);
			}
		});
		// Both would be covered otherwise.
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, bar -> lowered(bar, () -> showsCompass() ? CompassBar.ROOM : 0));
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, effects -> new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				effects.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				if (isPlaying()) {
					EffectChips.draw(graphics, graphics.guiWidth() - (showsRightSide() ? MiniMap.ROOM : 1));
				} else if (!(Minecraft.getInstance().gui.screen() instanceof StoneScreen)) {
					effects.extractRenderState(graphics);
				}
			}
		});
	}

	private static HudElement lowered(HudElement element, IntSupplier pixels) {
		return new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				element.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(0, pixels.getAsInt());
				element.extractRenderState(graphics);
				graphics.pose().popMatrix();
			}
		};
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	static List<Sighting> sightings() {
		return sightings;
	}

	static List<CompassMark> marks() {
		return marks;
	}

	static ExploredLand explored() {
		return explored;
	}

	private static boolean isPlaying() {
		Minecraft client = Minecraft.getInstance();
		return isInWorld(client) && !client.gui.hud.getDebugOverlay().showDebugScreen() && !(client.gui.screen() instanceof StoneScreen);
	}

	/** False for the moment in which the player is already in the Nether, but the server has not said so yet. */
	private static boolean isInWorld(Minecraft client) {
		return !world.isEmpty() && client.player != null && client.level != null && client.level.dimension().equals(dimension);
	}

	private static boolean showsCompass() {
		return HudOptions.shows(HudOptions.Part.COMPASS) && isPlaying();
	}

	private static boolean showsMap() {
		return explored != null && HudOptions.zoom() != Zoom.OFF && isPlaying();
	}

	private static boolean showsRightSide() {
		return showsMap() || HudOptions.shows(HudOptions.Part.PLACE) || HudOptions.shows(HudOptions.Part.PROMISES);
	}

	/** True if wounds have their place among everything else about the player. */
	static boolean showsState() {
		return HudOptions.shows(HudOptions.Part.STATE) && isInWorld(Minecraft.getInstance());
	}

	private static boolean showsBars() {
		return adventuring && HudOptions.shows(HudOptions.Part.BARS);
	}

	private static void tick(Minecraft client) {
		while (mapKey.consumeClick()) {
			if (explored != null) {
				HudOptions.nextZoom();
				tell(client, "minimap.dfworlds." + HudOptions.zoom().name().toLowerCase(Locale.ROOT));
			}
		}
		while (compassKey.consumeClick()) {
			if (!world.isEmpty()) {
				boolean shown = !HudOptions.shows(HudOptions.Part.COMPASS);
				HudOptions.show(HudOptions.Part.COMPASS, shown);
				tell(client, shown ? "compass.dfworlds.on" : "compass.dfworlds.off");
			}
		}
		while (hudKey.consumeClick()) {
			if (adventuring && client.gui.screen() == null) {
				client.gui.setScreen(new HudScreen());
			}
		}
		if (!client.isPaused()) {
			Notices.tick();
			PurseChip.tick(client.player);
		}
		if (explored != null && isInWorld(client)) {
			explored.tick(client.level, client.player);
		}
	}

	private static void tell(Minecraft client, String key) {
		client.gui.hud.setOverlayMessage(Component.translatable(key), false);
	}

	/** Opens the map of another world, or none if the name is empty. */
	private static void enter(Minecraft client, String next) {
		if (next.equals(world)) {
			return;
		}
		if (explored != null) {
			explored.close();
			explored = null;
		}
		world = next;
		if (!world.isEmpty() && client.level != null) {
			adventuring = true;
			dimension = client.level.dimension();
			if (world.equals(Payloads.Marks.UNMAPPED)) {
				return;
			}
			// In singleplayer it lives in the save, so it is copied and deleted along with the world.
			Path folder = client.getSingleplayerServer() == null ? FabricLoader.getInstance().getGameDir().resolve(FOLDER).resolve(safe(world))
				: client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve(FOLDER);
			explored = new ExploredLand(folder);
		}
	}

	/** The name comes from the server, and must not lead out of the folder. */
	private static String safe(String name) {
		return name.replaceAll("[^0-9a-f]", "_");
	}
}
