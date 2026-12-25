package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.client.SoundOptions.Group;
import io.github.gwmandrona.dfworlds.sound.Ambience;
import io.github.gwmandrona.dfworlds.sound.Director;
import io.github.gwmandrona.dfworlds.sound.HornCall;
import io.github.gwmandrona.dfworlds.sound.Piece;
import io.github.gwmandrona.dfworlds.sound.Recording;
import io.github.gwmandrona.dfworlds.sound.Score;
import io.github.gwmandrona.dfworlds.sound.Song;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import io.github.gwmandrona.dfworlds.sound.SoundPayloads;
import io.github.gwmandrona.dfworlds.sound.Studio;
import io.github.gwmandrona.dfworlds.sound.Surroundings;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Makes the mod's own sounds and plays them: songs, horns, places and music. */
public final class Sounds {
	private static final int DAY = 24_000, NIGHTFALL = 12_500, MORNING = 23_500;
	private static final int SONG_REACH = 32, CROWD_REACH = 26, NEAR_REACH = 40, BELL_REACH = 90;
	/** Minecraft can play eight long sounds at once, and needs some of them itself. */
	private static final int MOST = 5;
	/** War drums go around so many times before they rest. */
	private static final int DRUM_TICKS = 700, DRUM_REST = 600;
	/** Samples that are kept, about 20 MB. */
	private static final int KEPT = 10_000_000;

