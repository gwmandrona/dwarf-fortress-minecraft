package io.github.gwmandrona.dfworlds.ui;

/** Somewhere the player's compass points to: an open promise, or a marker they pinned. */
public record CompassMark(String name, int rgb, int x, int y, int z) {
}
