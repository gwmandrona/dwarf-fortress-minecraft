package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.property.Holding;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Who owns which land and houses. Saved with the level. */
final class PropertyData extends SavedData {
	/** What belongs to one player, whoever they play. */
	static final class Owner {
		private static final Codec<Owner> CODEC = RecordCodecBuilder.create(i -> i.group(
			HOLDING.listOf().optionalFieldOf("holdings", List.of()).forGetter(o -> o.holdings),
			Codec.INT.listOf().optionalFieldOf("settled", List.of()).forGetter(o -> o.settled),
			Codec.INT.listOf().optionalFieldOf("shared", List.of()).forGetter(o -> o.shared),
			Codec.LONG.optionalFieldOf("rested", 0L).forGetter(o -> o.rested)
		).apply(i, Owner::new));

		final List<Holding> holdings;
		/** Towns that already gave this character a welcome. */
		final List<Integer> settled;
		/** Holdings where other players may take things. */
		final List<Integer> shared;
		/** The game time until which a night at home helps them. */
		long rested;

		private Owner() { this(List.of(), List.of(), List.of(), 0); }

		private Owner(List<Holding> holdings, List<Integer> settled, List<Integer> shared, long rested) {
			this.holdings = new ArrayList<>(holdings);
			this.settled = new ArrayList<>(settled);
			this.shared = new ArrayList<>(shared);
			this.rested = rested;
		}
	}

	/** A house that a town builds for a player. It is kept after the player sells it, because the town's layout needs it. The middle is in blocks from the centre of the site. */
	record Commission(int id, int site, int x, int z) {
		private static final Codec<Commission> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Commission::id), Codec.INT.fieldOf("site").forGetter(Commission::site),
			Codec.INT.fieldOf("x").forGetter(Commission::x), Codec.INT.fieldOf("z").forGetter(Commission::z)
		).apply(i, Commission::new));
	}

	/** Whose land it is. */
	record Owned(UUID owner, Holding holding) {}

	private static final Codec<Holding> HOLDING = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("id").forGetter(Holding::id),
		Codec.INT.fieldOf("site").forGetter(Holding::site),
		Codec.STRING.xmap(Holding.Kind::valueOf, Holding.Kind::name).fieldOf("kind").forGetter(Holding::kind),
		// Middle, reach, bottom and top.
		Codec.INT.listOf(6, 6).fieldOf("area").forGetter(h -> List.of(h.x(), h.z(), h.reachX(), h.reachZ(), h.bottom(), h.top())),
		Codec.INT.optionalFieldOf("house", -1).forGetter(Holding::house),
		Codec.INT.fieldOf("paid").forGetter(Holding::paid),
		Codec.INT.fieldOf("civ").forGetter(Holding::civ),
		Codec.STRING.xmap(Holding.State::valueOf, Holding.State::name).fieldOf("state").forGetter(Holding::state),
		Codec.INT.fieldOf("year").forGetter(Holding::year)
	).apply(i, (id, site, kind, a, house, paid, civ, state, year) -> new Holding(id, site, kind, a.get(0), a.get(1), a.get(2), a.get(3), a.get(4), a.get(5), house, paid, civ, state, year)));

	static final Codec<PropertyData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(UUID::fromString, UUID::toString), Owner.CODEC).optionalFieldOf("owners", Map.of()).forGetter(d -> d.owners),
		Commission.CODEC.listOf().optionalFieldOf("built", List.of()).forGetter(d -> d.commissions),
		Codec.INT.optionalFieldOf("next", 0).forGetter(d -> d.next)
	).apply(i, PropertyData::new));

	static final SavedDataType<PropertyData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "property"), PropertyData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Owner> owners;
	private final List<Commission> commissions;
	private int next;

	PropertyData() { this(Map.of(), List.of(), 0); }

	private PropertyData(Map<UUID, Owner> owners, List<Commission> commissions, int next) {
		this.owners = new HashMap<>(owners);
		this.commissions = new ArrayList<>(commissions);
		this.next = next;
	}

	static PropertyData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	/** Call {@link #setDirty} after changing anything in it. */
	Owner owner(UUID player) { return owners.computeIfAbsent(player, id -> new Owner()); }

	/** 0 if they never slept at home. */
	long restedUntil(UUID player) {
		Owner owner = owners.get(player);
		return owner == null ? 0 : owner.rested;
	}

	List<Holding> holdings(UUID player) {
		Owner owner = owners.get(player);
		return owner == null ? List.of() : List.copyOf(owner.holdings);
	}

	int nextId() {
		setDirty();
		return next++;
	}

	void add(UUID player, Holding holding) {
		owner(player).holdings.add(holding);
		setDirty();
	}

	void change(UUID player, Holding holding) {
		owner(player).holdings.replaceAll(h -> h.id() == holding.id() ? holding : h);
		setDirty();
	}

	void remove(UUID player, int id) {
		owner(player).holdings.removeIf(h -> h.id() == id);
		owner(player).shared.removeIf(h -> h == id);
		setDirty();
	}

	/** Whose land or house this is. Nothing if nobody owns it. */
	Optional<Owned> at(int x, int y, int z) {
		for (Map.Entry<UUID, Owner> owner : owners.entrySet()) {
			for (Holding holding : owner.getValue().holdings) if (holding.contains(x, y, z)) return Optional.of(new Owned(owner.getKey(), holding));
		}
		return Optional.empty();
	}

	/** Everything that players own in this town. */
	List<Holding> at(int site) { return owners.values().stream().flatMap(o -> o.holdings.stream()).filter(h -> h.site() == site).toList(); }

	/** The {@link StoryLevel#key} of every house that belongs to a player, by site. */
	Map<Integer, Set<Integer>> houses() {
		return owners.values().stream().flatMap(o -> o.holdings.stream()).filter(h -> h.house() >= 0)
			.collect(Collectors.groupingBy(Holding::site, Collectors.mapping(Holding::house, Collectors.toUnmodifiableSet())));
	}

	List<Commission> commissions() { return commissions; }

	void add(Commission commission) {
		commissions.add(commission);
		setDirty();
	}
}
