package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;

/** What towns close to a cursed land know about it. */
public final class Neighbors {
	/** World tiles. */
	private static final int CLOSE = 4;
	private static final int MINUTE = 1200;

	/** @param dx world tiles from the town, as is dz */
	private record Near(Blight blight, Coord tile, int dx, int dz) {}

	private Neighbors() {
	}

	private static Optional<Near> nearest(ServerLevel level, StoryLevel.PlacedSite town) {
		Coord home = Landscape.tileAt(level, town.centerX(), town.centerZ());
		Near best = null;
		for (int dx = -CLOSE; dx <= CLOSE; dx++) {
			for (int dz = -CLOSE; dz <= CLOSE; dz++) {
				if (best != null && Math.hypot(dx, dz) >= Math.hypot(best.dx, best.dz)) continue;
				Coord tile = new Coord(home.x() + dx, home.y() + dz);
				Blight blight = CursedLands.at(level, tile).orElse(null);
				if (blight != null) best = new Near(blight, tile, dx, dz);
			}
		}
		return Optional.ofNullable(best);
	}

	/** True for a town whose people know a cursed land. */
	public static boolean has(ServerLevel level, StoryLevel.PlacedSite town) { return nearest(level, town).isPresent(); }

	/** True for a town whose people need to keep something off their skin. */
	public static boolean needsHoods(ServerLevel level, StoryLevel.PlacedSite town) {
		return nearest(level, town).filter(near -> near.blight.rain() != null || near.blight.cloud() != null).isPresent();
	}

	/** What someone from there says about it, and when it will happen next. */
	public static String tell(ServerLevel level, StoryLevel.PlacedSite town) {
		Near near = nearest(level, town).orElse(null);
		if (near == null) return "Nothing that I know of. The land has healed, thank the gods.";
		String name = CursedLands.regionOf(level, near.tile).map(region -> Names.title(region.name())).orElse("the land out there");
		int tile = WorldScale.DEFAULT_BLOCKS_PER_TILE;
		String where = near.dx == 0 && near.dz == 0 ? "We live right in it" : "It begins " + Compass.describe(near.dx * tile, near.dz * tile);
		return "A curse lies on " + name + ". " + where + ". " + String.join(" ", near.blight.describe()) + " " + near.blight.advice() + " " + forecast(level, near.blight)
			+ " Sliver barbs grow there right after, and traders pay well for them.";
	}

	private static String forecast(ServerLevel level, Blight blight) {
		Forecast.Spell spell = CursedLands.next(level, blight).orElse(null);
		if (spell == null) return "It has been quiet for a long time.";
		String what = switch (spell.kind()) {
			case RAIN -> "the rain";
			case CLOUD -> "the " + blight.cloud().name();
			case RISING -> "the dead";
		};
		long now = level.getGameTime();
		if (spell.isOn(now)) return "Stay away for now: " + what + (spell.kind() == Blight.Kind.RISING ? " are up." : " is there.");
		long minutes = Math.max(1, Math.round((spell.start() - now) / (double) MINUTE));
		return "By the signs, " + what + " will come in about " + (minutes == 1 ? "a minute." : (minutes < 10 ? minutes : Math.round(minutes / 5.0) * 5) + " minutes.");
	}
}
