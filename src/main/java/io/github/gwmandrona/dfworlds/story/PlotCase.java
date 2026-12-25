package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.plot.Clue;
import io.github.gwmandrona.dfworlds.plot.Trail;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * The trail of a villain that players follow, from whoever did the deed to whoever paid for it, and on to the villain.
 * All players share it. Immutable.
 *
 * @param title      such as "the kidnapping of Urist"
 * @param motive     what the villain is after, or an empty string until someone tells
 * @param scene      where the trail is now
 * @param links      those who were found out
 * @param followers  every player who has asked about it
 * @param accused    by player, the last day they accused someone who was innocent
 * @param wrong      how many innocents were accused
 * @param season     when somebody last found out something
 * @param judged     whoever was found out and waits for the player's word, or -1
 * @param killerWait ticks until the next killers come
 * @param loose      true once the villain fights for their life
 */
record PlotCase(int villain, String title, String motive, Scene scene, List<Integer> links, List<String> followers, Map<String, Long> accused,
		int wrong, int season, int judged, int killerWait, boolean loose) {
	enum Stage {
		/** Who did it? */
		HAND,
		/** Who paid for it? */
		LIEUTENANT,
		/** Who wanted it? */
		VILLAIN
	}

	/**
	 * One town, and one person to find there.
	 *
	 * @param people everyone who could be asked when it began, the culprit included
	 * @param asked  those who told what they know
	 * @param given  clues that came another way, by their place in the trail
	 */
	record Scene(Stage stage, int site, int culprit, List<Integer> people, List<Trail.Witness> trail, List<Integer> asked, List<Integer> given) {
		static final Codec<Trail.Witness> WITNESS = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Trail.Witness::id),
			Codec.STRING.xmap(Clue.Kind::valueOf, Clue.Kind::name).fieldOf("kind").forGetter(w -> w.clue().kind()),
			Codec.STRING.fieldOf("value").forGetter(w -> w.clue().value())
		).apply(i, (id, kind, value) -> new Trail.Witness(id, new Clue(kind, value))));

		static final Codec<Scene> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.xmap(Stage::valueOf, Stage::name).fieldOf("stage").forGetter(Scene::stage),
			Codec.INT.fieldOf("site").forGetter(Scene::site),
			Codec.INT.fieldOf("culprit").forGetter(Scene::culprit),
			Codec.INT.listOf().fieldOf("people").forGetter(Scene::people),
			WITNESS.listOf().fieldOf("trail").forGetter(Scene::trail),
			Codec.INT.listOf().optionalFieldOf("asked", List.of()).forGetter(Scene::asked),
			Codec.INT.listOf().optionalFieldOf("given", List.of()).forGetter(Scene::given)
		).apply(i, Scene::new));

		private boolean isKnown(int index) { return given.contains(index) || asked.contains(trail.get(index).id()); }

		/** Everything found out so far. */
		List<Clue> known() { return IntStream.range(0, trail.size()).filter(this::isKnown).mapToObj(i -> trail.get(i).clue()).toList(); }

		List<Clue> toldBy(int witness) { return trail.stream().filter(w -> w.id() == witness).map(Trail.Witness::clue).toList(); }

		/** Someone else who still has something to tell. */
		Optional<Integer> nextWitness(int not) {
			return IntStream.range(0, trail.size()).filter(i -> !isKnown(i) && trail.get(i).id() != not && trail.get(i).id() >= 0).mapToObj(i -> trail.get(i).id()).findFirst();
		}

		/** Something to stand on, not only a guess. */
		boolean isProven() { return known().size() >= Math.min(2, trail.size()); }

		Scene asking(int person) {
			if (asked.contains(person)) return this;
			return new Scene(stage, site, culprit, people, trail, plus(asked, person), given);
		}

		/** The same with one more clue that no witness has told, if there is any. */
		Scene finding() {
			return IntStream.range(0, trail.size()).filter(i -> !isKnown(i)).mapToObj(i -> new Scene(stage, site, culprit, people, trail, asked, plus(given, i)))
				.findFirst().orElse(this);
		}
	}

	static final Codec<PlotCase> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("villain").forGetter(PlotCase::villain),
		Codec.STRING.fieldOf("title").forGetter(PlotCase::title),
		Codec.STRING.optionalFieldOf("motive", "").forGetter(PlotCase::motive),
		Scene.CODEC.fieldOf("scene").forGetter(PlotCase::scene),
		Codec.INT.listOf().optionalFieldOf("links", List.of()).forGetter(PlotCase::links),
		Codec.STRING.listOf().optionalFieldOf("followers", List.of()).forGetter(PlotCase::followers),
		Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("accused", Map.of()).forGetter(PlotCase::accused),
		Codec.INT.optionalFieldOf("wrong", 0).forGetter(PlotCase::wrong),
		Codec.INT.fieldOf("season").forGetter(PlotCase::season),
		Codec.INT.optionalFieldOf("judged", -1).forGetter(PlotCase::judged),
		Codec.INT.optionalFieldOf("killer_wait", 0).forGetter(PlotCase::killerWait),
		Codec.BOOL.optionalFieldOf("loose", false).forGetter(PlotCase::loose)
	).apply(i, PlotCase::new));

	static PlotCase open(int villain, String title, Scene scene, int season) {
		return new PlotCase(villain, title, "", scene, List.of(), List.of(), Map.of(), 0, season, -1, 0, false);
	}

	private static <T> List<T> plus(List<T> list, T more) {
		List<T> all = new ArrayList<>(list);
		all.add(more);
		return List.copyOf(all);
	}

	boolean isFollowedBy(UUID player) { return followers.contains(player.toString()); }

	PlotCase followedBy(UUID player) {
		return isFollowedBy(player) ? this : new PlotCase(villain, title, motive, scene, links, plus(followers, player.toString()), accused, wrong, season, judged, killerWait, loose);
	}

	PlotCase leftBy(UUID player) {
		return new PlotCase(villain, title, motive, scene, links, followers.stream().filter(f -> !f.equals(player.toString())).toList(), accused, wrong, season, judged, killerWait, loose);
	}

	PlotCase with(Scene now, int when) {
		return new PlotCase(villain, title, motive, now, links, followers, accused, wrong, when, judged, killerWait, loose);
	}

	/** The person who was looked for is found, and the trail goes on somewhere else. */
	PlotCase next(Scene scene, String motive, int judged, int when, int killerWait) {
		return new PlotCase(villain, title, motive, scene, plus(links, this.scene.culprit()), followers, accused, wrong, when, judged, killerWait, loose);
	}

	PlotCase settled() { return new PlotCase(villain, title, motive, scene, links, followers, accused, wrong, season, -1, killerWait, loose); }

	PlotCase waiting(int ticks) { return new PlotCase(villain, title, motive, scene, links, followers, accused, wrong, season, judged, ticks, loose); }

	PlotCase loose(boolean now) { return new PlotCase(villain, title, motive, scene, links, followers, accused, wrong, season, judged, killerWait, now); }

	boolean hasAccusedOn(UUID player, long day) { return accused.getOrDefault(player.toString(), -1L) == day; }

	PlotCase misled(UUID player, long day) {
		Map<String, Long> all = new HashMap<>(accused);
		all.put(player.toString(), day);
		return new PlotCase(villain, title, motive, scene, links, followers, Map.copyOf(all), wrong + 1, season, judged, killerWait, loose);
	}
}
