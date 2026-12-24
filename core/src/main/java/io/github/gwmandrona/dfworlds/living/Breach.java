package io.github.gwmandrona.dfworlds.living;

/**
 * An open way to the underworld.
 *
 * @param lordId the demon who waits below it
 * @param siteId the nearest settlement, or -1
 */
public record Breach(int lordId, int siteId) {
}
