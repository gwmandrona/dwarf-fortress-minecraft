package io.github.gwmandrona.dfworlds.curse;

import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Who is a vampire or a werebeast. The export lists the interactions that act on each figure, and the game names its
 * curses after what they do, such as DEITY_CURSE_VAMPIRE_1 and DEITY_CURSE_WEREBEAST_3.
 *
 * <p>A vampire who hides among people is two figures: the vampire, whose whereabouts nobody knows, and a townsperson
 * with a made-up name, called the mask. So nothing that people or the journal say can give the vampire away by accident.
 */
public final class Curses {
	/** On a figure under a curse, and on the event that laid it. */
	public static final String INTERACTION = "active_interaction";
	/** On a mask: the vampire behind it. */
	public static final String MASK_OF = "mask_of";
	/** On a vampire who is in hiding, so wherever history last saw them does not count. */
	public static final String HIDDEN = "in_hiding";

	/** On the body of a townsperson who is a mask. */
	public static final String MASK_TAG = "dfworlds.mask";
	/** On the body of a vampire who has been seen for what they are. */
	public static final String VAMPIRE_TAG = "dfworlds.vampire";
	/** On the body of a werebeast that turns back into something else at dawn. */
	public static final String WERE_TAG = "dfworlds.were";

	private Curses() {
	}

	public static boolean isVampire(HistoricalFigure figure) {
		return is(figure, "VAMPIRE");
	}

	/** True in either shape. */
	public static boolean isWerebeast(HistoricalFigure figure) {
		return is(figure, "WEREBEAST") || figure.race().toUpperCase(Locale.ROOT).startsWith("WERE");
	}

	private static boolean is(HistoricalFigure figure, String curse) {
		return figure.fields().all(INTERACTION).stream().anyMatch(i -> i.toUpperCase(Locale.ROOT).contains(curse));
	}

	public static boolean isMask(HistoricalFigure figure) {
		return figure.fields().has(MASK_OF);
	}

	/** The vampire behind a mask, or -1. */
	public static int vampireBehind(HistoricalFigure mask) {
		return mask.fields().getInt(MASK_OF);
	}

	public static boolean isHiding(HistoricalFigure figure) {
		return figure.fields().has(HIDDEN);
	}

	static HistoricalFigure with(HistoricalFigure f, String key, String value) {
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		f.fields().forEach((k, v) -> {
			keys.add(k);
			values.add(v);
		});
		keys.add(key);
		values.add(value);
		return new HistoricalFigure(f.id(), f.name(), f.race(), f.caste(), f.sex(), f.birthYear(), f.deathYear(), f.associatedType(), f.deity(), f.force(),
			f.spheres(), f.entityLinks(), f.siteLinks(), f.figureLinks(), f.skills(), f.relationships(), f.heldArtifactIds(), new Fields(keys, values));
	}
}
