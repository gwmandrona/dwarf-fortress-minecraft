package io.github.gwmandrona.dfworlds.ship;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Where the ships of the players lie, so that everybody finds theirs again on the map. */
final class Fleet extends SavedData {
	/** @param marker on the owner's map, or {@link MapMarker#NEW} if they took it away */
	record Berth(UUID ship, UUID owner, String name, int x, int y, int z, int marker) {
		static final Codec<Berth> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("ship").forGetter(Berth::ship),
			UUIDUtil.CODEC.fieldOf("owner").forGetter(Berth::owner),
			Codec.STRING.fieldOf("name").forGetter(Berth::name),
			Codec.INT.fieldOf("x").forGetter(Berth::x),
			Codec.INT.fieldOf("y").forGetter(Berth::y),
			Codec.INT.fieldOf("z").forGetter(Berth::z),
			Codec.INT.fieldOf("marker").forGetter(Berth::marker)
		).apply(i, Berth::new));
	}

	/** A ship that was turned back into blocks. @param helm where its helm stands */
	record Mooring(BlockPos helm, String name) {
		static final Codec<Mooring> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("helm").forGetter(Mooring::helm), Codec.STRING.fieldOf("name").forGetter(Mooring::name))
			.apply(i, Mooring::new));
	}

	private static final Codec<Fleet> CODEC = RecordCodecBuilder.create(i -> i.group(
		Berth.CODEC.listOf().optionalFieldOf("ships", List.of()).forGetter(f -> List.copyOf(f.berths)),
		Mooring.CODEC.listOf().optionalFieldOf("moored", List.of()).forGetter(f -> List.copyOf(f.moored))
	).apply(i, Fleet::new));
	private static final SavedDataType<Fleet> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "fleet"), () -> new Fleet(List.of(), List.of()), CODEC,
		DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Berth> berths;
	private final List<Mooring> moored;
	private ServerLevel level;

	private Fleet(List<Berth> berths, List<Mooring> moored) {
		this.berths = new ArrayList<>(berths);
		this.moored = new ArrayList<>(moored);
	}

	static Fleet of(ServerLevel level) {
		Fleet fleet = level.getDataStorage().computeIfAbsent(TYPE);
		fleet.level = level;
		return fleet;
	}

	List<Berth> of(UUID owner) { return berths.stream().filter(b -> b.owner.equals(owner)).toList(); }

	/** Writes down where a ship is now. */
	void note(Ship ship) {
		if (ship.owner() == null) return;
		Berth old = berths.stream().filter(b -> b.ship.equals(ship.getUUID())).findFirst().orElse(null);
		int x = ship.getBlockX(), y = ship.getBlockY() + (ship.hull() == null ? 0 : ship.hull().waterline + 1), z = ship.getBlockZ();
		// Nobody needs to be told where the ship is that they stand on.
		boolean aboard = ship.getPassengers().stream().anyMatch(e -> e.getUUID().equals(ship.owner()));
		boolean shown = old != null && MapMarkers.of(level).of(ship.owner()).stream().anyMatch(m -> m.id() == old.marker && m.followed() == aboard);
		if (old != null && !shown && old.x == x && old.z == z && old.name.equals(ship.title()) && old.owner.equals(ship.owner())) return;
		int marker = mark(ship, old, x, y, z, !aboard);
		berths.remove(old);
		berths.add(new Berth(ship.getUUID(), ship.owner(), ship.title(), x, y, z, marker));
		setDirty();
	}

	private int mark(Ship ship, Berth old, int x, int y, int z, boolean followed) {
		MapMarkers markers = MapMarkers.of(level);
		UUID owner = ship.owner();
		if (old == null || !old.owner.equals(owner)) {
			if (old != null) markers.remove(old.owner, old.marker);
			return markers.save(owner, new MapMarker(MapMarker.NEW, ship.title(), x, y, z, MapMarker.Color.LIGHT_BLUE, followed)) ? markers.of(owner).getLast().id() : MapMarker.NEW;
		}
		// Players can take a marker away.
		if (markers.of(owner).stream().noneMatch(m -> m.id() == old.marker)) return MapMarker.NEW;
		markers.save(owner, new MapMarker(old.marker, ship.title(), x, y, z, MapMarker.Color.LIGHT_BLUE, followed));
		return old.marker;
	}

	void moor(BlockPos helm, String name) {
		moored.removeIf(m -> m.helm.equals(helm));
		moored.add(new Mooring(helm, name));
		setDirty();
	}

	/** The name of the ship that was moored with its helm here, or null for a new one. */
	String unmoor(BlockPos helm) {
		Mooring found = moored.stream().filter(m -> m.helm.equals(helm)).findFirst().orElse(null);
		if (found == null) return null;
		moored.remove(found);
		setDirty();
		return found.name;
	}

	void remove(UUID ship) {
		berths.removeIf(berth -> {
			if (!berth.ship.equals(ship)) return false;
			if (berth.marker != MapMarker.NEW) MapMarkers.of(level).remove(berth.owner, berth.marker);
			setDirty();
			return true;
		});
	}
}
