package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.*;

/** Makes new names out of the export's own, so newcomers sound like their people. */
final class NameMaker {
	private final Map<String, List<String>> firsts = new HashMap<>();
	private final Map<String, List<String>> lasts = new HashMap<>();
	private final List<String> thingFirsts = new ArrayList<>();
	private final List<String> thingLasts = new ArrayList<>();

	NameMaker(DfWorld export) {
		for (HistoricalFigure figure : export.figures()) {
			if (!figure.deity() && !figure.force()) split(figure.name(), firsts.computeIfAbsent(figure.race(), k -> new ArrayList<>()),
				lasts.computeIfAbsent(figure.race(), k -> new ArrayList<>()), true);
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
	Optional<String> person(String race, Random random) {
		return join(firsts.getOrDefault(race, List.of()), lasts.getOrDefault(race, List.of()), random);
	}

	Optional<String> thing(Random random) {
		return join(thingFirsts, thingLasts, random);
	}

	private static Optional<String> join(List<String> before, List<String> after, Random random) {
		return before.isEmpty() ? Optional.empty()
			: Optional.of(before.get(random.nextInt(before.size())) + after.get(random.nextInt(after.size())));
	}
}
