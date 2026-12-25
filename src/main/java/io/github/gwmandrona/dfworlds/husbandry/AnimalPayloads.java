package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the client and server say to each other about one trained animal. */
public final class AnimalPayloads {
	private AnimalPayloads() {
	}

	static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
	}

	/**
	 * How it is doing, and what it can be told.
	 *
	 * @param entityId its number, or -1 if it sits in a cage
	 * @param cage     where the cage is, or where it stands
	 */
	public record Show(int entityId, BlockPos cage, String name, String kind, String words, List<TalkView.Reply> replies) implements CustomPacketPayload {
		public static final Type<Show> TYPE = new Type<>(Animals.id("animal"));
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of(Show::write, Show::read);

		private static void write(FriendlyByteBuf buffer, Show show) {
			buffer.writeVarInt(show.entityId);
			buffer.writeBlockPos(show.cage);
			buffer.writeUtf(show.name);
			buffer.writeUtf(show.kind);
			buffer.writeUtf(show.words);
			buffer.writeVarInt(show.replies.size());
			for (TalkView.Reply reply : show.replies) {
				buffer.writeUtf(reply.id());
				buffer.writeUtf(reply.text());
			}
		}

		private static Show read(FriendlyByteBuf buffer) {
			int entityId = buffer.readVarInt();
			BlockPos cage = buffer.readBlockPos();
			String name = buffer.readUtf(), kind = buffer.readUtf(), words = buffer.readUtf();
			List<TalkView.Reply> replies = new ArrayList<>();
			for (int left = buffer.readVarInt(); left > 0; left--) {
				replies.add(new TalkView.Reply(buffer.readUtf(), buffer.readUtf()));
			}
			return new Show(entityId, cage, name, kind, words, List.copyOf(replies));
		}

		@Override
		public Type<Show> type() {
			return TYPE;
		}
	}

	/** The player picks one of {@link Show#replies()}. */
	public record Act(int entityId, BlockPos cage, String id) implements CustomPacketPayload {
		public static final Type<Act> TYPE = new Type<>(Animals.id("animal_act"));
		public static final StreamCodec<FriendlyByteBuf, Act> CODEC = StreamCodec.of((buffer, act) -> {
			buffer.writeVarInt(act.entityId);
			buffer.writeBlockPos(act.cage);
			buffer.writeUtf(act.id);
		}, buffer -> new Act(buffer.readVarInt(), buffer.readBlockPos(), buffer.readUtf(32)));

		@Override
		public Type<Act> type() {
			return TYPE;
		}
	}
}
