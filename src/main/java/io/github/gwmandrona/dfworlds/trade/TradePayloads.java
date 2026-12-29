package io.github.gwmandrona.dfworlds.trade;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** What the client and server say to each other over a counter. The server sends everything again after each trade. */
public final class TradePayloads {
	private TradePayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static <T> void writeList(RegistryFriendlyByteBuf buffer, List<T> items, BiConsumer<RegistryFriendlyByteBuf, T> writer) {
		buffer.writeVarInt(items.size());
		items.forEach(item -> writer.accept(buffer, item));
	}

	private static <T> List<T> readList(RegistryFriendlyByteBuf buffer, Function<RegistryFriendlyByteBuf, T> reader) {
		int size = buffer.readVarInt();
		List<T> items = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			items.add(reader.apply(buffer));
		}
		return List.copyOf(items);
	}

	/**
	 * Something for sale.
	 *
	 * @param one  a single one. For an animal, its egg.
	 * @param name of an animal, or an empty string
	 * @param ask  for one, in copper with a fraction, see {@link Haggle#cost}
	 */
	public record Good(int id, Stall stall, ItemStack one, int count, String name, double ask) {
	}

	/**
	 * What a trader thinks of a stack that the player carries.
	 *
	 * @param slot    in the player's inventory
	 * @param bid     for one, in copper with a fraction, before the glut
	 * @param isRare  the glut makes no difference
	 * @param isDear  the player has to say twice that they want to sell it
	 * @param refusal why nobody buys it, or an empty string
	 */
	public record Bid(int slot, double bid, boolean isRare, boolean isDear, String refusal) {
	}

	/** An animal that the player leads. @param pay in copper */
	public record Beast(int entityId, String kind, String name, int pay) {
	}

	/**
	 * Everything on the screen.
	 *
	 * @param trader the entity id of whoever the player talks to, or -1 at a notice board, where nothing is for sale
	 * @param stall  whose goods to show first. Null for a trader who has some of everything, and at a board.
	 * @param note   about prices here, or an empty string
	 * @param answer to what the player just did, or an empty string
	 * @param sold   copper that the player got here today for goods that are not rare
	 */
	public record Show(int trader, Stall stall, String title, String note, String answer, boolean hall, int sold, List<Good> goods, List<Bid> bids,
			List<Beast> beasts, List<Notice> notices) implements CustomPacketPayload {
		public static final Type<Show> TYPE = TradePayloads.type("trade");
		static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			buffer.writeVarInt(show.trader + 1);
			buffer.writeByte(show.stall == null ? -1 : show.stall.ordinal());
			buffer.writeUtf(show.title);
			buffer.writeUtf(show.note);
			buffer.writeUtf(show.answer);
			buffer.writeBoolean(show.hall);
			buffer.writeVarInt(show.sold);
			writeList(buffer, show.goods, (b, good) -> {
				b.writeVarInt(good.id);
				b.writeEnum(good.stall);
				ItemStack.STREAM_CODEC.encode(b, good.one);
				b.writeVarInt(good.count);
				b.writeUtf(good.name);
				b.writeDouble(good.ask);
			});
			writeList(buffer, show.bids, (b, bid) -> {
				b.writeVarInt(bid.slot);
				b.writeDouble(bid.bid);
				b.writeBoolean(bid.isRare);
				b.writeBoolean(bid.isDear);
				b.writeUtf(bid.refusal);
			});
			writeList(buffer, show.beasts, (b, beast) -> {
				b.writeVarInt(beast.entityId);
				b.writeUtf(beast.kind);
				b.writeUtf(beast.name);
				b.writeVarInt(beast.pay);
			});
			writeList(buffer, show.notices, (b, notice) -> {
				b.writeUtf(notice.id());
				b.writeUtf(notice.title());
				b.writeUtf(notice.text());
				b.writeUtf(notice.pay());
				b.writeEnum(notice.state());
			});
		}, buffer -> new Show(buffer.readVarInt() - 1, stall(buffer.readByte()), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(), buffer.readVarInt(),
			readList(buffer, b -> new Good(b.readVarInt(), b.readEnum(Stall.class), ItemStack.STREAM_CODEC.decode(b), b.readVarInt(), b.readUtf(), b.readDouble())),
			readList(buffer, b -> new Bid(b.readVarInt(), b.readDouble(), b.readBoolean(), b.readBoolean(), b.readUtf())),
			readList(buffer, b -> new Beast(b.readVarInt(), b.readUtf(), b.readUtf(), b.readVarInt())),
			readList(buffer, b -> new Notice(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readEnum(Notice.State.class)))));

		private static Stall stall(int ordinal) {
			return ordinal < 0 ? null : Stall.ALL.get(ordinal);
		}

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** What a player can do on the screen. */
	public enum Deal {
		BUY, SELL, SELL_BEAST, PROMISE
	}

	/**
	 * The player wants to do something.
	 *
	 * @param trader as in {@link Show}
	 * @param id     of the good, the slot, or the animal
	 * @param count  of things
	 * @param price  what the player saw, in copper. If it is no longer true, nothing happens.
	 * @param notice id of the notice, or an empty string
	 */
	public record Act(int trader, Deal deal, int id, int count, int price, String notice) implements CustomPacketPayload {
		public static final Type<Act> TYPE = TradePayloads.type("trade_act");
		static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeVarInt(act.trader + 1);
			buffer.writeEnum(act.deal);
			buffer.writeVarInt(act.id);
			buffer.writeVarInt(act.count);
			buffer.writeVarInt(act.price);
			buffer.writeUtf(act.notice);
		}, buffer -> new Act(buffer.readVarInt() - 1, buffer.readEnum(Deal.class), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readUtf(256)));

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}
}
