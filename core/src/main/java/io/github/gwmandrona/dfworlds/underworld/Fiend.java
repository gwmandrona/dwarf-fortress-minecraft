package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.util.Comparator;
import java.util.List;

/** The nameless demons of the underworld. */
public enum Fiend {
	/** Charges and tosses people about. */
	BRUTE("tusked fiend", true),
	/** Fights with a blade. */
	REAVER("black fiend", true),
	/** A leaping lump of slag that splits. */
	SLAG("slag fiend", true),
	/** Flies and throws fire. It stays below, or it would burn down towns. */
	FLAME("fire fiend", false);

	private final String fallback;
	private final boolean climbsOut;

	Fiend(String fallback, boolean climbsOut) {
		this.fallback = fallback;
		this.climbsOut = climbsOut;
	}

	/** True for those who are met above ground. */
	public boolean climbsOut() {
		return climbsOut;
	}

	/** What it is called in this world. Each world has its own kinds of demons, and the export names them. */
	public String nameIn(DfWorld world) {
		List<String> names = world.creatures().stream().filter(creature -> Demons.isDemon(creature.id()) && !creature.singular().isBlank())
			.sorted(Comparator.comparing(Creature::id)).map(Creature::singular).distinct().toList();
		return ordinal() < names.size() ? names.get(ordinal()) : fallback;
	}
}
