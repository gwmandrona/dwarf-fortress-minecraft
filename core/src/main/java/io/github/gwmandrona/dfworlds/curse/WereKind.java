package io.github.gwmandrona.dfworlds.curse;

import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.Locale;

/** The animals that werebeasts turn into, as far as Minecraft has a body for them. Saved by name, so never rename one. */
public enum WereKind {
	WEREWOLF("werewolf", Metal.GOLD),
	WEREBEAR("werebear", Metal.COPPER),
	WEREBOAR("wereboar", Metal.IRON);

	/** In Dwarf Fortress, each kind cannot stand the touch of one metal. */
	public enum Metal {
		GOLD("golden_"), COPPER("copper_"), IRON("iron_");

		private final String prefix;

		Metal(String prefix) {
			this.prefix = prefix;
		}

		/** @param item id of a Minecraft item, without its namespace */
		public boolean isMadeInto(String item) {
			return item.startsWith(prefix);
		}

		public String word() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	private final String title;
	private final Metal weakness;

	WereKind(String title, Metal weakness) {
		this.title = title;
		this.weakness = weakness;
	}

	public String title() {
		return title;
	}

	public Metal weakness() {
		return weakness;
	}

	/** What this figure turns into. Kinds without a body of their own, such as werelizards, get one of the others. Always the same. */
	public static WereKind of(DfWorld world, HistoricalFigure figure) {
		Creature creature = world.creature(figure.race());
		String name = (figure.race() + " " + (creature == null ? "" : creature.singular())).toLowerCase(Locale.ROOT);
		for (WereKind kind : values()) {
			if (name.contains(kind.title.substring("were".length()))) {
				return kind;
			}
		}
		// Everyone under the same curse turns into the same animal.
		String curse = figure.fields().all(Curses.INTERACTION).stream().filter(i -> i.toUpperCase(Locale.ROOT).contains("WEREBEAST")).findFirst().orElse(figure.race());
		return values()[Math.floorMod(curse.toUpperCase(Locale.ROOT).hashCode(), values().length)];
	}
}
