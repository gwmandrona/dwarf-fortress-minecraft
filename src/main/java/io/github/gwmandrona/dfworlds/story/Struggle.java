package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.living.Form;
import io.github.gwmandrona.dfworlds.living.Ingredient;
import io.github.gwmandrona.dfworlds.living.StrangeMood;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * How far a strange mood has come. It is saved, so it goes on after the world is loaded again.
 *
 * @param given   how much of each want the maker has
 * @param items   the first item given for each want, or an empty string
 * @param left    ticks until the maker loses their mind or, once they have everything, until they are done
 * @param helper  name of the last player who brought something, or an empty string
 * @param markers the map marker of each player who has one, by the player's id
 */
record Struggle(StrangeMood mood, List<Integer> given, List<String> items, int left, String helper, Map<String, Integer> markers) {
	private static final Codec<StrangeMood.Want> WANT = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.xmap(Ingredient::valueOf, Ingredient::name).fieldOf("what").forGetter(StrangeMood.Want::what),
		Codec.INT.fieldOf("count").forGetter(StrangeMood.Want::count)
	).apply(i, StrangeMood.Want::new));
	private static final Codec<StrangeMood> MOOD = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("figure").forGetter(StrangeMood::figureId),
		Codec.INT.fieldOf("site").forGetter(StrangeMood::siteId),
		Codec.STRING.xmap(StrangeMood.Kind::valueOf, StrangeMood.Kind::name).fieldOf("kind").forGetter(StrangeMood::kind),
		Codec.STRING.fieldOf("name").forGetter(StrangeMood::name),
		Codec.STRING.xmap(Form::valueOf, Form::name).fieldOf("form").forGetter(StrangeMood::form),
		WANT.listOf().fieldOf("wants").forGetter(StrangeMood::wants)
	).apply(i, StrangeMood::new));
	static final Codec<Struggle> CODEC = RecordCodecBuilder.create(i -> i.group(
		MOOD.fieldOf("mood").forGetter(Struggle::mood),
		Codec.INT.listOf().fieldOf("given").forGetter(Struggle::given),
		Codec.STRING.listOf().fieldOf("items").forGetter(Struggle::items),
		Codec.INT.fieldOf("left").forGetter(Struggle::left),
		Codec.STRING.fieldOf("helper").forGetter(Struggle::helper),
		Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("markers").forGetter(Struggle::markers)
	).apply(i, Struggle::new));

	Struggle(StrangeMood mood, int left) {
		this(mood, mood.wants().stream().map(w -> 0).toList(), mood.wants().stream().map(w -> "").toList(), left, "", Map.of());
	}

	/** How much of this want is still missing. */
	int missing(int want) { return mood.wants().get(want).count() - given.get(want); }

	/** The wants that are not met yet, by their place in the list. */
	List<Integer> open() { return IntStream.range(0, given.size()).filter(i -> missing(i) > 0).boxed().toList(); }

	/** True once the maker has everything. */
	boolean isWorking() { return open().isEmpty(); }

	Struggle waiting(int ticks) { return new Struggle(mood, given, items, ticks, helper, markers); }

	Struggle receiving(int want, String item, int count, String player) {
		List<Integer> more = new ArrayList<>(given);
		more.set(want, given.get(want) + count);
		List<String> used = new ArrayList<>(items);
		// As in Dwarf Fortress, the first one decides.
		if (used.get(want).isEmpty()) used.set(want, item);
		return new Struggle(mood, List.copyOf(more), List.copyOf(used), left, player, markers);
	}

	Struggle markedFor(String player, int marker) {
		Map<String, Integer> more = new HashMap<>(markers);
		more.put(player, marker);
		return new Struggle(mood, given, items, left, helper, Map.copyOf(more));
	}
}
