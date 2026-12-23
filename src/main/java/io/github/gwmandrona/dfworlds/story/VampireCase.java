package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.curse.Casebook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A vampire who hunts in a town that a player knows. Immutable.
 *
 * @param mask      the vampire's false name, as a figure
 * @param town      who can tell something, which is settled at the first death. Empty until then.
 * @param victims   everyone they killed here
 * @param nextNight the day after whose dusk they hunt again
 * @param lastSeen  the last day that a player was in town
 * @param heard     by player, the people who told what they know
 * @param accused   by player, the last day they accused someone who was innocent
 * @param wrong     how many innocents were accused
 * @param loose     true once the vampire was found out, and until they are dead
 */
record VampireCase(int site, int mask, long seed, List<Casebook.Witness> town, List<Integer> victims, long nextNight, long lastSeen,
		Map<String, List<Integer>> heard, Map<String, Long> accused, int wrong, boolean loose) {
	private static final Codec<Casebook.Witness> WITNESS = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(Casebook.Witness::id),
		Codec.INT.optionalFieldOf("rival", -1).forGetter(Casebook.Witness::rival)
	).apply(i, Casebook.Witness::new));

	static final Codec<VampireCase> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("site").forGetter(VampireCase::site),
		Codec.INT.fieldOf("mask").forGetter(VampireCase::mask),
		Codec.LONG.fieldOf("seed").forGetter(VampireCase::seed),
		WITNESS.listOf().optionalFieldOf("town", List.of()).forGetter(VampireCase::town),
		Codec.INT.listOf().optionalFieldOf("victims", List.of()).forGetter(VampireCase::victims),
		Codec.LONG.fieldOf("next_night").forGetter(VampireCase::nextNight),
		Codec.LONG.fieldOf("last_seen").forGetter(VampireCase::lastSeen),
		Codec.unboundedMap(Codec.STRING, Codec.INT.listOf()).optionalFieldOf("heard", Map.of()).forGetter(VampireCase::heard),
		Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("accused", Map.of()).forGetter(VampireCase::accused),
		Codec.INT.optionalFieldOf("wrong", 0).forGetter(VampireCase::wrong),
		Codec.BOOL.optionalFieldOf("loose", false).forGetter(VampireCase::loose)
	).apply(i, VampireCase::new));

	static VampireCase begin(int site, int mask, long seed, long firstNight, long today) {
		return new VampireCase(site, mask, seed, List.of(), List.of(), firstNight, today, Map.of(), Map.of(), 0, false);
	}

	/** Empty until someone died, because nobody knows of anything before that. */
	Casebook book() {
		return town.isEmpty() ? null : new Casebook(seed, mask, town);
	}

	/** @param survivors who can tell something from now on. Counts only the first time. */
	VampireCase killed(int victim, List<Casebook.Witness> survivors, long next) {
		List<Integer> all = new ArrayList<>(victims);
		all.add(victim);
		return new VampireCase(site, mask, seed, town.isEmpty() ? survivors : town, all, next, lastSeen, heard, accused, wrong, loose);
	}

	VampireCase waitingUntil(long night) {
		return new VampireCase(site, mask, seed, town, victims, night, lastSeen, heard, accused, wrong, loose);
	}

	VampireCase seenOn(long day) {
		return new VampireCase(site, mask, seed, town, victims, nextNight, day, heard, accused, wrong, loose);
	}

	List<Integer> heardBy(UUID player) {
		return heard.getOrDefault(player.toString(), List.of());
	}

	VampireCase telling(UUID player, int witness) {
		if (heardBy(player).contains(witness)) return this;
		Map<String, List<Integer>> all = new HashMap<>(heard);
		List<Integer> mine = new ArrayList<>(heardBy(player));
		mine.add(witness);
		all.put(player.toString(), List.copyOf(mine));
		return new VampireCase(site, mask, seed, town, victims, nextNight, lastSeen, all, accused, wrong, loose);
	}

	boolean hasAccusedOn(UUID player, long day) {
		return accused.getOrDefault(player.toString(), -1L) == day;
	}

	VampireCase misled(UUID player, long day) {
		Map<String, Long> all = new HashMap<>(accused);
		all.put(player.toString(), day);
		return new VampireCase(site, mask, seed, town, victims, nextNight, lastSeen, heard, all, wrong + 1, loose);
	}

	VampireCase onTheLoose() {
		return new VampireCase(site, mask, seed, town, victims, nextNight, lastSeen, heard, accused, wrong, true);
	}
}
