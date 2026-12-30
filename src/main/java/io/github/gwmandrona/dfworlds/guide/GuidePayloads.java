package io.github.gwmandrona.dfworlds.guide;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other about the guide. */
public final class GuidePayloads {
	private static final int LONGEST = 100;

	private GuidePayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Now.TYPE, Now.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Hint.TYPE, Hint.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Read.TYPE, Read.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	private static List<String> readWords(FriendlyByteBuf buffer) {
		return Payloads.readList(buffer, FriendlyByteBuf::readUtf);
	}

	/**
	 * How far the player is.
	 *
	 * @param known {@link Mark}s of everything any of their characters came across
	 * @param done  the same for the character they are now
	 * @param read  ids of the pages they have read
	 */
	public record Now(List<String> known, List<String> done, List<String> read) implements CustomPacketPayload {
		public static final Type<Now> TYPE = GuidePayloads.type("guide_now");
		public static final StreamCodec<FriendlyByteBuf, Now> CODEC = StreamCodec.of((buffer, now) -> {
			Payloads.writeList(buffer, now.known, FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, now.done, FriendlyByteBuf::writeUtf);
			Payloads.writeList(buffer, now.read, FriendlyByteBuf::writeUtf);
		}, buffer -> new Now(readWords(buffer), readWords(buffer), readWords(buffer)));

		@Override
		public Type<Now> type() {
			return TYPE;
		}
	}

	/** There is a page about something that just crossed the player's way. */
	public record Hint(String page) implements CustomPacketPayload {
		public static final Type<Hint> TYPE = GuidePayloads.type("guide_hint");
		public static final StreamCodec<FriendlyByteBuf, Hint> CODEC = StreamCodec.of((buffer, hint) -> buffer.writeUtf(hint.page, LONGEST), buffer -> new Hint(buffer.readUtf(LONGEST)));

		@Override
		public Type<Hint> type() {
			return TYPE;
		}
	}

	/** The player has opened this page. */
	public record Read(String page) implements CustomPacketPayload {
		public static final Type<Read> TYPE = GuidePayloads.type("guide_read");
		public static final StreamCodec<FriendlyByteBuf, Read> CODEC = StreamCodec.of((buffer, read) -> buffer.writeUtf(read.page, LONGEST), buffer -> new Read(buffer.readUtf(LONGEST)));

		@Override
		public Type<Read> type() {
			return TYPE;
		}
	}
}
