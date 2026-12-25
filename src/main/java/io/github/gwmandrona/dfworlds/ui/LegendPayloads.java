package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.legend.LegendView;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about the player's own legend. */
public final class LegendPayloads {
	private LegendPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Retire.TYPE, Retire.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** The player opened the page about their legend. */
	public record Ask() implements CustomPacketPayload {
		public static final Type<Ask> TYPE = LegendPayloads.type("ask_legend");
		public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	/** The player gives up this character for good. */
	public record Retire() implements CustomPacketPayload {
		public static final Type<Retire> TYPE = LegendPayloads.type("retire");
		public static final StreamCodec<FriendlyByteBuf, Retire> CODEC = StreamCodec.unit(new Retire());

		@Override
		public Type<Retire> type() {
			return TYPE;
		}
	}

	public record Show(LegendView legend) implements CustomPacketPayload {
		public static final Type<Show> TYPE = LegendPayloads.type("legend");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			LegendView legend = show.legend;
			buffer.writeUtf(legend.name());
			buffer.writeUtf(legend.byname());
			buffer.writeUtf(legend.standing());
			Payloads.writeList(buffer, legend.deeds(), FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, legend.statues(), FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, legend.before(), (b, past) -> {
				b.writeUtf(past.name());
				b.writeUtf(past.fate());
			});
			buffer.writeUtf(legend.problem());
		}, buffer -> new Show(new LegendView(buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), Payloads.readList(buffer, FriendlyByteBuf::readUtf),
			Payloads.readList(buffer, FriendlyByteBuf::readUtf), Payloads.readList(buffer, b -> new LegendView.Past(b.readUtf(), b.readUtf())), buffer.readUtf())));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}
}
