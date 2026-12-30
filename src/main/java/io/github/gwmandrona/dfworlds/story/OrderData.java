package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.smithing.Arms;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import io.github.gwmandrona.dfworlds.smithing.Metal;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What players have ordered from smiths and not picked up yet. Saved with the level. */
final class OrderData extends SavedData {
	/**
	 * @param quality decided when it is ordered, so that nothing can be gained by trying again
	 * @param ready   the time of day, counted from the world's beginning, when it is done
	 * @param told    true once the player knows that it is
	 */
	record Order(UUID player, int smith, int site, Arms arms, Metal metal, String name, Quality quality, int year, long ready, boolean told, Optional<Cast> alloy) {
		Order(UUID player, int smith, int site, Arms arms, Metal metal, String name, Quality quality, int year, long ready, boolean told) {
			this(player, smith, site, arms, metal, name, quality, year, ready, told, Optional.empty());
		}

		private static final Codec<Order> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Order::player),
			Codec.INT.fieldOf("smith").forGetter(Order::smith),
			Codec.INT.fieldOf("site").forGetter(Order::site),
			Codec.STRING.xmap(Arms::valueOf, Arms::name).fieldOf("arms").forGetter(Order::arms),
			Codec.STRING.xmap(Metal::valueOf, Metal::name).fieldOf("metal").forGetter(Order::metal),
			Codec.STRING.fieldOf("name").forGetter(Order::name),
			Codec.STRING.xmap(Quality::valueOf, Quality::name).fieldOf("quality").forGetter(Order::quality),
			Codec.INT.fieldOf("year").forGetter(Order::year),
			Codec.LONG.fieldOf("ready").forGetter(Order::ready),
			Codec.BOOL.optionalFieldOf("told", false).forGetter(Order::told),
			Cast.TYPE.codecOrThrow().optionalFieldOf("alloy").forGetter(Order::alloy)
		).apply(i, Order::new));

		boolean isReady(ServerLevel level) { return level.getDefaultClockTime() >= ready; }
		Order announced() { return new Order(player, smith, site, arms, metal, name, quality, year, ready, true, alloy); }
		Order due(long time) { return new Order(player, smith, site, arms, metal, name, quality, year, time, told, alloy); }
	}

	static final Codec<OrderData> CODEC = Order.CODEC.listOf().xmap(OrderData::new, data -> data.orders);
	static final SavedDataType<OrderData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "smith_orders"), OrderData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final List<Order> orders;

	OrderData() { this(List.of()); }
	private OrderData(List<Order> orders) { this.orders = new ArrayList<>(orders); }

	static OrderData of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TYPE); }

	List<Order> all() { return List.copyOf(orders); }

	/** Nobody has more than one thing made in the same town at once. */
	Optional<Order> find(UUID player, int site) {
		return orders.stream().filter(o -> o.player().equals(player) && o.site() == site).findFirst();
	}

	void add(Order order) {
		orders.add(order);
		setDirty();
	}

	/** Nobody will come for these. */
	void forget(UUID player) {
		if (orders.removeIf(o -> o.player().equals(player))) setDirty();
	}

	void remove(Order order) {
		orders.remove(order);
		setDirty();
	}

	void change(Order order, UnaryOperator<Order> how) {
		orders.replaceAll(o -> o.equals(order) ? how.apply(o) : o);
		setDirty();
	}
}
