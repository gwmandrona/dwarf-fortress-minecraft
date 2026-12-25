package io.github.gwmandrona.dfworlds.market;

/** A town has more of something than it can use. @param until seasons since the export when it is over */
public record Plenty(int siteId, Ware ware, int until) {
}
