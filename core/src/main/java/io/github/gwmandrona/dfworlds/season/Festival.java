package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.story.Names;
import java.util.List;

/**
 * A holiday in one town. There is always food, dancing and at least one contest.
 *
 * @param name    such as "The Tin Festival"
 * @param year    of history
 * @param ancient true if it is told of in the export, and not one that only follows the seasons
 * @param origin  the event of history that it is held for, or -1 if nobody knows
 */
public record Festival(int siteId, String name, int year, Season season, List<Act> acts, boolean ancient, int origin) {
	public boolean has(Act act) { return acts.contains(act); }

	/** The name in the middle of a sentence: "the Tin Festival". */
	public String within() { return Names.within(name); }

	/** Such as "music, a foot race and a procession". */
	public String program() {
		List<String> words = acts.stream().map(Act::words).toList();
		return words.size() == 1 ? words.getFirst() : String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
	}

	/** Tells this year's festival from the same one in another year or town. */
	public String key() { return siteId + ":" + year + ":" + season.ordinal(); }
}
