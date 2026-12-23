package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about journeys. */
public final class TravelPayloads {
	private TravelPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Offer.TYPE, Offer.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Underway.TYPE, Underway.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Arrived.TYPE, Arrived.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** @param setOut false to only hear what the journey would be like */
	public record Ask(TravelView.Goal goal, boolean setOut) implements CustomPacketPayload {
		public static final Type<Ask> TYPE = TravelPayloads.type("travel");
		public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.of((buffer, ask) -> {
			write(buffer, ask.goal);
			buffer.writeBoolean(ask.setOut);
		}, buffer -> new Ask(readGoal(buffer), buffer.readBoolean()));

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	/** Answers {@link Ask}, unless the player has set out. */
	public record Offer(TravelView view) implements CustomPacketPayload {
		public static final Type<Offer> TYPE = TravelPayloads.type("travel_offer");
		public static final StreamCodec<FriendlyByteBuf, Offer> CODEC = StreamCodec.of((buffer, offer) -> {
			TravelView view = offer.view;
			write(buffer, view.goal());
			buffer.writeUtf(view.name());
			buffer.writeUtf(view.problem());
			buffer.writeVarInt(view.blocks());
			buffer.writeUtf(view.hours());
			buffer.writeUtf(view.arrival());
			buffer.writeEnum(view.danger());
			Payloads.writeList(buffer, view.dangers(), FriendlyByteBuf::writeUtf);
			buffer.writeUtf(view.company());
			buffer.writeUtf(view.behind());
			writePath(buffer, view.path());
		}, buffer -> new Offer(new TravelView(readGoal(buffer), buffer.readUtf(), buffer.readUtf(), buffer.readVarInt(), buffer.readUtf(),
			buffer.readUtf(), buffer.readEnum(Danger.Level.class), Payloads.readList(buffer, FriendlyByteBuf::readUtf), buffer.readUtf(),
			buffer.readUtf(), readPath(buffer))));

		@Override
		public Type<Offer> type() {
			return TYPE;
		}
	}

	/** The player has left. @param ticks how long the whole way should take on the screen */
	public record Underway(String name, int ticks, List<TravelView.Point> path) implements CustomPacketPayload {
		public static final Type<Underway> TYPE = TravelPayloads.type("travel_underway");
		public static final StreamCodec<FriendlyByteBuf, Underway> CODEC = StreamCodec.of((buffer, underway) -> {
			buffer.writeUtf(underway.name);
			buffer.writeVarInt(underway.ticks);
			writePath(buffer, underway.path);
		}, buffer -> new Underway(buffer.readUtf(), buffer.readVarInt(), readPath(buffer)));

		@Override
		public Type<Underway> type() {
			return TYPE;
		}
	}

	/** The journey is over. @param there false if something stopped it */
	public record Arrived(boolean there) implements CustomPacketPayload {
		public static final Type<Arrived> TYPE = TravelPayloads.type("travel_arrived");
		public static final StreamCodec<FriendlyByteBuf, Arrived> CODEC =
			StreamCodec.of((buffer, arrived) -> buffer.writeBoolean(arrived.there), buffer -> new Arrived(buffer.readBoolean()));

		@Override
		public Type<Arrived> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, TravelView.Goal goal) {
		buffer.writeBoolean(goal.marker());
		buffer.writeInt(goal.id());
	}

	private static TravelView.Goal readGoal(FriendlyByteBuf buffer) {
		return new TravelView.Goal(buffer.readBoolean(), buffer.readInt());
	}

	private static void writePath(FriendlyByteBuf buffer, List<TravelView.Point> path) {
		Payloads.writeList(buffer, path, (b, point) -> {
			b.writeInt(point.x());
			b.writeInt(point.z());
		});
	}

	private static List<TravelView.Point> readPath(FriendlyByteBuf buffer) {
		return Payloads.readList(buffer, b -> new TravelView.Point(b.readInt(), b.readInt()));
	}
}
