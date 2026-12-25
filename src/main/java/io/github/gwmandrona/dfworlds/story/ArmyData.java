package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.living.Campaign;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Every army on the roads around the players, and what is left of their camps. Saved with the level. */
final class ArmyData extends SavedData {
	enum Stage {
		/** Gathers where it sets out from. */
		MUSTERS,
		MARCHES,
		/** Rests on the way. */
		CAMPS,
		/** Has reached the place where it will meet its enemy. */
		WAITS,
		/** Lies before the town. */
		BESIEGES,
		/** Fights for the town. */
		ATTACKS
	}

	enum Kind {
		/** Marches on a town, as history says. */
		INVADERS,
		/** Comes from that town to stop them. */
		DEFENDERS,
		/** Raiders on the last stretch of their way to a town with a player in it. */
		RAIDERS
	}

	/**
	 * Who marches, and why. None of this changes.
	 *
	 * @param campaign the {@link Campaign} it belongs to, or -1 for raiders
	 * @param civ      the civilization that sent it, at war with {@code foe}
	 * @param general  who leads it, or -1
	 * @param home     the settlement that it comes from
	 * @param target   the town that this march is about, for its defenders too
	 */
	record Orders(Kind kind, int campaign, int civ, int foe, int general, int home, int target) {
		private static final MapCodec<Orders> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			Codec.STRING.xmap(Kind::valueOf, Kind::name).fieldOf("kind").forGetter(Orders::kind),
			Codec.INT.fieldOf("campaign").forGetter(Orders::campaign),
			Codec.INT.fieldOf("civ").forGetter(Orders::civ),
			Codec.INT.fieldOf("foe").forGetter(Orders::foe),
			Codec.INT.fieldOf("general").forGetter(Orders::general),
			Codec.INT.fieldOf("home").forGetter(Orders::home),
			Codec.INT.fieldOf("target").forGetter(Orders::target)
		).apply(i, Orders::new));
	}

	/**
	 * A player's promise to fight for an army.
	 *
	 * @param kills   enemies the player has beaten since then
	 * @param seen    true if they have seen the enemy
	 * @param scouted true if they have told the captain about it
	 */
	record Oath(int kills, boolean seen, boolean scouted) {
		private static final Codec<Oath> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.optionalFieldOf("kills", 0).forGetter(Oath::kills),
			Codec.BOOL.optionalFieldOf("seen", false).forGetter(Oath::seen),
			Codec.BOOL.optionalFieldOf("scouted", false).forGetter(Oath::scouted)
		).apply(i, Oath::new));
	}

	static final class Army {
		private static final Codec<Army> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(a -> a.id),
			Orders.CODEC.forGetter(a -> a.orders),
			CaravanData.ROAD.fieldOf("way").forGetter(a -> a.way),
			Codec.DOUBLE.fieldOf("meeting").forGetter(a -> a.meeting),
			Codec.INT.fieldOf("mustered").forGetter(a -> a.mustered),
			Codec.INT.fieldOf("size").forGetter(a -> a.size),
			Codec.INT.optionalFieldOf("edge", Campaign.USUAL_EDGE).forGetter(a -> a.edge),
			Codec.DOUBLE.fieldOf("travelled").forGetter(a -> a.travelled),
			Codec.STRING.xmap(Stage::valueOf, Stage::name).fieldOf("stage").forGetter(a -> a.stage),
			Codec.INT.optionalFieldOf("rest", 0).forGetter(a -> a.rest),
			Codec.BOOL.optionalFieldOf("rested", false).forGetter(a -> a.rested),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Oath.CODEC).optionalFieldOf("sworn", Map.of()).forGetter(a -> a.sworn),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("known", Map.of()).forGetter(a -> a.known),
			Codec.STRING.listOf().optionalFieldOf("enemies", List.of()).forGetter(a -> List.copyOf(a.enemies))
		).apply(i, (id, orders, way, meeting, mustered, size, edge, travelled, stage, rest, rested, sworn, known, enemies) -> {
			Army a = new Army(id, orders, way, meeting, size);
			a.mustered = mustered;
			a.edge = edge;
			a.travelled = travelled;
			a.stage = stage;
			a.rest = rest;
			a.rested = rested;
			a.sworn.putAll(sworn);
			a.known.putAll(known);
			a.enemies.addAll(enemies);
			return a;
		}));

		final int id;
		final Orders orders;
		final Road way;
		/** How far along its way it meets the enemy's army, or -1 if none comes. */
		double meeting;
		int mustered, size;
		/** How well its attack is prepared, as in {@link Campaign#edge}. */
		int edge = Campaign.USUAL_EDGE;
		double travelled;
		Stage stage = Stage.MUSTERS;
		/** Ticks left to stay where it is. */
		int rest;
		/** True once it has camped on the way. */
		boolean rested;
		final Map<UUID, Oath> sworn = new LinkedHashMap<>();
		/** Players who know about it, with the id of the map marker they got. */
		final Map<UUID, Integer> known = new LinkedHashMap<>();
		/** Names of the players who fought against it. */
		final Set<String> enemies = new LinkedHashSet<>();

		Army(int id, Orders orders, Road way, double meeting, int size) {
			this.id = id;
			this.orders = orders;
			this.way = way;
			this.meeting = meeting;
			this.mustered = size;
			this.size = size;
		}

		boolean is(Kind kind) { return orders.kind() == kind; }
		boolean isMarching() { return stage == Stage.MARCHES; }
		Road.Point position() { return way.at(travelled); }
	}

	/** A block of a camp, and what the mod put there. */
	record Tent(int army, BlockPos pos, BlockState state) {
		private static final Codec<Tent> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("army").forGetter(Tent::army),
			BlockPos.CODEC.fieldOf("pos").forGetter(Tent::pos),
			BlockState.CODEC.fieldOf("state").forGetter(Tent::state)
		).apply(i, Tent::new));
	}

	static final Codec<ArmyData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Army.CODEC.listOf().optionalFieldOf("armies", List.of()).forGetter(d -> d.armies),
		Tent.CODEC.listOf().optionalFieldOf("tents", List.of()).forGetter(d -> d.tents),
		Codec.INT.optionalFieldOf("next", 0).forGetter(d -> d.next)
	).apply(i, ArmyData::new));
	static final SavedDataType<ArmyData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "armies"), ArmyData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Call {@link #setDirty()} after changing any of these. */
	final List<Army> armies;
	/** In the order they were put up in. */
	final List<Tent> tents;
	private int next;

	ArmyData() {
		this(List.of(), List.of(), 0);
	}

	private ArmyData(List<Army> armies, List<Tent> tents, int next) {
		this.armies = new ArrayList<>(armies);
		this.tents = new ArrayList<>(tents);
		this.next = next;
	}

	static ArmyData of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	int nextId() { return next++; }
}
