package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about areas that a player marks for their settlers. */
public final class MarkingPayloads {
	private MarkingPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Areas.TYPE, Areas.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Choose.TYPE, Choose.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Give.TYPE, Give.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Change.TYPE, Change.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(TakeRod.TYPE, TakeRod.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static void writeSpot(FriendlyByteBuf buffer, Spot spot) {
		buffer.writeInt(spot.x());
		buffer.writeInt(spot.y());
		buffer.writeInt(spot.z());
	}

	private static Spot readSpot(FriendlyByteBuf buffer) {
		return new Spot(buffer.readInt(), buffer.readInt(), buffer.readInt());
	}

	private static void writeClick(FriendlyByteBuf buffer, Plan.Click click) {
		writeSpot(buffer, click.at());
		buffer.writeEnum(click.face());
	}

	private static Plan.Click readClick(FriendlyByteBuf buffer) {
		return new Plan.Click(readSpot(buffer), buffer.readEnum(Side.class));
	}

	public record Area(PlanKind kind, Spot low, Spot high) {
	}

	/** For whoever holds a marking rod: the first corner if they have set one, and what is marked already. */
	public record Areas(Optional<Plan.Click> corner, List<Area> marked) implements CustomPacketPayload {
		public static final Type<Areas> TYPE = MarkingPayloads.type("marked_areas");
		static final StreamCodec<FriendlyByteBuf, Areas> CODEC = StreamCodec.of((buffer, areas) -> {
			buffer.writeBoolean(areas.corner.isPresent());
			areas.corner.ifPresent(click -> writeClick(buffer, click));
			Payloads.writeList(buffer, areas.marked, (b, area) -> {
				b.writeEnum(area.kind);
				writeSpot(b, area.low);
				writeSpot(b, area.high);
			});
		}, buffer -> new Areas(buffer.readBoolean() ? Optional.of(readClick(buffer)) : Optional.empty(),
			Payloads.readList(buffer, b -> new Area(b.readEnum(PlanKind.class), readSpot(b), readSpot(b)))));

		@Override
		public Type<Areas> type() {
			return TYPE;
		}
	}

	/** @param item its id without the namespace */
	public record Material(String item, int count) {
	}

	/** The player has set both corners, and can say what is to be done. */
	public record Choose(Plan.Click first, Plan.Click second, List<Material> materials) implements CustomPacketPayload {
		public static final Type<Choose> TYPE = MarkingPayloads.type("choose_plan");
		static final StreamCodec<FriendlyByteBuf, Choose> CODEC = StreamCodec.of((buffer, choose) -> {
			writeClick(buffer, choose.first);
			writeClick(buffer, choose.second);
			Payloads.writeList(buffer, choose.materials, (b, material) -> {
				b.writeUtf(material.item);
				b.writeVarInt(material.count);
			});
		}, buffer -> new Choose(readClick(buffer), readClick(buffer), Payloads.readList(buffer, b -> new Material(b.readUtf(), b.readVarInt()))));

		@Override
		public Type<Choose> type() {
			return TYPE;
		}
	}

	/** The player gives the order. */
	public record Give(PlanKind kind, Plan.Click first, Plan.Click second, int size, Side door, String material) implements CustomPacketPayload {
		public static final Type<Give> TYPE = MarkingPayloads.type("give_order");
		static final StreamCodec<FriendlyByteBuf, Give> CODEC = StreamCodec.of((buffer, give) -> {
			buffer.writeEnum(give.kind);
			writeClick(buffer, give.first);
			writeClick(buffer, give.second);
			buffer.writeVarInt(give.size);
			buffer.writeEnum(give.door);
			buffer.writeUtf(give.material);
		}, buffer -> new Give(buffer.readEnum(PlanKind.class), readClick(buffer), readClick(buffer), buffer.readVarInt(), buffer.readEnum(Side.class), buffer.readUtf(64)));

		@Override
		public Type<Give> type() {
			return TYPE;
		}
	}

	/** @param cancel false to have it done before all others */
	public record Change(int order, boolean cancel) implements CustomPacketPayload {
		public static final Type<Change> TYPE = MarkingPayloads.type("change_order");
		static final StreamCodec<FriendlyByteBuf, Change> CODEC = StreamCodec.of((buffer, change) -> {
			buffer.writeVarInt(change.order);
			buffer.writeBoolean(change.cancel);
		}, buffer -> new Change(buffer.readVarInt(), buffer.readBoolean()));

		@Override
		public Type<Change> type() {
			return TYPE;
		}
	}

	public record TakeRod() implements CustomPacketPayload {
		public static final Type<TakeRod> TYPE = MarkingPayloads.type("take_rod");
		static final StreamCodec<FriendlyByteBuf, TakeRod> CODEC = StreamCodec.unit(new TakeRod());

		@Override
		public Type<TakeRod> type() {
			return TYPE;
		}
	}
}
