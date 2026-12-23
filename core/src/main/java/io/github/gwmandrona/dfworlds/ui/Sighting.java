package io.github.gwmandrona.dfworlds.ui;

/** Someone near the player whom the mini-map or the compass shows. The client knows where they are by their entity id. */
public record Sighting(int entityId, Kind kind) {
	public enum Kind { PERSON, COMPANION, ENEMY }
}