	/** One at a time, and never in the way of the game. */
	private static final ExecutorService STUDIO = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "dfworlds sounds");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final Map<String, Recording> KEEP = new LinkedHashMap<>(16, 0.75F, true);

	/** What the player hears now. */
	private static final List<MadeSound> PLAYING = new ArrayList<>();
	private static final Map<Integer, Slot> SONGS = new HashMap<>();
	private static final Map<Surroundings.Spot, Slot> LOOPS = new HashMap<>();
	private static final Slot MUSIC = new Slot(), DRUMS = new Slot(), SAMPLE = new Slot();

	private static final Random RANDOM = new Random();
	private static Surroundings around = Surroundings.NOTHING;
	private static Director director = new Director(RANDOM);
	/** The mod's own music that plays or is being made, or null. */
	private static Score playing;
	private static boolean isMinecraftPlaying;
	private static long clock;
	private static long drumsUntil;

	/** A place for one sound, which may take a while to make. Whatever is asked for last wins. */
	private static final class Slot {
		private MadeSound sound;
		private int order;
		private boolean waiting;

		boolean isBusy() {
			return waiting || sound != null && !sound.isEnding() && Minecraft.getInstance().getSoundManager().isActive(sound);
		}

		void end() {
			order++;
			waiting = false;
			if (sound != null) {
				sound.end();
				sound = null;
			}
		}

		/** @param then gives the sound, or null if it is too late for it */
		void play(String key, int channels, Supplier<Piece> piece, Function<Recording, MadeSound> then) {
			end();
			int mine = order;
			waiting = true;
			record(key, channels, piece).whenCompleteAsync((recording, failed) -> {
				if (mine != order) {
					return;
				}
				waiting = false;
				if (failed != null) {
					DfWorldsMod.LOGGER.warn("Could not make the sound {}", key, failed);
					return;
				}
				sound = then.apply(recording);
				start(sound);
			}, Minecraft.getInstance());
		}
	}

	private Sounds() {
	}

	static void init() {
		SoundOptions.load();
		ClientPlayNetworking.registerGlobalReceiver(SoundPayloads.Around.TYPE, (message, context) -> around = message.now());
		ClientPlayNetworking.registerGlobalReceiver(SoundPayloads.Sing.TYPE, (sing, context) -> sing(sing));
		ClientPlayNetworking.registerGlobalReceiver(SoundPayloads.Hush.TYPE, (hush, context) -> {
			Slot song = SONGS.remove(hush.singer());
			if (song != null) {
				song.end();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(SoundPayloads.Horn.TYPE, (horn, context) -> blow(horn));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level != null && client.player != null && !client.isPaused()) {
				tick(client);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(Sounds::silence));
	}

	private static void silence() {
		around = Surroundings.NOTHING;
		director = new Director(RANDOM);
		playing = null;
		SONGS.values().forEach(Slot::end);
		SONGS.clear();
		LOOPS.values().forEach(Slot::end);
		LOOPS.clear();
		MUSIC.end();
		DRUMS.end();
		SAMPLE.end();
		// Nothing ticks between two worlds, so nothing would fade.
		PLAYING.forEach(Minecraft.getInstance().getSoundManager()::stop);
		PLAYING.clear();
	}

	// --- Making them -------------------------------------------------------------------------------------------------

	/** @param key the same one stands for the same sound */
	private static CompletableFuture<Recording> record(String key, int channels, Supplier<Piece> piece) {
		return CompletableFuture.supplyAsync(() -> {
			Recording known = KEEP.get(key);
			if (known != null) {
				return known;
			}
			Recording made = Studio.record(piece.get(), channels, key.hashCode());
			// Music never comes back, and is the largest.
			if (channels == 1) {
				KEEP.put(key, made);
				int kept = KEEP.values().stream().mapToInt(r -> r.samples().length).sum();
				for (Iterator<Recording> oldest = KEEP.values().iterator(); kept > KEPT && oldest.hasNext(); ) {
					kept -= oldest.next().samples().length;
					oldest.remove();
				}
			}
			return made;
		}, STUDIO);
	}

	private static void start(MadeSound sound) {
		if (sound != null) {
			PLAYING.add(sound);
			Minecraft.getInstance().getSoundManager().play(sound);
		}
	}

	private static boolean isOn(Group group) {
		return SoundOptions.step(group) > 0 && Minecraft.getInstance().options.getSoundSourceVolume(group.source) > 0;
	}

	// --- Songs and horns ---------------------------------------------------------------------------------------------

	private static void sing(SoundPayloads.Sing sing) {
		if (!isOn(Group.SONGS)) {
			return;
		}
		SONGS.computeIfAbsent(sing.singer(), s -> new Slot()).play("song " + sing.band() + sing.number(), 1, () -> Song.of(sing.band().tradition(), sing.number()), recording -> {
			Entity singer = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(sing.singer());
			return singer == null ? null : MadeSound.by(singer, "song", Group.SONGS, recording, 0.9F, SONG_REACH);
		});
	}

	private static void blow(SoundPayloads.Horn horn) {
		if (isOn(Group.HORNS)) {
			new Slot().play("horn " + horn.band() + horn.call(), 1, () -> horn.call().of(horn.band().tradition()),
				recording -> MadeSound.at("horn", Group.HORNS, recording, false, 1, SoundModule.HORN_REACH, Vec3.atCenterOf(horn.pos())));
		}
	}

	// --- Every tick --------------------------------------------------------------------------------------------------

	private static void tick(Minecraft client) {
		clock++;
		PLAYING.removeIf(sound -> sound.isStopped() || !client.getSoundManager().isActive(sound));
		SONGS.values().removeIf(slot -> !slot.isBusy());
		loops(client);
		singles(client);
		drums();
		music(client);
	}

	private static boolean isLoud() {
		return !SONGS.isEmpty() || around.foes().isPresent();
	}

	/** The talk of a crowd goes on for as long as the player is near. */
	private static void loops(Minecraft client) {
		Vec3 here = client.player.position();
		LOOPS.entrySet().removeIf(entry -> {
			boolean gone = !isOn(Group.TOWNS) || !around.spots().contains(entry.getKey()) || !isNear(entry.getKey(), here, CROWD_REACH + 6);
			if (gone) {
				entry.getValue().end();
			}
			return gone;
		});
		for (Surroundings.Spot spot : around.spots()) {
			if (spot.what().loops() && isOn(Group.TOWNS) && !LOOPS.containsKey(spot) && isNear(spot, here, CROWD_REACH) && PLAYING.size() < MOST) {
				Slot slot = new Slot();
				LOOPS.put(spot, slot);
				slot.play(keyOf(spot.what(), 0), 1, () -> spot.what().of(0), recording -> MadeSound.at(nameOf(spot.what()), Group.TOWNS, recording, true,
					spot.what() == Ambience.TAVERN ? 0.4F : 0.3F, CROWD_REACH, new Vec3(spot.x() + 0.5, spot.y(), spot.z() + 0.5)));
			}
		}
	}

	private static boolean isNear(Surroundings.Spot spot, Vec3 here, double blocks) {
		return here.distanceToSqr(spot.x() + 0.5, spot.y(), spot.z() + 0.5) < blocks * blocks;
	}

	private static int reachOf(Ambience what) {
		return switch (what) {
			case BELL, PIT_DRUM -> BELL_REACH;
			case SMITH -> NEAR_REACH;
			default -> CROWD_REACH;
		};
	}

	/** Now and then, something that is heard once. */
	private static void singles(Minecraft client) {
		if (clock % 10 != 0) {
			return;
		}
		Vec3 here = client.player.position();
		Map<Ambience, Vec3> places = new EnumMap<>(Ambience.class);
		if (isOn(Group.TOWNS)) {
			for (Surroundings.Spot spot : around.spots()) {
				if (!spot.what().loops() && isNear(spot, here, reachOf(spot.what()))) {
					places.put(spot.what(), new Vec3(spot.x() + 0.5, spot.y(), spot.z() + 0.5));
				}
			}
		}
		if (isOn(Group.DEPTHS)) {
			for (Ambience what : around.everywhere()) {
				double turn = RANDOM.nextDouble() * 2 * Math.PI;
				places.put(what, here.add(10 * Math.cos(turn), RANDOM.nextInt(5) - 1, 10 * Math.sin(turn)));
			}
		}
		if (PLAYING.size() >= MOST) {
			return;
		}
		director.next(clock, places.keySet()).ifPresent(what -> {
			int variant = RANDOM.nextInt(what.variants);
			boolean below = around.everywhere().contains(what);
			new Slot().play(keyOf(what, variant), 1, () -> what.of(variant),
				recording -> MadeSound.at(nameOf(what), below ? Group.DEPTHS : Group.TOWNS, recording, false, loudnessOf(what), reachOf(what), places.get(what)));
		});
	}

	private static float loudnessOf(Ambience what) {
		return switch (what) {
			case SMITH, CHIMES, TALK -> 0.45F;
			case BELL, PIT_DRUM -> 0.6F;
			case DRIPS -> 0.5F;
			default -> 0.65F;
		};
	}

	private static String keyOf(Ambience what, int variant) {
		return what + " " + variant;
	}

	private static String nameOf(Ambience what) {
		return what.name().toLowerCase(Locale.ROOT);
	}

	/** Drums while enemies fight nearby, with rests, so that a long siege does not wear anybody out. */
	private static void drums() {
		boolean wanted = around.foes().isPresent() && isOn(Group.HORNS);
		if (DRUMS.isBusy() && (!wanted || clock >= drumsUntil)) {
			DRUMS.end();
			drumsUntil = clock + DRUM_REST;
		} else if (wanted && !DRUMS.isBusy() && clock >= drumsUntil) {
			drumsUntil = clock + DRUM_TICKS;
			Surroundings.Band foes = around.foes().get();
			DRUMS.play("drums " + foes, 1, () -> HornCall.drums(foes.tradition()), recording -> MadeSound.everywhere("drums", Group.HORNS, recording, true, 0.4F));
		}
	}

	private static void music(Minecraft client) {
		long hour = Math.floorMod(client.level.getDefaultClockTime(), (long) DAY);
		boolean night = hour >= NIGHTFALL && hour < MORNING;
		if (playing != null) {
			// A piece that began at dusk may end at night, but the caverns are no place for a song about the road.
			boolean fits = isOn(Group.MUSIC) && !isLoud() && (around.music(night).equals(Optional.of(playing)) || around.music(!night).equals(Optional.of(playing)));
			if (!fits) {
				MUSIC.end();
			}
			if (!MUSIC.isBusy()) {
				playing = null;
				director.musicEnded(clock);
			}
		} else if (isTurn() && !isMinecraftPlaying) {
			around.music(night).ifPresent(score -> {
				playing = score;
				long number = RANDOM.nextLong();
				MUSIC.play("music " + score + number, 2, () -> score.of(number), recording -> MadeSound.everywhere("music", Group.MUSIC, recording, false, 0.5F));
			});
		}
	}

	/** True once the mod would like to play some music. */
	private static boolean isTurn() {
		return isOn(Group.MUSIC) && !isLoud() && around.kind() != Surroundings.Kind.NONE && director.isMusicDue(clock);
	}

	/** @param playing true while Minecraft plays music of its own, which is never cut short */
	public static boolean wantsSilence(boolean playing) {
		isMinecraftPlaying = playing;
		return Sounds.playing != null || isTurn() || !SONGS.isEmpty();
	}

	// --- Samples -----------------------------------------------------------------------------------------------------

	/** Plays a little of this, so that the player hears how loud it is now. */
	static void sample(Group group) {
		if (SoundOptions.step(group) == 0) {
			SAMPLE.end();
			return;
		}
		Surroundings.Band band = new Surroundings.Band("DWARF", 0);
		Supplier<Piece> piece = switch (group) {
			case SONGS -> () -> Song.of(band.tradition(), 0).beginning(6);
			case TOWNS -> () -> Ambience.SMITH.of(0);
			case HORNS -> () -> HornCall.ATTACK.of(band.tradition());
			case DEPTHS -> () -> Ambience.DRIPS.of(0);
			case MUSIC -> () -> Score.WANDERING.of(0).beginning(6);
		};
		SAMPLE.play("sample " + group, 1, piece, recording -> MadeSound.everywhere("sample", group, recording, false, group == Group.MUSIC ? 0.5F : 0.8F));
	}

	static void endSample() {
		SAMPLE.end();
	}

	/** For tests: what is heard now, by name. */
	static List<String> heard() {
		return PLAYING.stream().filter(sound -> !sound.isEnding()).map(sound -> sound.getIdentifier().getPath()).toList();
	}
}
