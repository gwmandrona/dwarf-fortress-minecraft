package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/** What the player wants to see on the screen during play. Kept for all worlds, outside of the save. */
final class HudOptions {
	/** Everything that can be shown or hidden, in the order in which the options list it. */
	enum Part {
		BARS("Slim bars", "Health, food, armor and experience as slim bars above a see-through hotbar. Without this, you get Minecraft's own hearts and hotbar back."),
		COMPASS("Compass", "The strip at the top, with your promises, pinned places and the enemies you know of."),
		PLACE("Where you are", "The place you are in, who rules it, what they think of you, and the time of day."),
		PROMISES("Promises", "The promises nearest to you, how far they are and which way."),
		STATE("Your condition", "Wounds, curses, charges against you, gear about to break. Only while there is something to tell."),
		PARTY("Party", "The health of your companions, and who follows you."),
		PURSE("Purse", "The coins you carry, in the lower right corner."),
		MOVES("Special moves", "Your focus and your moves below the crosshair, and what an enemy is about to do. Hidden, you have to watch and listen."),
		SKILLS("Skill gains", "A line that shows how far a skill is, whenever you practice it.");

		final String title;
		final String about;

		Part(String title, String about) {
			this.title = title;
			this.about = about;
		}

		private String key() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dfworlds-client.properties");

	private static final Set<Part> SHOWN = EnumSet.allOf(Part.class);
	private static AdventurerHud.Zoom zoom = AdventurerHud.Zoom.MIDDLE;

	/** Whether the guide shows what the player has not come across yet. */
	private static boolean unsealed;

	private HudOptions() {
	}

	static boolean shows(Part part) {
		return SHOWN.contains(part);
	}

	static void show(Part part, boolean shown) {
		if (shown) {
			SHOWN.add(part);
		} else {
			SHOWN.remove(part);
		}
		save();
	}

	/** How much land the mini-map shows. */
	static AdventurerHud.Zoom zoom() {
		return zoom;
	}

	static void nextZoom() {
		zoom = AdventurerHud.Zoom.values()[(zoom.ordinal() + 1) % AdventurerHud.Zoom.values().length];
		save();
	}

	static boolean unsealed() {
		return unsealed;
	}

	static void toggleSeals() {
		unsealed = !unsealed;
		save();
	}

	static void load() {
		if (!Files.exists(FILE)) {
			return;
		}
		Properties saved = new Properties();
		try (Reader in = Files.newBufferedReader(FILE)) {
			saved.load(in);
			zoom = AdventurerHud.Zoom.valueOf(saved.getProperty("minimap", zoom.name()));
			unsealed = Boolean.parseBoolean(saved.getProperty("guide_unsealed", "false"));
			for (Part part : Part.values()) {
				if (!Boolean.parseBoolean(saved.getProperty(part.key(), "true"))) {
					SHOWN.remove(part);
				}
			}
		} catch (IOException | IllegalArgumentException e) {
			DfWorldsMod.LOGGER.warn("Could not read {}", FILE, e);
		}
	}

	private static void save() {
		Properties saved = new Properties();
		saved.setProperty("minimap", zoom.name());
		saved.setProperty("guide_unsealed", String.valueOf(unsealed));
		for (Part part : Part.values()) {
			saved.setProperty(part.key(), String.valueOf(shows(part)));
		}
		try (Writer out = Files.newBufferedWriter(FILE)) {
			saved.store(out, null);
		} catch (IOException e) {
			DfWorldsMod.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
