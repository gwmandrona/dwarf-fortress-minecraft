package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.List;

/**
 * One moment at the altar of a god.
 *
 * @param x       where the altar is
 * @param god     its name
 * @param title   such as "goddess of mountains and metals"
 * @param icon    an item that stands for the god, as an id without its namespace
 * @param favor   from -100 to 100
 * @param regard  what the god thinks of the player, such as "has noticed you"
 * @param replies what the player can do. {@link TalkView#FAREWELL} only closes the screen.
 */
public record ShrineView(int x, int y, int z, String god, String title, String icon, int favor, String regard, String words,
		List<TalkView.Reply> replies) {
}
