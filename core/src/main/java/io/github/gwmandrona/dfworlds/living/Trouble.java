package io.github.gwmandrona.dfworlds.living;

/**
 * The last thing that made people afraid to live in a town.
 *
 * @param season    seasons since the export when it happened
 * @param cause     the type of the event, such as {@link Events#PLUNDERED}
 * @param culpritId the civilization that did it or, for {@link Events#BEAST_ATTACKED}, the beast
 */
record Trouble(int season, String cause, int culpritId) {
}
