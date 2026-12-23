package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** What the client and server say to each other at an altar. */
public final class ShrinePayloads {
	private ShrinePayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
		return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name));
	}

	public record Show(ShrineView view) implements CustomPacketPayload {
		public static final Type<Show> TYPE = ShrinePayloads.type("shrine");
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC =
			StreamCodec.of((buffer, show) -> write(buffer, show.view), buffer -> new Show(read(buffer)));

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** The player picks one of {@link ShrineView#replies()}. */
	public record Act(BlockPos altar, String id) implements CustomPacketPayload {
		public static final Type<Act> TYPE = ShrinePayloads.type("shrine_act");
		public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeBlockPos(act.altar);
			buffer.writeUtf(act.id);
		}, buffer -> new Act(buffer.readBlockPos(), buffer.readUtf(64)));

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}

	private static void write(FriendlyByteBuf buffer, ShrineView view) {
		buffer.writeBlockPos(new BlockPos(view.x(), view.y(), view.z()));
		buffer.writeUtf(view.god());
		buffer.writeUtf(view.title());
		buffer.writeUtf(view.icon());
		buffer.writeVarInt(view.favor());
		buffer.writeUtf(view.regard());
		buffer.writeUtf(view.words());
		buffer.writeVarInt(view.replies().size());
		for (TalkView.Reply reply : view.replies()) {
			buffer.writeUtf(reply.id());
			buffer.writeUtf(reply.text());
		}
	}

	private static ShrineView read(FriendlyByteBuf buffer) {
		BlockPos altar = buffer.readBlockPos();
		String god = buffer.readUtf(), title = buffer.readUtf(), icon = buffer.readUtf();
		int favor = buffer.readVarInt();
		String regard = buffer.readUtf(), words = buffer.readUtf();
		List<TalkView.Reply> replies = new ArrayList<>();
		for (int left = buffer.readVarInt(); left > 0; left--) {
			replies.add(new TalkView.Reply(buffer.readUtf(), buffer.readUtf()));
		}
		return new ShrineView(altar.getX(), altar.getY(), altar.getZ(), god, title, icon, favor, regard, words, List.copyOf(replies));
	}
}
