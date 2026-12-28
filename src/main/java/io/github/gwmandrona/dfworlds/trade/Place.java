package io.github.gwmandrona.dfworlds.trade;

import io.github.gwmandrona.dfworlds.story.StoryLevel;
import net.minecraft.server.level.ServerLevel;

/**
 * A town where a player trades, as it is now.
 *
 * @param race the people who run the trade, such as DWARF
 * @param name what the screen calls it
 * @param hall false if there is only one trader
 */
public record Place(ServerLevel level, StoryLevel story, int site, String race, String name, boolean hall) {
}
