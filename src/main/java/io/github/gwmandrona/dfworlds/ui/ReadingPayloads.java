package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Listing;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about the legends. History is long, so only what is on the screen is sent. */
public final class ReadingPayloads {
	public static final int LONGEST_QUERY = 40;

	private ReadingPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Search.TYPE, Search.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Look.TYPE, Look.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Found.TYPE, Found.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static void write(FriendlyByteBuf buffer, Ref ref) {
		buffer.writeEnum(ref.kind());
		buffer.writeInt(ref.id());
	}

	private static Ref readRef(FriendlyByteBuf buffer) {
		return new Ref(buffer.readEnum(Ref.Kind.class), buffer.readInt());
	}

	/** The player wants to see part of a shelf. */
	public record Search(Shelf shelf, String query, int offset) implements CustomPacketPayload {
		public static final Type<Search> TYPE = ReadingPayloads.type("search_legends");
		public static final StreamCodec<FriendlyByteBuf, Search> CODEC = StreamCodec.of((buffer, search) -> {
			buffer.writeEnum(search.shelf);
			buffer.writeUtf(search.query, LONGEST_QUERY);
			buffer.writeVarInt(search.offset);
		}, buffer -> new Search(buffer.readEnum(Shelf.class), buffer.readUtf(LONGEST_QUERY), buffer.readVarInt()));

		@Override
		public Type<Search> type() {
			return TYPE;
		}
	}

	/** The player opened a page, or reads on in it. */
	public record Look(Ref ref, int offset, boolean everything) implements CustomPacketPayload {
		public static final Type<Look> TYPE = ReadingPayloads.type("read_legends");
		public static final StreamCodec<FriendlyByteBuf, Look> CODEC = StreamCodec.of((buffer, look) -> {
			write(buffer, look.ref);
			buffer.writeVarInt(look.offset);
			buffer.writeBoolean(look.everything);
		}, buffer -> new Look(readRef(buffer), buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Look> type() {
			return TYPE;
		}
	}

	public record Found(Listing listing) implements CustomPacketPayload {
		public static final Type<Found> TYPE = ReadingPayloads.type("legends_found");
		public static final StreamCodec<FriendlyByteBuf, Found> CODEC = StreamCodec.of((buffer, found) -> {
			Listing listing = found.listing;
			buffer.writeEnum(listing.shelf());
			buffer.writeUtf(listing.query());
			buffer.writeVarInt(listing.offset());
			buffer.writeVarInt(listing.total());
			Payloads.writeList(buffer, listing.entries(), (b, entry) -> {
				write(b, entry.ref());
				b.writeUtf(entry.name());
				b.writeUtf(entry.detail());
			});
		}, buffer -> new Found(new Listing(buffer.readEnum(Shelf.class), buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(),
			Payloads.readList(buffer, b -> new Listing.Entry(readRef(b), b.readUtf(), b.readUtf())))));

		@Override
		public Type<Found> type() {
			return TYPE;
		}
	}

	/** @param onMap true for a place that the player's map shows */
	public record Show(Leaf leaf, boolean onMap) implements CustomPacketPayload {
		public static final Type<Show> TYPE = ReadingPayloads.type("legends_page");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			Leaf leaf = show.leaf;
			write(buffer, leaf.ref());
			buffer.writeUtf(leaf.name());
			buffer.writeUtf(leaf.about());
			Payloads.writeList(buffer, leaf.facts(), (b, fact) -> {
				b.writeUtf(fact.label());
				b.writeUtf(fact.text());
			});
			buffer.writeBoolean(leaf.great());
			buffer.writeVarInt(leaf.all());
			buffer.writeVarInt(leaf.total());
			buffer.writeVarInt(leaf.offset());
			Payloads.writeList(buffer, leaf.moments(), (b, moment) -> {
				b.writeInt(moment.year());
				b.writeUtf(moment.text());
			});
			buffer.writeBoolean(show.onMap);
		}, buffer -> new Show(new Leaf(readRef(buffer), buffer.readUtf(), buffer.readUtf(), Payloads.readList(buffer, b -> new Leaf.Fact(b.readUtf(), b.readUtf())),
			buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), Payloads.readList(buffer, b -> new Leaf.Moment(b.readInt(), b.readUtf()))),
			buffer.readBoolean()));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}
}
