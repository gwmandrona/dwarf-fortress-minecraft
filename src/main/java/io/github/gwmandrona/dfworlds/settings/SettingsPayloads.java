package io.github.gwmandrona.dfworlds.settings;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about the settings page. */
public final class SettingsPayloads {
	/** Stands for every danger that can be turned up and down. */
	public static final int ALL_DANGERS = -1;

	private SettingsPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Change.TYPE, Change.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	/** The player looks at the settings page. */
	public record Ask() implements CustomPacketPayload {
		public static final Type<Ask> TYPE = SettingsPayloads.type("settings_ask");
		public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	/**
	 * The player picks something on the page, which is sent again in answer.
	 *
	 * @param setting the ordinal of a {@link Setting}, or {@link #ALL_DANGERS}
	 * @param choice  an index into its choices
	 */
	public record Change(int setting, int choice) implements CustomPacketPayload {
		public static final Type<Change> TYPE = SettingsPayloads.type("settings_change");
		public static final StreamCodec<FriendlyByteBuf, Change> CODEC = StreamCodec.of((buffer, change) -> {
			buffer.writeByte(change.setting);
			buffer.writeByte(change.choice);
		}, buffer -> new Change(buffer.readByte(), buffer.readByte()));

		@Override
		public Type<Change> type() {
			return TYPE;
		}
	}

	public record Show(SettingsView view) implements CustomPacketPayload {
		public static final Type<Show> TYPE = SettingsPayloads.type("settings");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> {
			buffer.writeBoolean(show.view.mayChange());
			Payloads.writeList(buffer, show.view.chosen(), FriendlyByteBuf::writeVarInt);
			buffer.writeVarInt(show.view.season());
		}, buffer -> new Show(new SettingsView(buffer.readBoolean(), Payloads.readList(buffer, FriendlyByteBuf::readVarInt), buffer.readVarInt())));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}
}
