package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.Comparator;

/** Where in the caverns a beast was last seen. */
public final class Caverns {
	/** On a figure who lives below ground: the id of its {@link UndergroundRegion}. */
	public static final String REGION = "cavern_region";
	/** On the same figure: which of the three caverns that is, from 0 for the highest. */
	public static final String LAYER = "cavern_layer";
	private static final String[] ORDER = {"first", "second", "third"};

	private Caverns() {}

	public static boolean isBelow(HistoricalFigure figure) { return figure.fields().has(LAYER); }

	/** From 0 for the highest to 2. If history does not say, the id decides. */
	public static int layerOf(HistoricalFigure figure) {
		return isBelow(figure) ? Math.clamp(figure.fields().getInt(LAYER), 0, ORDER.length - 1) : Math.floorMod(figure.id(), ORDER.length);
	}

	/** True if the figure was last seen somewhere below this world tile. */
	public static boolean isUnder(DfWorld world, HistoricalFigure figure, Coord tile) {
		int region = figure.fields().getInt(REGION);
		return tile != null && region >= 0 && world.undergroundRegions().stream().anyMatch(r -> r.id() == region && r.tiles().contains(tile));
	}

	/** Such as "the second cavern, far below Hammerfall". It names the closest known place to whoever asks. */
	static String describe(History history, HistoricalFigure figure, int askerSite) {
		String cavern = "the " + ORDER[layerOf(figure)] + " cavern";
		Coord from = history.site(askerSite).map(Site::coord).orElse(null);
		return history.world().sites().stream().filter(s -> from != null && !s.name().isBlank() && isUnder(history.world(), figure, s.coord()))
			.min(Comparator.comparingInt((Site s) -> Math.max(Math.abs(s.coord().x() - from.x()), Math.abs(s.coord().y() - from.y()))).thenComparingInt(Site::id))
			.map(s -> cavern + ", far below " + history.siteName(s.id())).orElse(cavern + ", deep under the earth");
	}
}
