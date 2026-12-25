package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about a player's own fortress. */
public final class FortressPayloads {
	public static final int LONGEST_NAME = 24;

	private FortressPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Offer.TYPE, Offer.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Found.TYPE, Found.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Assign.TYPE, Assign.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(EndDeal.TYPE, EndDeal.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/**
	 * The player rang a bell where a new place could be.
	 *
	 * @param people   who would come, such as "Dwarves of The Granite Lanterns"
	 * @param settlers how many of them
	 * @param names    to choose from
	 */
	public record Offer(BlockPos bell, String people, int settlers, List<String> names) implements CustomPacketPayload {
		public static final Type<Offer> TYPE = FortressPayloads.type("found_offer");
		static final StreamCodec<FriendlyByteBuf, Offer> CODEC = StreamCodec.of((buffer, offer) -> {
			buffer.writeBlockPos(offer.bell);
			buffer.writeUtf(offer.people);
			buffer.writeVarInt(offer.settlers);
			Payloads.writeList(buffer, offer.names, FriendlyByteBuf::writeUtf);
		}, buffer -> new Offer(buffer.readBlockPos(), buffer.readUtf(), buffer.readVarInt(), Payloads.readList(buffer, FriendlyByteBuf::readUtf)));

		@Override
		public Type<Offer> type() {
			return TYPE;
		}
	}

	/** The player founds a place around this bell. */
	public record Found(BlockPos bell, String name) implements CustomPacketPayload {
		public static final Type<Found> TYPE = FortressPayloads.type("found");
		static final StreamCodec<FriendlyByteBuf, Found> CODEC = StreamCodec.of((buffer, found) -> {
			buffer.writeBlockPos(found.bell);
			buffer.writeUtf(found.name);
		}, buffer -> new Found(buffer.readBlockPos(), buffer.readUtf(64)));

		@Override
		public Type<Found> type() {
			return TYPE;
		}
	}

	/** The player looks at the fortress page of the journal. */
	public record Ask() implements CustomPacketPayload {
		public static final Type<Ask> TYPE = FortressPayloads.type("fortress_ask");
		static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	public record Show(FortressView view) implements CustomPacketPayload {
		public static final Type<Show> TYPE = FortressPayloads.type("fortress");
		static final StreamCodec<FriendlyByteBuf, Show> CODEC =
			StreamCodec.of((buffer, show) -> write(buffer, show.view), buffer -> new Show(read(buffer)));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** @param job the ordinal of a {@link io.github.gwmandrona.dfworlds.fortress.Job} */
	public record Assign(int figureId, int job) implements CustomPacketPayload {
		public static final Type<Assign> TYPE = FortressPayloads.type("fortress_assign");
		static final StreamCodec<FriendlyByteBuf, Assign> CODEC = StreamCodec.of((buffer, assign) -> {
			buffer.writeVarInt(assign.figureId);
			buffer.writeVarInt(assign.job);
		}, buffer -> new Assign(buffer.readVarInt(), buffer.readVarInt()));

		@Override
		public Type<Assign> type() {
			return TYPE;
		}
	}

	/** The player wants no more of a deal with traders. */
	public record EndDeal(int deal) implements CustomPacketPayload {
		public static final Type<EndDeal> TYPE = FortressPayloads.type("fortress_end_deal");
		static final StreamCodec<FriendlyByteBuf, EndDeal> CODEC = StreamCodec.of((buffer, end) -> buffer.writeVarInt(end.deal), buffer -> new EndDeal(buffer.readVarInt()));

		@Override
		public Type<EndDeal> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, FortressView view) {
		buffer.writeUtf(view.name());
		buffer.writeUtf(view.standing());
		buffer.writeBoolean(view.near());
		buffer.writeBoolean(view.commands());
		buffer.writeVarInt(view.people());
		buffer.writeVarInt(view.beds());
		buffer.writeVarInt(view.guards());
		buffer.writeVarInt(view.foodDays());
		Payloads.writeList(buffer, view.stores(), FriendlyByteBuf::writeUtf);
		Payloads.writeList(buffer, view.rooms(), FriendlyByteBuf::writeUtf);
		buffer.writeUtf(view.advice());
		Payloads.writeList(buffer, view.settlers(), (b, settler) -> {
			b.writeVarInt(settler.figureId());
			b.writeUtf(settler.name());
			b.writeVarInt(settler.job());
			b.writeUtf(settler.office());
			b.writeUtf(settler.skill());
			b.writeUtf(settler.mood());
			b.writeUtf(settler.note());
			b.writeBoolean(settler.stuck());
		});
		for (List<FortressView.Order> orders : List.of(view.orders(), view.deals())) {
			Payloads.writeList(buffer, orders, (b, order) -> {
				b.writeVarInt(order.id());
				b.writeUtf(order.title());
				b.writeUtf(order.note());
				b.writeBoolean(order.stuck());
			});
		}
		buffer.writeVarInt(view.mostDeals());
	}

	private static List<FortressView.Order> readOrders(FriendlyByteBuf buffer) {
		return Payloads.readList(buffer, b -> new FortressView.Order(b.readVarInt(), b.readUtf(), b.readUtf(), b.readBoolean()));
	}

	private static FortressView read(FriendlyByteBuf buffer) {
		return new FortressView(buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(),
			buffer.readVarInt(), buffer.readVarInt(), Payloads.readList(buffer, FriendlyByteBuf::readUtf), Payloads.readList(buffer, FriendlyByteBuf::readUtf), buffer.readUtf(),
			Payloads.readList(buffer, b -> new FortressView.Settler(b.readVarInt(), b.readUtf(), b.readVarInt(), b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readBoolean())),
			readOrders(buffer), readOrders(buffer), buffer.readVarInt());
	}
}
