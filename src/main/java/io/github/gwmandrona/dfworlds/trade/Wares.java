package io.github.gwmandrona.dfworlds.trade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What the traders of each town have left. Saved with the level. */
public final class Wares extends SavedData {
	/** For goods that belong to the town, and not to a player who sold them. */
	static final long OWN = -1;

	/**
	 * Some of one thing for sale.
	 *
	 * @param id     stays the same until the town has new goods
	 * @param one    a single one of them. For an animal, its egg.
	 * @param animal its kind, such as cow, or an empty string
	 * @param sold   when a player sold it, counted like {@link Shelf#period}, or {@link #OWN}
	 */
	public record Lot(int id, Stall stall, ItemStack one, int count, String animal, long sold) {
		private static final Codec<Lot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("id").forGetter(Lot::id),
			Codec.STRING.xmap(Stall::valueOf, Stall::name).fieldOf("stall").forGetter(Lot::stall),
			ItemStack.CODEC.fieldOf("item").forGetter(Lot::one),
			Codec.INT.fieldOf("count").forGetter(Lot::count),
			Codec.STRING.optionalFieldOf("animal", "").forGetter(Lot::animal),
			Codec.LONG.optionalFieldOf("sold", OWN).forGetter(Lot::sold)
		).apply(i, Lot::new));

		Lot left(int less) {
			return new Lot(id, stall, one, count - less, animal, sold);
		}
	}

	/** @param period goes up by one whenever the traders get new goods */
	record Shelf(long period, boolean hall, int next, List<Lot> lots) {
		private static final Codec<Shelf> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("period").forGetter(Shelf::period),
			Codec.BOOL.optionalFieldOf("hall", false).forGetter(Shelf::hall),
			Codec.INT.fieldOf("next").forGetter(Shelf::next),
			Lot.CODEC.listOf().fieldOf("lots").forGetter(Shelf::lots)
		).apply(i, Shelf::new));
	}

	private static final Codec<Wares> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), Shelf.CODEC).optionalFieldOf("towns", Map.of()).forGetter(s -> s.towns)
	).apply(i, Wares::new));
	private static final SavedDataType<Wares> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "wares"), () -> new Wares(Map.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<Integer, Shelf> towns;

	private Wares(Map<Integer, Shelf> towns) {
		this.towns = new HashMap<>(towns);
	}

	static Wares of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	/** Null if nobody ever traded here. */
	Shelf at(int site) {
		return towns.get(site);
	}

	void put(int site, Shelf shelf) {
		towns.put(site, shelf);
		setDirty();
	}

	/** Takes some off a lot, and the lot away once it is empty. */
	void take(int site, Lot lot, int count) {
		Shelf shelf = towns.get(site);
		List<Lot> lots = new ArrayList<>(shelf.lots());
		lots.replaceAll(l -> l.id() == lot.id() ? l.left(count) : l);
		lots.removeIf(l -> l.count() <= 0);
		put(site, new Shelf(shelf.period(), shelf.hall(), shelf.next(), List.copyOf(lots)));
	}
}
