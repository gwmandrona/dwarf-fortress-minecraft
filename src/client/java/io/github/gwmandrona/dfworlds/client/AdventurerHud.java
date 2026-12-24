package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.Sighting;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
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

/** The mini-map and the compass: what they show, where they go on the screen, and the keys that change them. */
final class AdventurerHud {
	/** How much of the land the mini-map shows. */
	enum Zoom {
		NEAR(1), MIDDLE(2), FAR(4), OFF(0);

		final int blocksPerPixel;

		Zoom(int blocksPerPixel) {
			this.blocksPerPixel = blocksPerPixel;
		}
	}

	private static final Path SETTINGS = FabricLoader.getInstance().getConfigDir().resolve("dfworlds-client.properties");
	private static final String FOLDER = "dfworlds-minimap";

	private static KeyMapping mapKey;
	private static KeyMapping compassKey;
	private static Zoom zoom = Zoom.MIDDLE;
	private static boolean compass = true;

	/** Empty while the player is not in a Dwarf Fortress world. */
	private static String world = "";
	private static List<CompassMark> marks = List.of();
	private static List<Sighting> sightings = List.of();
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

	static void init() {
		load();
		mapKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.minimap", InputConstants.KEY_M, KeyMapping.Category.GAMEPLAY));
		compassKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.dfworlds.compass", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.GAMEPLAY));
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Marks.TYPE, (now, context) -> {
			marks = now.marks();
			enter(context.client(), now.world());
		});
		ClientPlayNetworking.registerGlobalReceiver(Payloads.Nearby.TYPE, (now, context) -> sightings = now.sightings());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			enter(client, "");
			marks = List.of();
			sightings = List.of();
		}));
		ClientTickEvents.END_CLIENT_TICK.register(AdventurerHud::tick);

		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id("compass"), graphics -> {
			if (showsCompass()) {
				CompassBar.draw(graphics, marks, sightings);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.MOB_EFFECTS, id("minimap"), graphics -> {
			if (showsMap()) {
				MiniMap.draw(graphics, explored, zoom, marks, sightings);
			}
		});
		// Both would be covered otherwise.
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, bar -> moved(bar, () -> 0, () -> showsCompass() ? CompassBar.ROOM : 0));
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, effects -> moved(effects, () -> showsMap() ? -MiniMap.ROOM : 0, () -> 0));
	}

	private interface Shift {
		int pixels();
	}

	private static HudElement moved(HudElement element, Shift x, Shift y) {
		return new HudElement() {
			@Override
			public void update(DeltaTracker delta) {
				element.update(delta);
			}

			@Override
			public void extractRenderState(GuiGraphicsExtractor graphics) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(x.pixels(), y.pixels());
				element.extractRenderState(graphics);
				graphics.pose().popMatrix();
			}
		};
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	static Zoom zoom() {
		return zoom;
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
		return isInWorld(client) && !client.gui.hud.getDebugOverlay().showDebugScreen();
	}

	/** False for the moment in which the player is already in the Nether, but the server has not said so yet. */
	private static boolean isInWorld(Minecraft client) {
		return !world.isEmpty() && client.player != null && client.level != null && client.level.dimension().equals(dimension);
	}

	private static boolean showsCompass() {
		return compass && isPlaying();
	}

	private static boolean showsMap() {
		return explored != null && zoom != Zoom.OFF && isPlaying();
	}

	private static void tick(Minecraft client) {
		while (mapKey.consumeClick()) {
			if (explored != null) {
				zoom = Zoom.values()[(zoom.ordinal() + 1) % Zoom.values().length];
				tell(client, "minimap.dfworlds." + zoom.name().toLowerCase(Locale.ROOT));
			}
		}
		while (compassKey.consumeClick()) {
			if (!world.isEmpty()) {
				compass = !compass;
				tell(client, compass ? "compass.dfworlds.on" : "compass.dfworlds.off");
			}
		}
		if (explored != null && isInWorld(client)) {
			explored.tick(client.level, client.player);
		}
	}

	private static void tell(Minecraft client, String key) {
		client.gui.hud.setOverlayMessage(Component.translatable(key), false);
		save();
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

	private static void load() {
		if (!Files.exists(SETTINGS)) {
			return;
		}
		Properties saved = new Properties();
		try (Reader in = Files.newBufferedReader(SETTINGS)) {
			saved.load(in);
			zoom = Zoom.valueOf(saved.getProperty("minimap", zoom.name()));
			compass = Boolean.parseBoolean(saved.getProperty("compass", "true"));
		} catch (IOException | IllegalArgumentException e) {
			DfWorldsMod.LOGGER.warn("Could not read {}", SETTINGS, e);
		}
	}

	private static void save() {
		Properties saved = new Properties();
		saved.setProperty("minimap", zoom.name());
		saved.setProperty("compass", String.valueOf(compass));
		try (Writer out = Files.newBufferedWriter(SETTINGS)) {
			saved.store(out, null);
		} catch (IOException e) {
			DfWorldsMod.LOGGER.warn("Could not save {}", SETTINGS, e);
		}
	}
}
