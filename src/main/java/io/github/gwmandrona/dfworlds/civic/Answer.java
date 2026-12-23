package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.List;

/**
 * What someone says about matters of the town.
 *
 * @param replies what the player can say next, without the farewell, or null for the usual things
 */
public record Answer(String words, List<TalkView.Reply> replies) {
	static Answer of(String words) {
		return new Answer(words, null);
	}
}
