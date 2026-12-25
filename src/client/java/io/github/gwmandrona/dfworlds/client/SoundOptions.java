package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.sounds.SoundSource;

/** How loud the player wants the mod's own sounds. Kept for all worlds, outside of the save. */
final class SoundOptions {
	/** Steps from silent to full. */
	static final int LOUDEST = 4;

	/** Everything that has a volume of its own, in the order in which the options list it. */
	enum Group {
		SONGS("Songs", "What people sing in taverns and around the fires of armies. Every civilization has its own songs.", SoundSource.RECORDS),
		TOWNS("Towns", "The talk in taverns and markets, smiths at work, temple bells.", SoundSource.AMBIENT),
		HORNS("Horns and war drums", "Who attacks, who marches and who has won. Every civilization has its own call.", SoundSource.HOSTILE),
		DEPTHS("Below the ground", "Drops, wind and whatever else there is in caves, caverns and the underworld.", SoundSource.AMBIENT),
		MUSIC("Background music", "A quiet piece every few minutes, in turns with Minecraft's own music.", SoundSource.MUSIC);

		final String title;
		final String about;
		/** Minecraft's own slider for these also counts. */
		final SoundSource source;

		Group(String title, String about, SoundSource source) {
			this.title = title;
			this.about = about;
			this.source = source;
		}

		private String key() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dfworlds-sound.properties");
	private static final Map<Group, Integer> LOUDNESS = new EnumMap<>(Group.class);

	private SoundOptions() {
	}

	/** From 0 to {@link #LOUDEST}. */
	static int step(Group group) {
		return LOUDNESS.getOrDefault(group, LOUDEST);
	}

	/** From 0 to 1. Each step sounds about as far from the next. */
	static float volume(Group group) {
		float share = (float) step(group) / LOUDEST;
		return share * share;
	}

	static void set(Group group, int step) {
		LOUDNESS.put(group, Math.clamp(step, 0, LOUDEST));
		save();
	}

	static void load() {
		if (!Files.exists(FILE)) {
			return;
		}
		Properties saved = new Properties();
		try (Reader in = Files.newBufferedReader(FILE)) {
			saved.load(in);
			for (Group group : Group.values()) {
				LOUDNESS.put(group, Math.clamp(Integer.parseInt(saved.getProperty(group.key(), String.valueOf(LOUDEST))), 0, LOUDEST));
			}
		} catch (IOException | IllegalArgumentException e) {
			DfWorldsMod.LOGGER.warn("Could not read {}", FILE, e);
		}
	}

	private static void save() {
		Properties saved = new Properties();
		for (Group group : Group.values()) {
			saved.setProperty(group.key(), String.valueOf(step(group)));
		}
		try (Writer out = Files.newBufferedWriter(FILE)) {
			saved.store(out, null);
		} catch (IOException e) {
			DfWorldsMod.LOGGER.warn("Could not save {}", FILE, e);
		}
	}
}
