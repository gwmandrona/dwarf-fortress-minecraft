package io.github.gwmandrona.dfworlds.trade;

import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What hangs on the notice boards of towns. Every kind of work comes from a source of its own, so a new kind only has to
 * {@link #add} one. The board, the signs in the hall and the screen need no change for that.
 */
public final class NoticeBoard {
	/** As many as there are signs in a hall. */
	public static final int MOST = 12;

	/** Puts up one kind of notice. */
	public interface Source {
		/**
		 * What this town asks for now, the most important first.
		 *
		 * @param reader whoever stands before the board, or null for the signs, which are the same for everyone
		 */
		List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader);

		/**
		 * The player promises to do it. The id comes from the client, so it may be old or made up.
		 *
		 * @return what the player is told, or null if there is no such notice any more
		 */
		String accept(ServerPlayer player, StoryLevel story, int site, String id);
	}

	private static final Map<String, Source> SOURCES = new LinkedHashMap<>();

	private NoticeBoard() {
	}

	/** Sources that were added first come first. @param name leads the ids of its notices, so it must not have a colon */
	public static void add(String name, Source source) {
		SOURCES.put(name, source);
	}

	/** Every source gets the same room as long as all of them have something. */
	public static List<Notice> at(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
		List<List<Notice>> all = new ArrayList<>();
		SOURCES.forEach((name, source) -> all.add(source.notices(level, story, site, reader).stream()
			.map(n -> new Notice(name + ":" + n.id(), n.title(), n.text(), n.pay(), n.state())).toList()));
		int[] shown = new int[all.size()];
		int left = MOST;
		for (boolean more = true; more && left > 0;) {
			more = false;
			for (int i = 0; i < shown.length && left > 0; i++) {
				if (shown[i] < all.get(i).size()) {
					shown[i]++;
					left--;
					more = true;
				}
			}
		}
		List<Notice> board = new ArrayList<>();
		for (int i = 0; i < shown.length; i++) {
			board.addAll(all.get(i).subList(0, shown[i]));
		}
		return board;
	}

	/** Null if the notice is gone. */
	static String accept(ServerPlayer player, StoryLevel story, int site, String id) {
		int colon = id.indexOf(':');
		Source source = colon < 0 ? null : SOURCES.get(id.substring(0, colon));
		return source == null ? null : source.accept(player, story, site, id.substring(colon + 1));
	}
}
