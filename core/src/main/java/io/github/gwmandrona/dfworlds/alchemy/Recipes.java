package io.github.gwmandrona.dfworlds.alchemy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Good mixtures of a world, for those who wrote them down long ago. */
public final class Recipes {
	private static final int TRIES = 4000;

	/** @param parts the first one goes in first */
	public record Recipe(List<Substance> parts, Form form, Outcome outcome) {}

	private Recipes() {}

	/** A strong mixture with a temper, of things that can be found. The same dice give the same one. */
	public static Recipe of(Rules rules, Random random) {
		Form form = Form.values()[random.nextInt(Form.values().length)];
		int goal = random.nextInt(Rules.ESSENCES);
		Recipe best = null;
		for (int i = 0; i < TRIES; i++) {
			List<Substance> parts = new ArrayList<>();
			int count = 3 + random.nextInt(2);
			while (parts.size() < count) {
				Substance next = Substance.ALL.get(random.nextInt(Substance.ALL.size()));
				if (!next.potent() && !parts.contains(next)) parts.add(next);
			}
			Outcome outcome = rules.mix(parts);
			if (outcome.kind() != Outcome.Kind.BREW || outcome.first() != goal || outcome.second() < 0) continue;
			if (best == null || outcome.strength() > best.outcome.strength()) best = new Recipe(List.copyOf(parts), form, outcome);
			if (outcome.strength() == 3) break;
		}
		return best != null ? best : of(rules, random);
	}
}
