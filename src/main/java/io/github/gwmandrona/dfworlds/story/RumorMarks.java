package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** Puts each rumor on the player's map as an ordinary marker, and takes it off once they have been there. */
final class RumorMarks {
	/** More than this many at once would point everywhere. The others are only on the map. */
	private static final int MOST_FOLLOWED = 3;

	private RumorMarks() {}

	/** Returns false if there is no room for another marker. */
	static boolean add(ServerPlayer player, StoryData.Journal journal, StoryLevel.PlacedSite place, Rumors.Rumor rumor) {
		MapMarkers markers = MapMarkers.of(player.level());
		long followed = markers.of(player.getUUID()).stream().filter(m -> m.followed() && journal.rumors().containsValue(m.id())).count();
		boolean saved = markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, rumor.label(), place.centerX(), place.gateY() + 1, place.centerZ(),
			color(rumor.kind()), followed < MOST_FOLLOWED));
		List<MapMarker> now = markers.of(player.getUUID());
		journal.rumors().put(rumor.siteId(), saved ? now.getLast().id() : MapMarker.NEW);
		return saved;
	}

	/** Leaves a marker alone if the player moved it to some other use. */
	static void arrived(ServerPlayer player, StoryData.Journal journal, int site) {
		Integer id = journal.rumors().get(site);
		if (id == null || id == MapMarker.NEW) return;
		MapMarkers markers = MapMarkers.of(player.level());
		StoryModule.storyOf(player.level()).flatMap(story -> story.place(site)).ifPresent(place -> markers.of(player.getUUID()).stream()
			.filter(m -> m.id() == id && m.x() == place.centerX() && m.z() == place.centerZ()).findFirst()
			.ifPresent(m -> markers.remove(player.getUUID(), m.id())));
		// Another marker may get the same id later.
		journal.rumors().put(site, MapMarker.NEW);
		StoryData.of(player.level()).setDirty();
	}

	/** Takes away the markers of every rumor. */
	static void forget(ServerPlayer player, StoryData.Journal journal) { List.copyOf(journal.rumors().keySet()).forEach(site -> arrived(player, journal, site)); }

	private static MapMarker.Color color(Rumors.Kind kind) {
		return switch (kind) {
			case BEAST -> MapMarker.Color.RED;
			case BANDITS -> MapMarker.Color.ORANGE;
			case TREASURE -> MapMarker.Color.PURPLE;
			case RUIN -> MapMarker.Color.WHITE;
			case NECROMANCER -> MapMarker.Color.LIME;
			case DUNGEON -> MapMarker.Color.PURPLE;
		};
	}
}
