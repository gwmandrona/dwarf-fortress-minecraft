package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Architect;
import io.github.gwmandrona.dfworlds.building.Decay;
import io.github.gwmandrona.dfworlds.building.Depths;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Keeps the last few drawings, because a building is asked for once for each chunk that it reaches into. */
public final class Drawings {
	/** Enough for the towns around a few players. */
	private static final int KEPT = 192;

	/** @param form 0 for a building, 1 for a room in the rock and 2 for a great hall */
	private record Key(int form, Look look, int width, int depth, int storeys, Decay decay) {}

	/** Drawn at most once, also if several chunks ask at the same time. */
	private static final class Page {
		private Drawing drawing;

		synchronized Drawing read(Supplier<Drawing> draw) {
			if (drawing == null) drawing = draw.get();
			return drawing;
		}
	}

	private static final Map<Key, Page> PAGES = new LinkedHashMap<>(256, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Key, Page> eldest) { return size() > KEPT; }
	};

	private Drawings() {}

	private static Drawing read(Key key, Supplier<Drawing> draw) {
		Page page;
		synchronized (PAGES) {
			page = PAGES.computeIfAbsent(key, k -> new Page());
		}
		return page.read(draw);
	}

	static Decay decay(SiteFate.Kind kind) {
		return switch (kind) {
			case STANDING, WILD -> Decay.WHOLE;
			case PLUNDERED -> Decay.ROBBED;
			case ABANDONED -> Decay.EMPTY;
			case SACKED -> Decay.SACKED;
			case RAVAGED -> Decay.BURNT;
		};
	}

	/** A building above the ground. Do not change it. */
	public static Drawing of(Plot plot, SiteFate.Kind kind) {
		Decay decay = decay(kind);
		return read(new Key(0, plot.look(), plot.width(), plot.depth(), plot.storeys(), decay), () -> Architect.draw(plot.look(), plot.width(), plot.depth(), plot.storeys(), decay));
	}

	public static Drawing whole(Plot plot) { return of(plot, SiteFate.Kind.STANDING); }

	static Drawing room(Plot plot, Decay decay) {
		return read(new Key(1, plot.look(), plot.width(), plot.depth(), 1, decay), () -> Depths.room(plot.look(), plot.width(), plot.depth(), decay));
	}

	/** What a room in the rock looks like while people live there. */
	public static Drawing room(Plot plot) { return room(plot, Decay.WHOLE); }

	static Drawing greatHall(Look look, boolean ruined) {
		return read(new Key(2, look, 0, 0, 1, ruined ? Decay.EMPTY : Decay.WHOLE), () -> Depths.greatHall(look, ruined));
	}

	/** Rooms in the rock and buildings keep these at the same places from the door, so both are asked. */
	static List<int[]> find(Plot plot, Stuff stuff) { return Architect.find(standing(plot), stuff); }

	/** Without damage, whether it stands on the ground or was carved out of the rock. */
	public static Drawing standing(Plot plot) { return plot.storeys() == Layout.ROOM ? room(plot) : whole(plot); }

	/** Where the people of a house work, from its middle. */
	public static Optional<int[]> workplace(Plot plot) {
		return plot.look() == null ? Optional.empty() : Architect.workplace(plot.storeys() == Layout.ROOM ? room(plot) : whole(plot), plot.look().kind());
	}

	/** Where guests can stand on the ground floor of a building, from its middle, or nothing if it is of the first kind. */
	public static List<int[]> floor(Plot plot) {
		return plot.look() == null ? List.of() : Architect.room(plot.storeys() == Layout.ROOM ? room(plot) : whole(plot));
	}
}
