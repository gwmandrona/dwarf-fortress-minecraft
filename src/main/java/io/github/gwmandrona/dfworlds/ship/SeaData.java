package io.github.gwmandrona.dfworlds.ship;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What is saved about the sea: ships under way, freight that players carry, and buried treasure. */
final class SeaData extends SavedData {
	/** Crates that a player took on board. @param pay silver on arrival */
	record Freight(UUID player, int from, int to, int crates, int pay) {
		private static final Codec<Freight> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf("player").forGetter(Freight::player), Codec.INT.fieldOf("from").forGetter(Freight::from),
			Codec.INT.fieldOf("to").forGetter(Freight::to), Codec.INT.fieldOf("crates").forGetter(Freight::crates), Codec.INT.fieldOf("pay").forGetter(Freight::pay)).apply(i, Freight::new));
	}

	/** Buried once somebody comes near. */
	record Treasure(int x, int z, String captain, long seed) {
		private static final Codec<Treasure> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("x").forGetter(Treasure::x), Codec.INT.fieldOf("z").forGetter(Treasure::z),
			Codec.STRING.fieldOf("captain").forGetter(Treasure::captain), Codec.LONG.fieldOf("seed").forGetter(Treasure::seed)).apply(i, Treasure::new));
	}

	private static final Codec<SeaData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Voyage.CODEC.listOf().optionalFieldOf("voyages", List.of()).forGetter(d -> d.voyages),
		Freight.CODEC.listOf().optionalFieldOf("freight", List.of()).forGetter(d -> d.freight),
		Treasure.CODEC.listOf().optionalFieldOf("treasure", List.of()).forGetter(d -> d.treasure),
		Codec.INT.optionalFieldOf("next", 0).forGetter(d -> d.next)
	).apply(i, SeaData::new));
	private static final SavedDataType<SeaData> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "sea"), () -> new SeaData(List.of(), List.of(), List.of(), 0),
		CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Call {@link #setDirty()} after changing any of these. */
	final List<Voyage> voyages;
	final List<Freight> freight;
	final List<Treasure> treasure;
	private int next;

	private SeaData(List<Voyage> voyages, List<Freight> freight, List<Treasure> treasure, int next) {
		this.voyages = new ArrayList<>(voyages);
		this.freight = new ArrayList<>(freight);
		this.treasure = new ArrayList<>(treasure);
		this.next = next;
	}

	static SeaData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	int nextId() { return next++; }
}
