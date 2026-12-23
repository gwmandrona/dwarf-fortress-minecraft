package io.github.gwmandrona.dfworlds.lore;

import java.util.List;
import java.util.Set;

/**
 * Something a player can read.
 *
 * @param author   who wrote it, or an empty string
 * @param eventIds the events it tells of
 * @param teaches  true if whoever reads it can learn to raise the dead
 */
public record Book(String title, String author, List<String> pages, Set<Integer> eventIds, boolean teaches) {
}
