package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about a player's land and throne. */
public final class RealmPayloads {
	private RealmPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** The player opened the page, or clicked something on it. @param action from {@link RealmView.Button}, or an empty string */
	public record Ask(String action) implements CustomPacketPayload {
		private static final int LONGEST = 64;
		public static final Type<Ask> TYPE = RealmPayloads.type("ask_realm");
		public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, LONGEST), buffer -> new Ask(buffer.readUtf(LONGEST)));

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	public record Show(RealmView view) implements CustomPacketPayload {
		public static final Type<Show> TYPE = RealmPayloads.type("realm");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			Payloads.writeList(buffer, show.view.rows(), Show::write);
			Payloads.writeList(buffer, show.view.towns(), Show::write);
		}, buffer -> new Show(new RealmView(Payloads.readList(buffer, Show::read), Payloads.readList(buffer, Show::read))));

		private static void write(FriendlyByteBuf buffer, RealmView.Row row) {
			buffer.writeEnum(row.look());
			buffer.writeUtf(row.text());
			Payloads.writeList(buffer, row.buttons(), (b, button) -> {
				b.writeUtf(button.label());
				b.writeUtf(button.action());
				b.writeUtf(button.hint());
				b.writeBoolean(button.enabled());
				b.writeBoolean(button.grave());
			});
		}

		private static RealmView.Row read(FriendlyByteBuf buffer) {
			return new RealmView.Row(buffer.readEnum(RealmView.Look.class), buffer.readUtf(), Payloads.readList(buffer,
				b -> new RealmView.Button(b.readUtf(), b.readUtf(), b.readUtf(), b.readBoolean(), b.readBoolean())));
		}

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}
}
