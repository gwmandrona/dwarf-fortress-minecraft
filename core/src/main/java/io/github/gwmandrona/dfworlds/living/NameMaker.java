package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import java.util.*;

/** Makes new names out of the export's own, so newcomers sound like their people. */
public final class NameMaker {
	/** Two words in one, like the names that players remember best. */
	private static final List<String> PLACE_FIRSTS = List.of("stone", "iron", "gold", "deep", "ember", "hammer", "oak", "boat", "crown", "salt", "thunder", "lantern");
	private static final List<String> PLACE_LASTS = List.of("hold", "gate", "hall", "delve", "murdered", "forged", "watch", "rest", "bastion", "home", "mantle", "reach");

	private final Map<String, List<String>> firsts = new HashMap<>();
	private final Map<String, List<String>> lasts = new HashMap<>();
	private final List<String> beastFirsts = new ArrayList<>();
	private final List<String> beastLasts = new ArrayList<>();
	private final List<String> thingFirsts = new ArrayList<>();
	private final List<String> thingLasts = new ArrayList<>();

	public NameMaker(DfWorld export) {
		for (HistoricalFigure figure : export.figures()) {
			if (figure.deity() || figure.force()) continue;
			// There are too few beasts of each kind to name another one after them.
			if (Beasts.isBeast(figure)) split(figure.name(), beastFirsts, beastLasts, true);
			else split(figure.name(), firsts.computeIfAbsent(figure.race(), k -> new ArrayList<>()), lasts.computeIfAbsent(figure.race(), k -> new ArrayList<>()), true);
		}
		for (Artifact artifact : export.artifacts()) split(artifact.name(), thingFirsts, thingLasts, false);
	}

	/** People have a first name before the first space. Things have a noun after the last one. */
	private static void split(String name, List<String> before, List<String> after, boolean atFirst) {
		int space = name == null ? -1 : atFirst ? name.indexOf(' ') : name.lastIndexOf(' ');
		if (space <= 0) return;
		before.add(name.substring(0, space));
		after.add(name.substring(space));
	}

	/** Empty if the export names nobody of this race. */
	public Optional<String> person(String race, Random random) {
		return join(firsts.getOrDefault(race, List.of()), lasts.getOrDefault(race, List.of()), random);
	}

	/** Beasts keep their kind of byname, but can have a first name from anywhere, so two of them rarely share both. */
	Optional<String> beast(Random random) {
		List<String> any = new ArrayList<>(beastFirsts);
		new TreeMap<>(firsts).values().forEach(any::addAll);
		return beastLasts.isEmpty() ? Optional.empty() : join(any, beastLasts, random);
	}

	Optional<String> thing(Random random) {
		return join(thingFirsts, thingLasts, random);
	}

	static String place(Random random) {
		return PLACE_FIRSTS.get(random.nextInt(PLACE_FIRSTS.size())) + PLACE_LASTS.get(random.nextInt(PLACE_LASTS.size()));
	}

	private static Optional<String> join(List<String> before, List<String> after, Random random) {
		return before.isEmpty() ? Optional.empty()
			: Optional.of(before.get(random.nextInt(before.size())) + after.get(random.nextInt(after.size())));
	}
}
