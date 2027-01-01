package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about a player's land and throne, about their faith, their jobs and their homes. */
public final class RealmPayloads {
	private RealmPayloads() {
	}

	public static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskFaith.TYPE, AskFaith.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShowFaith.TYPE, ShowFaith.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskWork.TYPE, AskWork.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShowWork.TYPE, ShowWork.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskGuilds.TYPE, AskGuilds.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskDoom.TYPE, AskDoom.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShowGuilds.TYPE, ShowGuilds.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShowDoom.TYPE, ShowDoom.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(AskHomes.TYPE, AskHomes.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShowHomes.TYPE, ShowHomes.CODEC);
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
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> write(buffer, show.view), buffer -> new Show(readView(buffer)));

		private static void write(FriendlyByteBuf buffer, RealmView view) {
			Payloads.writeList(buffer, view.rows(), Show::write);
			Payloads.writeList(buffer, view.towns(), Show::write);
		}

		private static RealmView readView(FriendlyByteBuf buffer) { return new RealmView(Payloads.readList(buffer, Show::read), Payloads.readList(buffer, Show::read)); }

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

	/** The same as {@link Ask}, on the page about faith. */
	public record AskFaith(String action) implements CustomPacketPayload {
		public static final Type<AskFaith> TYPE = RealmPayloads.type("ask_faith");
		public static final StreamCodec<FriendlyByteBuf, AskFaith> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, Ask.LONGEST), buffer -> new AskFaith(buffer.readUtf(Ask.LONGEST)));

		@Override
		public Type<AskFaith> type() {
			return TYPE;
		}
	}

	/** @param temples which faith has the temple in the towns that the player knows, to lay over the map */
	public record ShowFaith(RealmView view, Borders temples) implements CustomPacketPayload {
		public static final Type<ShowFaith> TYPE = RealmPayloads.type("faith_page");
		public static final StreamCodec<FriendlyByteBuf, ShowFaith> CODEC = StreamCodec.of((buffer, show) -> {
			Show.write(buffer, show.view);
			Payloads.write(buffer, show.temples);
		}, buffer -> new ShowFaith(Show.readView(buffer), Payloads.readBorders(buffer)));

		@Override
		public Type<ShowFaith> type() {
			return TYPE;
		}
	}

	/** The same as {@link Ask}, on the page about jobs. */
	public record AskWork(String action) implements CustomPacketPayload {
		public static final Type<AskWork> TYPE = RealmPayloads.type("ask_work");
		public static final StreamCodec<FriendlyByteBuf, AskWork> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, Ask.LONGEST), buffer -> new AskWork(buffer.readUtf(Ask.LONGEST)));

		@Override
		public Type<AskWork> type() {
			return TYPE;
		}
	}

	/** The same as {@link Ask}, on the page about guilds. */
	public record AskGuilds(String action) implements CustomPacketPayload {
		public static final Type<AskGuilds> TYPE = RealmPayloads.type("ask_guilds");
		public static final StreamCodec<FriendlyByteBuf, AskGuilds> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, Ask.LONGEST), buffer -> new AskGuilds(buffer.readUtf(Ask.LONGEST)));

		@Override
		public Type<AskGuilds> type() {
			return TYPE;
		}
	}

	public record ShowGuilds(RealmView view) implements CustomPacketPayload {
		public static final Type<ShowGuilds> TYPE = RealmPayloads.type("guilds_page");
		public static final StreamCodec<FriendlyByteBuf, ShowGuilds> CODEC = StreamCodec.of((buffer, show) -> Show.write(buffer, show.view), buffer -> new ShowGuilds(Show.readView(buffer)));

		@Override
		public Type<ShowGuilds> type() {
			return TYPE;
		}
	}

	public record AskDoom(String action) implements CustomPacketPayload {
		public static final Type<AskDoom> TYPE = RealmPayloads.type("ask_threat");
		public static final StreamCodec<FriendlyByteBuf, AskDoom> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, Ask.LONGEST), buffer -> new AskDoom(buffer.readUtf(Ask.LONGEST)));

		@Override
		public Type<AskDoom> type() {
			return TYPE;
		}
	}

	public record ShowDoom(RealmView view) implements CustomPacketPayload {
		public static final Type<ShowDoom> TYPE = RealmPayloads.type("threat_page");
		public static final StreamCodec<FriendlyByteBuf, ShowDoom> CODEC = StreamCodec.of((buffer, show) -> Show.write(buffer, show.view), buffer -> new ShowDoom(Show.readView(buffer)));

		@Override
		public Type<ShowDoom> type() {
			return TYPE;
		}
	}

	public record ShowWork(RealmView view) implements CustomPacketPayload {
		public static final Type<ShowWork> TYPE = RealmPayloads.type("work_page");
		public static final StreamCodec<FriendlyByteBuf, ShowWork> CODEC = StreamCodec.of((buffer, show) -> Show.write(buffer, show.view), buffer -> new ShowWork(Show.readView(buffer)));

		@Override
		public Type<ShowWork> type() {
			return TYPE;
		}
	}

	/** The same as {@link Ask}, on the page about land and houses. */
	public record AskHomes(String action) implements CustomPacketPayload {
		public static final Type<AskHomes> TYPE = RealmPayloads.type("ask_homes");
		public static final StreamCodec<FriendlyByteBuf, AskHomes> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.action, Ask.LONGEST), buffer -> new AskHomes(buffer.readUtf(Ask.LONGEST)));

		@Override
		public Type<AskHomes> type() {
			return TYPE;
		}
	}

	public record ShowHomes(RealmView view) implements CustomPacketPayload {
		public static final Type<ShowHomes> TYPE = RealmPayloads.type("homes_page");
		public static final StreamCodec<FriendlyByteBuf, ShowHomes> CODEC = StreamCodec.of((buffer, show) -> Show.write(buffer, show.view), buffer -> new ShowHomes(Show.readView(buffer)));

		@Override
		public Type<ShowHomes> type() {
			return TYPE;
		}
	}
}
