package io.github.gwmandrona.dfworlds.ui;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** The markers each player put on the world map, saved with the level. */
public final class MapMarkers extends SavedData {
	/** Far more than fit on the map, but a client cannot fill the save with them. */
	static final int MOST = 200;

	private static final Codec<MapMarker> MARKER = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(MapMarker::id),
		Codec.STRING.fieldOf("name").forGetter(MapMarker::name),
		Codec.INT.fieldOf("x").forGetter(MapMarker::x),
		Codec.INT.fieldOf("y").forGetter(MapMarker::y),
		Codec.INT.fieldOf("z").forGetter(MapMarker::z),
		Codec.STRING.xmap(MapMarker.Color::valueOf, MapMarker.Color::name).fieldOf("color").forGetter(MapMarker::color),
		Codec.BOOL.optionalFieldOf("followed", false).forGetter(MapMarker::followed)
	).apply(i, MapMarker::new));

	public static final Codec<MapMarkers> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, MARKER.listOf())
		.xmap(MapMarkers::new, markers -> markers.byPlayer);

	private static final SavedDataType<MapMarkers> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "map_markers"), MapMarkers::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, List<MapMarker>> byPlayer = new HashMap<>();

	public MapMarkers() {
	}

	private MapMarkers(Map<UUID, List<MapMarker>> saved) {
		saved.forEach((player, markers) -> byPlayer.put(player, new ArrayList<>(markers)));
	}

	public static MapMarkers of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	public List<MapMarker> of(UUID player) {
		return Collections.unmodifiableList(byPlayer.getOrDefault(player, List.of()));
	}

	/** Adds a new marker, or changes the one with the same id. Returns false if there is no such marker, or no room. */
	public boolean save(UUID player, MapMarker marker) {
		List<MapMarker> markers = byPlayer.computeIfAbsent(player, id -> new ArrayList<>());
		MapMarker clean = marker.named(MapMarker.clean(marker.name()));
		if (marker.id() == MapMarker.NEW) {
			if (markers.size() >= MOST) {
				return false;
			}
			markers.add(clean.withId(markers.stream().mapToInt(MapMarker::id).max().orElse(0) + 1));
		} else {
			int index = markers.stream().map(MapMarker::id).toList().indexOf(marker.id());
			if (index < 0) {
				return false;
			}
			markers.set(index, clean);
		}
		setDirty();
		return true;
	}

	public void remove(UUID player, int id) {
		if (byPlayer.getOrDefault(player, new ArrayList<>()).removeIf(marker -> marker.id() == id)) {
			setDirty();
		}
	}
}
