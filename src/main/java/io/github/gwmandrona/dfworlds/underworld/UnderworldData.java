package io.github.gwmandrona.dfworlds.underworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Every way to the underworld that was opened, and who knows of the spires. Saved with the land above. */
public final class UnderworldData extends SavedData {
	/** Call {@link #setDirty()} after changing one. */
	static final class Gate {
		private static final Codec<Gate> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("x").forGetter(g -> g.shaft.x()),
			Codec.INT.fieldOf("z").forGetter(g -> g.shaft.z()),
			Codec.INT.fieldOf("top").forGetter(g -> g.shaft.top()),
			Codec.INT.fieldOf("lid").forGetter(g -> g.shaft.lid()),
			Codec.INT.fieldOf("side").forGetter(g -> g.shaft.side()),
			BlockPos.CODEC.fieldOf("keep").forGetter(g -> g.keep),
			Codec.INT.optionalFieldOf("lord", -1).forGetter(g -> g.lord),
			Codec.INT.optionalFieldOf("site", -1).forGetter(g -> g.site),
			Codec.BOOL.optionalFieldOf("met", false).forGetter(g -> g.met),
			Codec.BOOL.optionalFieldOf("beaten", false).forGetter(g -> g.beaten),
			Codec.BOOL.optionalFieldOf("sealed", false).forGetter(g -> g.sealed),
			Codec.BOOL.optionalFieldOf("thanked", false).forGetter(g -> g.thanked),
			Codec.BOOL.optionalFieldOf("sealed_in_history", false).forGetter(g -> g.toldSealed),
			Codec.STRING.optionalFieldOf("by", "").forGetter(g -> g.by)
		).apply(i, Gate::new));

		final Shaft shaft;
		final BlockPos keep;
		/** The historical figure who waits in the keep, or -1 if history has none for it. */
		int lord;
		/** The nearest settlement, or -1. */
		int site;
		/** True once the demon has shown itself. */
		boolean met;
		boolean beaten;
		boolean sealed;
		/** True once the people nearby have thanked someone for sealing it. */
		boolean thanked;
		/** What history says. It lags behind, so that moving one block back and forth does not fill the books. */
		boolean toldSealed;
		/** Who opened or closed it last. */
		String by;
		/** When {@link #sealed} last changed. Not saved. */
		long changedAt;

		Gate(Shaft shaft, BlockPos keep, String by) {
			this(shaft.x(), shaft.z(), shaft.top(), shaft.lid(), shaft.side(), keep, -1, -1, false, false, false, false, false, by);
		}

		private Gate(int x, int z, int top, int lid, int side, BlockPos keep, int lord, int site, boolean met, boolean beaten, boolean sealed,
				boolean thanked, boolean toldSealed, String by) {
			shaft = new Shaft(x, z, top, lid, side);
			this.keep = keep;
			this.lord = lord;
			this.site = site;
			this.met = met;
			this.beaten = beaten;
			this.sealed = sealed;
			this.thanked = thanked;
			this.toldSealed = toldSealed;
			this.by = by;
		}
	}

	private static final Codec<UnderworldData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Gate.CODEC.listOf().optionalFieldOf("gates", List.of()).forGetter(d -> d.gates),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, BlockPos.CODEC.listOf()).optionalFieldOf("felt", Map.of())
			.forGetter(d -> {
				Map<UUID, List<BlockPos>> lists = new HashMap<>();
				d.felt.forEach((player, spires) -> lists.put(player, List.copyOf(spires)));
				return lists;
			}),
		UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("told", List.of()).forGetter(d -> List.copyOf(d.told))
	).apply(i, UnderworldData::new));

	static final SavedDataType<UnderworldData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "underworld"), () -> new UnderworldData(List.of(), Map.of(), List.of()), CODEC,
		DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Gate> gates;
	private final Map<UUID, Set<BlockPos>> felt = new HashMap<>();
	private final Set<UUID> told;

	UnderworldData(List<Gate> gates, Map<UUID, List<BlockPos>> felt, List<UUID> told) {
		this.gates = new ArrayList<>(gates);
		felt.forEach((player, spires) -> this.felt.put(player, new HashSet<>(spires)));
		this.told = new HashSet<>(told);
	}

	static UnderworldData of(ServerLevel land) {
		return land.getDataStorage().computeIfAbsent(TYPE);
	}

	List<Gate> gates() {
		return gates;
	}

	void add(Gate gate) {
		gates.add(gate);
		setDirty();
	}

	Optional<Gate> gateAt(int x, int z) {
		return gates.stream().filter(gate -> gate.shaft.x() == x && gate.shaft.z() == z).findFirst();
	}

	/** True the first time this player comes near a spire. */
	boolean feel(UUID player, int x, int z) {
		boolean first = felt.computeIfAbsent(player, k -> new HashSet<>()).add(new BlockPos(x, 0, z));
		if (first) {
			setDirty();
		}
		return first;
	}

	/** True if somebody told this player about the spires. */
	boolean knows(UUID player) {
		return told.contains(player);
	}

	void tell(UUID player) {
		if (told.add(player)) {
			setDirty();
		}
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerLevel land, UUID player) {
		UnderworldData data = of(land);
		data.felt.remove(player);
		data.told.remove(player);
		data.setDirty();
	}
}
