package io.github.gwmandrona.dfworlds.sound;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SoundTest {
	private static final List<String> RACES = List.of("DWARF", "HUMAN", "ELF", "GOBLIN");

	private static void check(String name, Recording recording, Piece piece) {
		assertEquals(piece.seconds(), recording.seconds(), 0.01, name);
		double power = 0;
		long sum = 0;
		int loudest = 0;
		for (short s : recording.samples()) {
			power += (double) s * s;
			sum += s;
			loudest = Math.max(loudest, Math.abs(s));
		}
		double level = Math.sqrt(power / recording.samples().length) / Short.MAX_VALUE;
		assertTrue(level > 0.03 && level < 0.16, name + " is too quiet or too loud: " + level);
		assertTrue(loudest < Short.MAX_VALUE, name + " is cut off");
		assertTrue(Math.abs((double) sum / recording.samples().length) < 0.01 * Short.MAX_VALUE, name + " is off centre");
	}

	@Test
	void everythingCanBeHeard() {
		for (Ambience what : Ambience.values()) {
			for (int variant = 0; variant < what.variants; variant++) check(what + " " + variant, Studio.record(what.of(variant), 1, 1), what.of(variant));
		}
		for (String race : RACES) {
			Tradition people = Tradition.of(race, 12);
			for (HornCall call : HornCall.values()) check(race + " " + call, Studio.record(call.of(people), 1, 1), call.of(people));
			check(race + " drums", Studio.record(HornCall.drums(people), 1, 1), HornCall.drums(people));
			Piece song = Song.of(people, 3).beginning(8);
			check(race + " song", Studio.record(song, 1, 1), song);
		}
		for (Score score : Score.values()) {
			Piece piece = score.of(5).beginning(8);
			check(score.name(), Studio.record(piece, 2, 1), piece);
		}
	}

	@Test
	void theSameSongIsAlwaysTheSame() {
		Tradition people = Tradition.of("DWARF", 7);
		assertEquals(Song.of(people, 4), Song.of(Tradition.of("DWARF", 7), 4));
		assertNotEquals(Song.of(people, 4), Song.of(people, 5));
		assertArrayEquals(Studio.record(HornCall.ATTACK.of(people), 1, 9).samples(), Studio.record(HornCall.ATTACK.of(people), 1, 9).samples());
	}

	@Test
	void songsStayInTheirKeyAndEndAtHome() {
		for (String race : RACES) {
			for (int civ = 0; civ < 20; civ++) {
				Tradition people = Tradition.of(race, civ);
				Set<Integer> scale = new HashSet<>();
				for (int step = 0; step < 7; step++) scale.add(Math.floorMod(people.key() + people.mode().at(step), 12));
				for (int number = 0; number < 16; number++) {
					Piece song = Song.of(people, number);
					String name = race + " " + civ + " " + number;
					assertTrue(song.seconds() > 30 && song.seconds() < 90, name + " takes " + song.seconds());
					for (Note note : song.notes()) {
						assertTrue(note.start() >= 0 && note.force() > 0 && note.force() <= 1 && note.start() < song.seconds(), name + " " + note);
						boolean pitched = Set.of(Voice.PAD, Voice.KEYS, Voice.PIANO, Voice.GLASS, Voice.BASS, Voice.CHOIR).contains(note.voice());
						if (!pitched) continue;
						assertTrue(scale.contains(Math.floorMod((int) note.pitch(), 12)), name + " has a wrong note: " + note);
						assertTrue(note.pitch() >= 28 && note.pitch() <= 92, name + " is out of reach: " + note);
					}
					assertEquals(Math.floorMod(people.key(), 12), Math.floorMod((int) song.notes().getLast().pitch(), 12), name);
				}
			}
		}
	}

	/** Two notes of a chord that are only a half step apart grind against each other. */
	@Test
	void chordsAreSoft() {
		for (Tradition.Mode mode : Tradition.Mode.values()) {
			for (int key = 60; key < 72; key++) {
				Harmony harmony = new Harmony(mode, key);
				for (int[] road : mode.roads) {
					for (int chord : road) {
						int[] pitches = harmony.chord(chord, 59);
						for (int i = 1; i < pitches.length; i++) assertTrue(pitches[i] - pitches[i - 1] > 1, mode + " " + chord + " in " + key + ": " + Arrays.toString(pitches));
						assertTrue(pitches[0] >= 53 && pitches[3] <= 77, mode + " " + chord + " in " + key + ": " + Arrays.toString(pitches));
					}
				}
			}
		}
	}

	/** Music in the background has no sudden notes and nothing shrill. */
	@Test
	void musicIsSmooth() {
		for (Score score : Score.values()) {
			for (int number = 0; number < 3; number++) {
				Piece piece = score.of(number);
				String name = score + " " + number;
				assertTrue(piece.seconds() > 80 && piece.seconds() < 180, name + " takes " + piece.seconds());
				short[] samples = Studio.record(piece, 1, number).samples();
				int window = Recording.RATE / 20;
				double before = Double.MAX_VALUE, all = 0, high = 0, low = 0;
				for (int at = Recording.RATE; at + window < samples.length - 8 * Recording.RATE; at += window) {
					double power = 0;
					for (int i = at; i < at + window; i++) {
						double s = samples[i];
						low += 0.4 * (s - low);
						power += s * s;
						high += (s - low) * (s - low);
					}
					assertTrue(power < 8 * before, name + " jumps at " + (double) at / Recording.RATE);
					before = Math.max(power, window * 100_000.0);
					all += power;
				}
				assertTrue(high < 0.03 * all, name + " is shrill: " + high / all);
			}
		}
	}

	@Test
	void eachPeopleHasItsOwnHorn() {
		for (String race : RACES) {
			Set<List<Note>> calls = new HashSet<>();
			for (int civ = 0; civ < 30; civ++) calls.add(HornCall.ATTACK.of(Tradition.of(race, civ)).notes());
			assertTrue(calls.size() > 25, race + " has only " + calls.size());
		}
	}

	@Test
	void instrumentsAreInTune() {
		for (Voice voice : List.of(Voice.PAD, Voice.KEYS, Voice.PIANO, Voice.GLASS, Voice.BASS, Voice.HORN)) {
			for (int pitch : new int[] {45, 57, 69, 81}) {
				float[] sound = voice.play(new Note(voice, 0, 2.5, pitch, 0.7, 0), new Random(3));
				double wanted = new Note(voice, 0, 1, pitch, 1, 0).frequency(), best = 0, found = 0;
				for (double cents = -40; cents <= 40; cents += 2) {
					double f = wanted * Math.pow(2, cents / 1200), re = 0, im = 0;
					for (int i = 0; i < Recording.RATE * 0.7; i++) {
						double window = Math.sin(Math.PI * i / (Recording.RATE * 0.7)), at = 2 * Math.PI * f * i / Recording.RATE;
						re += sound[i + 32000] * window * Math.cos(at);
						im += sound[i + 32000] * window * Math.sin(at);
					}
					if (Math.hypot(re, im) > best) {
						best = Math.hypot(re, im);
						found = cents;
					}
				}
				assertTrue(Math.abs(found) <= 8, voice + " at " + pitch + " is off by " + found);
			}
		}
	}

	/** The end of a loop meets its beginning without a jump. */
	@Test
	void loopsHaveNoSeam() {
		for (Piece piece : List.of(Ambience.TAVERN.of(0), Ambience.MARKET.of(0), HornCall.drums(Tradition.of("GOBLIN", 2)))) {
			assertTrue(piece.loops());
			short[] samples = Studio.record(piece, 1, 1).samples();
			int usual = 0;
			for (int i = 1; i < samples.length; i++) usual = Math.max(usual, Math.abs(samples[i] - samples[i - 1]));
			assertTrue(Math.abs(samples[0] - samples[samples.length - 1]) <= usual);
		}
	}

	@Test
	void nothingIsHeardTooOften() {
		Director director = new Director(new Random(1));
		List<Ambience> around = List.of(Ambience.SMITH, Ambience.TALK, Ambience.BELL, Ambience.CHIMES);
		Map<Ambience, List<Long>> heard = new EnumMap<>(Ambience.class);
		List<Long> all = new ArrayList<>();
		int hour = 20 * 3600;
		for (long now = 0; now < hour; now += 10) {
			long at = now;
			director.next(now, around).ifPresent(what -> {
				heard.computeIfAbsent(what, w -> new ArrayList<>()).add(at);
				all.add(at);
			});
		}
		assertEquals(Set.copyOf(around), heard.keySet());
		heard.forEach((what, times) -> {
			for (int i = 1; i < times.size(); i++) assertTrue(times.get(i) - times.get(i - 1) >= what.shortestPause * 20L, what + " again after " + (times.get(i) - times.get(i - 1)));
			assertTrue(times.size() >= 3600 / what.longestPause / 2, what + " only " + times.size() + " times");
		});
		for (int i = 1; i < all.size(); i++) assertTrue(all.get(i) - all.get(i - 1) >= 120, "Two at once");
		assertEquals(0, heard.get(Ambience.BELL).getFirst(), "The bell is late");
		assertTrue(director.next(hour, List.of()).isEmpty());
	}

	@Test
	void musicLeavesRoomForSilence() {
		Director director = new Director(new Random(2));
		assertFalse(director.isMusicDue(0));
		assertTrue(director.isMusicDue(20 * 160));
		director.musicEnded(5000);
		assertFalse(director.isMusicDue(5000 + 20 * 239));
		assertTrue(director.isMusicDue(5000 + 20 * 481));
	}

	@Test
	void anyRaceHasMusic() {
		assertEquals(Tradition.People.HUMAN, Tradition.People.of(null));
		assertEquals(Tradition.People.HUMAN, Tradition.People.of("KOBOLD"));
		assertEquals(Tradition.People.GOBLIN, Tradition.People.of("goblin"));
	}
}
