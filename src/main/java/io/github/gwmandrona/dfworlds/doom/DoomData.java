package io.github.gwmandrona.dfworlds.doom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What a level remembers about the places of its {@link Doom}. History knows everything else. */
public final class DoomData extends SavedData {
	/** In place of the number of a foothold. */
	public static final int SEAT = -1;
	private static final Codec<Integer> NUMBER = Codec.STRING.xmap(Integer::valueOf, String::valueOf);
	private static final Codec<DoomData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("doom", -1).forGetter(d -> d.doom),
		Codec.unboundedMap(NUMBER, BlockPos.CODEC).optionalFieldOf("places", Map.of()).forGetter(d -> d.places),
		Codec.INT.listOf().optionalFieldOf("built", List.of()).forGetter(d -> List.copyOf(d.built)),
		Codec.INT.listOf().optionalFieldOf("guarded", List.of()).forGetter(d -> List.copyOf(d.guarded)),
		Codec.INT.listOf().optionalFieldOf("broken", List.of()).forGetter(d -> List.copyOf(d.broken)),
		Codec.INT.listOf().optionalFieldOf("lit", List.of()).forGetter(d -> List.copyOf(d.lit))
	).apply(i, DoomData::new));
	private static final SavedDataType<DoomData> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "great_threat"), DoomData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private int doom;
	/** The middle of the floor of each place, by foothold. */
	private final Map<Integer, BlockPos> places;
	/** Which of them stand, were given guards, and lie in ruins. */
	private final Set<Integer> built, guarded, broken;
	/** The anchors at the seat that hold a shard. */
	private final Set<Integer> lit;

	private DoomData() { this(-1, Map.of(), List.of(), List.of(), List.of(), List.of()); }

	private DoomData(int doom, Map<Integer, BlockPos> places, List<Integer> built, List<Integer> guarded, List<Integer> broken, List<Integer> lit) {
		this.doom = doom;
		this.places = new HashMap<>(places);
		this.built = new HashSet<>(built);
		this.guarded = new HashSet<>(guarded);
		this.broken = new HashSet<>(broken);
		this.lit = new HashSet<>(lit);
	}

	public static DoomData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	/** Begins anew if this is another threat than before. */
	public void about(int id) {
		if (doom == id) return;
		doom = id;
		places.clear();
		built.clear();
		guarded.clear();
		broken.clear();
		lit.clear();
		setDirty();
	}

	/** Null until somebody has been near. */
	public BlockPos place(int hold) { return places.get(hold); }
	public void place(int hold, BlockPos middle) {
		places.put(hold, middle);
		setDirty();
	}

	public boolean isBuilt(int hold) { return built.contains(hold); }
	public void build(int hold) { if (built.add(hold)) setDirty(); }
	public boolean isGuarded(int hold) { return guarded.contains(hold); }
	public void guard(int hold) { if (guarded.add(hold)) setDirty(); }
	public boolean isBroken(int hold) { return broken.contains(hold); }
	public void breakDown(int hold) { if (broken.add(hold)) setDirty(); }
	public boolean isLit(int anchor) { return lit.contains(anchor); }
	public int lit() { return lit.size(); }
	public void light(int anchor) { if (lit.add(anchor)) setDirty(); }
	public void putOut() {
		if (lit.isEmpty()) return;
		lit.clear();
		setDirty();
	}
}
